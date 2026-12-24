package dev.kui.tasks

import kotlinx.serialization.Serializable

@Serializable
internal data class ReminderFiredKey(val taskId: String, val remindAt: Long)

/** Tracks which scheduled reminders were already shown, keyed by task ID and reminder timestamp. */
internal class ReminderPlanner(initial: Collection<ReminderFiredKey> = emptyList()) {
    private val fired = LinkedHashSet<ReminderFiredKey>(initial)

    fun due(state: AppState, now: Long): List<Task> {
        val active = state.visibleTasks()
            .filter { !it.completed && it.remindAt != null && it.remindAt <= now }
            .sortedWith(compareBy<Task>({ it.remindAt }, { it.id }))
        val result = active.filter { ReminderFiredKey(it.id, it.remindAt!!) !in fired }
        for (task in result) fired += ReminderFiredKey(task.id, task.remindAt!!)
        while (fired.size > 500) fired.remove(fired.first())
        return result
    }

    fun snapshot(): List<ReminderFiredKey> = fired.toList()
}
