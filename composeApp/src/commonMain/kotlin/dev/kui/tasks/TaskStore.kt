package dev.kui.tasks

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlin.uuid.Uuid

interface LocalStore {
    fun load(): String?
    fun save(json: String)
}

@Composable
internal expect fun rememberTaskStore(): TaskStore

internal val stateJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

/** Single writer. Call mutations on the UI thread, including applying a sync response. */
@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
class TaskStore(private val local: LocalStore, private val clock: () -> Long = ::nowMillis) {
    private val current = MutableStateFlow(local.load()?.let { stateJson.decodeFromString<AppState>(it) } ?: AppState())
    val state: StateFlow<AppState> = current.asStateFlow()
    private val value get() = current.value

    private fun commit(next: AppState) {
        local.save(stateJson.encodeToString(next))
        current.value = next
    }

    // Two edits in one millisecond must still be ordered, including after a clock adjustment.
    private fun timestamp(previous: Long = 0) = maxOf(clock(), previous + 1, value.lastSyncAt + 1)

    fun addList(name: String, color: String = "#64748B", icon: String = "list"): TaskList {
        require(name.isNotBlank())
        val list = TaskList(Uuid.random().toString(), name.trim(), color, icon, value.lists.size, timestamp())
        commit(value.copy(lists = value.lists + list))
        return list
    }

    fun renameList(id: String, name: String) {
        require(name.isNotBlank())
        val list = value.lists.first { it.id == id && !it.deleted }
        updateList(list.copy(name = name))
    }

    fun updateList(list: TaskList) {
        require(list.name.isNotBlank() && !list.deleted && list.id != INBOX_ID)
        val old = value.lists.first { it.id == list.id && !it.deleted }
        val next = list.copy(name = list.name.trim(), updatedAt = timestamp(old.updatedAt))
        commit(value.copy(lists = value.lists.map { if (it.id == list.id) next else it }))
    }

    fun deleteList(id: String) {
        require(id != INBOX_ID)
        if (value.lists.none { it.id == id && !it.deleted }) return
        commit(value.copy(
            lists = value.lists.map {
                if (it.id == id) it.copy(deleted = true, updatedAt = timestamp(it.updatedAt)) else it
            },
            tasks = value.tasks.map {
                if (it.listId == id && !it.deleted) it.copy(listId = INBOX_ID, updatedAt = timestamp(it.updatedAt)) else it
            },
        ))
    }

    fun addTask(
        title: String,
        listId: String = INBOX_ID,
        notes: String = "",
        dueAt: Long? = null,
        remindAt: Long? = null,
        priority: Int = 0,
        tags: List<String> = emptyList(),
        parentId: String? = null,
        repeat: String? = null,
    ): Task {
        val now = timestamp()
        val task = Task(
            id = Uuid.random().toString(), listId = listId, title = title.trim(), notes = notes,
            dueAt = dueAt, remindAt = remindAt, priority = priority, tags = tags, parentId = parentId,
            order = value.tasks.size.toDouble(), repeat = repeat, createdAt = now, updatedAt = now,
        )
        validate(task)
        commit(value.copy(tasks = value.tasks + task))
        return task
    }

    private fun validate(task: Task) {
        require(!task.deleted && task.title.isNotBlank() && task.priority in 0..3 && task.order.isFinite())
        require(value.lists.any { it.id == task.listId && !it.deleted })
        if (task.parentId == null) return
        val byId = value.tasks.associateBy { it.id }
        val seen = mutableSetOf(task.id)
        var parent = task.parentId
        while (parent != null) {
            require(seen.add(parent)) { "Cyclic task hierarchy" }
            val ancestor = requireNotNull(byId[parent])
            require(!ancestor.deleted)
            parent = ancestor.parentId
        }
    }

    fun updateTask(task: Task) {
        validate(task)
        val old = value.tasks.first { it.id == task.id && !it.deleted }
        val now = timestamp(old.updatedAt)
        val next = task.copy(
            title = task.title.trim(), createdAt = old.createdAt, updatedAt = now,
            completedAt = if (task.completed) old.completedAt ?: now else null,
        )
        commit(value.copy(tasks = value.tasks.map { if (it.id == task.id) next else it }))
    }

    fun toggleComplete(id: String) {
        val task = value.tasks.first { it.id == id && !it.deleted }
        updateTask(task.copy(completed = !task.completed))
    }

    fun deleteTask(id: String) {
        if (value.tasks.none { it.id == id && !it.deleted }) return
        val children = value.tasks.groupBy { it.parentId }
        val pending = ArrayDeque(listOf(id))
        val deleted = mutableSetOf<String>()
        while (pending.isNotEmpty()) {
            val next = pending.removeFirst()
            if (deleted.add(next)) children[next]?.forEach { pending.add(it.id) }
        }
        commit(value.copy(tasks = value.tasks.map {
            if (it.id in deleted && !it.deleted) it.copy(deleted = true, updatedAt = timestamp(it.updatedAt)) else it
        }))
    }

    fun setTheme(mode: String, accent: String = value.themeAccent) {
        require(mode in listOf("system", "light", "dark"))
        commit(value.copy(themeMode = mode, themeAccent = accent))
    }

    fun setSyncKey(key: String?) {
        val trimmed = key?.trim()?.takeIf { it.isNotEmpty() }
        if (trimmed != value.syncKey) commit(value.copy(syncKey = trimmed, lastSyncAt = 0))
    }

    fun setCloseToTray(enabled: Boolean) {
        if (enabled != value.closeToTray) commit(value.copy(closeToTray = enabled))
    }

    /** Merges a backup into local tasks and lists, keeping entities that are newer locally. */
    internal fun importBackup(incoming: AppState): ImportSummary {
        val merged = TaskTransfer.mergeImport(value, incoming, stamp = timestamp())
        if (merged.state != value) commit(merged.state)
        return merged.summary
    }

    /**
     * Reverts entities changed by one completed action, but only when they still match the
     * post-action snapshot. Other edits made in between are kept.
     */
    fun applyUndo(before: AppState, after: AppState) {
        val current = value
        val stamp = timestamp()
        val beforeLists = before.lists.associateBy { it.id }
        val afterLists = after.lists.associateBy { it.id }
        val lists = current.lists.map { entity ->
            val previous = beforeLists[entity.id]
            val changed = afterLists[entity.id]
            if (previous != null && changed != null && previous != changed && entity == changed) {
                previous.copy(updatedAt = maxOf(stamp, entity.updatedAt + 1))
            } else {
                entity
            }
        }
        val beforeTasks = before.tasks.associateBy { it.id }
        val afterTasks = after.tasks.associateBy { it.id }
        val tasks = current.tasks.map { entity ->
            val previous = beforeTasks[entity.id]
            val changed = afterTasks[entity.id]
            if (previous != null && changed != null && previous != changed && entity == changed) {
                previous.copy(updatedAt = maxOf(stamp, entity.updatedAt + 1))
            } else {
                entity
            }
        }
        val next = current.copy(lists = lists, tasks = tasks)
        if (next != current) commit(next)
    }

    suspend fun sync(client: SyncClient) {
        val sent = value
        val result = client.sync(sent)
        if (value.syncKey == sent.syncKey && value.lastSyncAt == sent.lastSyncAt) {
            commit(SyncMerge.merge(value, result, sent))
        }
    }
}
