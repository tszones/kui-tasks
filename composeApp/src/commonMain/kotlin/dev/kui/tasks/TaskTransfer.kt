package dev.kui.tasks

import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

const val BACKUP_SCHEMA_VERSION = 1
const val MAX_DROP_TASKS = 50

@Serializable
internal data class BackupDocument(
    val app: String = "Kui Tasks",
    val schemaVersion: Int = BACKUP_SCHEMA_VERSION,
    val exportedAt: Long = 0,
    val state: AppState,
)

internal data class ImportSummary(
    val addedLists: Int = 0,
    val updatedLists: Int = 0,
    val addedTasks: Int = 0,
    val updatedTasks: Int = 0,
) {
    val changed: Boolean get() = addedLists + updatedLists + addedTasks + updatedTasks > 0

    fun description(): String {
        if (!changed) return "没有需要导入的新内容"
        val parts = buildList {
            if (addedTasks + updatedTasks > 0) add("任务新增 $addedTasks，更新 $updatedTasks")
            if (addedLists + updatedLists > 0) add("清单新增 $addedLists，更新 $updatedLists")
        }
        return parts.joinToString("；")
    }
}

internal data class ImportMerge(val state: AppState, val summary: ImportSummary)

internal data class DropTextResult(
    val parsed: List<Parsed>,
    val skipped: Int,
    val truncated: Int,
)

