package dev.kui.tasks

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable

const val INBOX_ID = "inbox"

@Serializable
data class TaskList(
    val id: String,
    val name: String,
    val color: String = "#64748B",
    val icon: String = "list",
    val order: Int = 0,
    val updatedAt: Long,
    val deleted: Boolean = false,
)

@Serializable
data class Task(
    val id: String,
    val listId: String,
    val title: String,
    val notes: String = "",
    val dueAt: Long? = null,
    val remindAt: Long? = null,
    val priority: Int = 0,
    val tags: List<String> = emptyList(),
    val completed: Boolean = false,
    val completedAt: Long? = null,
    val parentId: String? = null,
    val order: Double = 0.0,
    val repeat: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
)

@Serializable
data class AppState(
    val lists: List<TaskList> = listOf(TaskList(INBOX_ID, "收集箱", icon = "inbox", updatedAt = 1)),
    val tasks: List<Task> = emptyList(),
    val syncKey: String? = null,
    val lastSyncAt: Long = 0,
    val themeMode: String = "system",
    val themeAccent: String = "neutral",
    val closeToTray: Boolean = true,
) {
    fun visibleLists() = lists.filterNot { it.deleted }.sortedBy { it.order }
    fun visibleTasks() = tasks.filterNot { it.deleted }.sortedBy { it.order }
    fun listTasks(listId: String) = visibleTasks().filter { it.listId == listId }
    fun subtasks(parentId: String) = visibleTasks().filter { it.parentId == parentId }
    fun completed() = visibleTasks().filter { it.completed }.sortedByDescending { it.completedAt }

    fun todayTasks(now: Long = nowMillis(), zone: TimeZone = TimeZone.currentSystemDefault()): List<Task> {
        val tomorrow = now.localDate(zone).plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
        return dueBetween(Long.MIN_VALUE, tomorrow.toEpochMilliseconds())
    }

    fun upcoming(now: Long = nowMillis(), days: Int = 7, zone: TimeZone = TimeZone.currentSystemDefault()): List<Task> {
        require(days >= 0)
        val today = now.localDate(zone)
        val end = today.plus(days, DateTimeUnit.DAY)
        return dueBetween(today.atStartOfDayIn(zone).toEpochMilliseconds(), end.atStartOfDayIn(zone).toEpochMilliseconds())
    }

    private fun dueBetween(start: Long, end: Long) = visibleTasks().filter {
        !it.completed && it.dueAt != null && it.dueAt >= start && it.dueAt < end
    }.sortedBy { it.dueAt }
}
