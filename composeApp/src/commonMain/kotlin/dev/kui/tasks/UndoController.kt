package dev.kui.tasks

import dev.kui.ui.components.toast.KuiToastAction
import dev.kui.ui.components.toast.KuiToasterState

/** Records the last completion/deletion made while desktop undo is available. */
internal class UndoController(private val store: TaskStore, private val toaster: KuiToasterState) {
    private var before: AppState? = null
    private var after: AppState? = null

    fun toggleComplete(task: Task) {
        val done = !task.completed
        mutate(if (done) "已完成「${task.title}」" else "已取消完成「${task.title}」") {
            store.toggleComplete(task.id)
        }
    }

    fun deleteTask(task: Task) {
        mutate("已删除「${task.title}」") {
            store.deleteTask(task.id)
        }
    }

    private fun mutate(message: String, action: () -> Unit) {
        val previous = store.state.value
        action()
        val next = store.state.value
        if (next === previous) return
        before = previous
        after = next
        toaster.show(
            title = message,
            action = KuiToastAction("撤销") { undo() },
            durationMillis = 6000,
        )
    }

    fun undo(): Boolean {
        val previous = before ?: return false
        val next = after ?: return false
        before = null
        after = null
        store.applyUndo(previous, next)
        toaster.show("已撤销")
        return true
    }
}