internal object TaskTransfer {
    private val backupJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = true
    }
    private val parseJson = Json { ignoreUnknownKeys = true }

    fun encodeBackup(state: AppState, now: Long): String =
        backupJson.encodeToString(BackupDocument(exportedAt = now, state = state))

    /** Accepts a [BackupDocument] wrapper as well as a raw exported [AppState] JSON object. */
    fun decodeBackup(text: String): AppState {
        val trimmed = text.trim()
        require(trimmed.startsWith("{") && trimmed.endsWith("}")) { "不是有效的备份文件" }
        val element = try {
            parseJson.parseToJsonElement(trimmed)
        } catch (_: Exception) {
            throw IllegalArgumentException("不是有效的 JSON 备份文件")
        }
        require(element is JsonObject) { "不是有效的备份文件" }
        if ("state" in element) {
            val document = try {
                parseJson.decodeFromJsonElement<BackupDocument>(element)
            } catch (_: Exception) {
                throw IllegalArgumentException("备份内容不完整或已损坏")
            }
            require(document.app == "Kui Tasks") { "不是 Kui Tasks 备份文件" }
            require(document.schemaVersion in 1..BACKUP_SCHEMA_VERSION) { "不支持的备份版本 ${document.schemaVersion}" }
            return document.state
        }
        require("tasks" in element || "lists" in element) { "不是 Kui Tasks 备份文件" }
        return try {
            parseJson.decodeFromJsonElement<AppState>(element)
        } catch (_: Exception) {
            throw IllegalArgumentException("备份内容不完整或已损坏")
        }
    }

    fun exportMarkdown(state: AppState): String = buildString {
        appendLine("# Kui Tasks")
        for (list in state.visibleLists()) {
            appendLine()
            append("## ")
            appendLine(list.name)
            appendLine()
            val tasks = state.visibleTasks().filter { it.listId == list.id }
            for (task in tasks) {
                append(if (task.completed) "- [x] " else "- [ ] ")
                appendLine(task.title.replace(Regex("\\s+"), " ").trim())
            }
        }
    }.trimEnd() + "\n"

    fun mergeImport(current: AppState, incoming: AppState, stamp: Long? = null): ImportMerge {
        var addedLists = 0
        var updatedLists = 0
        var addedTasks = 0
        var updatedTasks = 0

        val lists = current.lists.toMutableList()
        val listIndex = lists.mapIndexed { index, list -> list.id to index }.toMap().toMutableMap()
        for (raw in incoming.lists) {
            if (raw.id.isBlank() || raw.name.isBlank()) continue
            val normalized = if (raw.id == INBOX_ID) raw.copy(deleted = false) else raw
            val item = if (stamp != null && normalized.updatedAt < stamp) normalized.copy(updatedAt = stamp) else normalized
            val index = listIndex[normalized.id]
            if (index == null) {
                listIndex[normalized.id] = lists.size
                lists += item
                addedLists += 1
            } else if (normalized.updatedAt > lists[index].updatedAt) {
                lists[index] = item
                updatedLists += 1
            }
        }
        val inbox = listIndex[INBOX_ID]
        if (inbox == null) {
            lists.add(0, TaskList(INBOX_ID, "收集箱", icon = "inbox", updatedAt = 1))
            listIndex[INBOX_ID] = 0
        } else if (lists[inbox].deleted) {
            lists[inbox] = lists[inbox].copy(deleted = false)
        }
        val listIds = lists.map { it.id }.toSet()

        val tasks = current.tasks.toMutableList()
        val taskIndex = tasks.mapIndexed { index, task -> task.id to index }.toMap().toMutableMap()
        for (raw in incoming.tasks) {
            if (raw.id.isBlank() || raw.title.isBlank() || raw.priority !in 0..3 || !raw.order.isFinite()) continue
            val normalized = if (raw.listId in listIds) raw else raw.copy(listId = INBOX_ID)
            val item = if (stamp != null && normalized.updatedAt < stamp) normalized.copy(updatedAt = stamp) else normalized
            val index = taskIndex[normalized.id]
            if (index == null) {
                taskIndex[normalized.id] = tasks.size
                tasks += item
                addedTasks += 1
            } else if (normalized.updatedAt > tasks[index].updatedAt) {
                tasks[index] = item
                updatedTasks += 1
            }
        }
        val mergedById = tasks.associateBy { it.id }
        val sanitizedTasks = tasks.map { task ->
            val parentId = task.parentId ?: return@map task
            val parent = mergedById[parentId]
            if (parent == null || parent.deleted || createsCycle(task.id, parentId, mergedById)) {
                task.copy(parentId = null)
            } else {
                task
            }
        }
        return ImportMerge(
            state = current.copy(lists = lists, tasks = sanitizedTasks),
            summary = ImportSummary(addedLists, updatedLists, addedTasks, updatedTasks),
        )
    }

    private fun createsCycle(taskId: String, parentId: String, byId: Map<String, Task>): Boolean {
        var current: String? = parentId
        val seen = mutableSetOf<String>()
        while (current != null) {
            if (current == taskId) return true
            if (!seen.add(current)) return true
            current = byId[current]?.parentId
        }
        return false
    }

    fun parseDropText(
        text: String,
        now: Long = nowMillis(),
        zone: TimeZone = TimeZone.currentSystemDefault(),
        max: Int = MAX_DROP_TASKS,
    ): DropTextResult {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val taken = lines.take(max)
        val parsed = taken.mapNotNull { line ->
            QuickAddParser.parse(line, now, zone).takeIf { it.title.isNotBlank() }
        }
        return DropTextResult(parsed = parsed, skipped = taken.size - parsed.size, truncated = (lines.size - taken.size).coerceAtLeast(0))
    }
}

internal fun TaskStore.importQuickText(
    text: String,
    now: Long = nowMillis(),
    zone: TimeZone = TimeZone.currentSystemDefault(),
    defaultListId: String = INBOX_ID,
    max: Int = MAX_DROP_TASKS,
): DropTextResult {
    val result = TaskTransfer.parseDropText(text, now, zone, max)
    val lists = state.value.visibleLists()
    for (parsed in result.parsed) {
        val target = lists.find { it.name == parsed.listNameHint }
        addTask(
            title = parsed.title,
            listId = target?.id ?: defaultListId,
            dueAt = parsed.dueAt,
            priority = parsed.priority ?: 0,
            tags = parsed.tags,
        )
    }
    return result
}
