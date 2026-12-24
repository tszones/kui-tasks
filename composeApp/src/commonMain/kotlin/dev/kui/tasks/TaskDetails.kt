package dev.kui.tasks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.button.*
import dev.kui.ui.components.calendar.KuiDate
import dev.kui.ui.components.datepicker.KuiDatePicker
import dev.kui.ui.components.dialog.*
import dev.kui.ui.components.icon.*
import dev.kui.ui.components.input.KuiInput
import dev.kui.ui.components.label.KuiLabel
import dev.kui.ui.components.select.KuiSelect
import dev.kui.ui.components.separator.KuiSeparator
import dev.kui.ui.components.sheet.*
import dev.kui.ui.components.switch.KuiSwitch
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.textarea.KuiTextarea
import dev.kui.ui.components.timepicker.KuiTime
import dev.kui.ui.components.timepicker.KuiTimePicker
import dev.kui.ui.theme.LocalKuiColors

private val repeatOptions = linkedMapOf("" to "无", "daily" to "每天", "weekly" to "每周", "monthly" to "每月")

@Composable
internal fun TaskDetails(
    task: Task, state: AppState, store: TaskStore, now: Long, wide: Boolean,
    undo: UndoController?, close: () -> Unit,
) {
    var deleting by remember { mutableStateOf<Task?>(null) }
    fun toggleAndClose() {
        val current = store.state.value.tasks.find { it.id == task.id && !it.deleted } ?: return
        if (undo != null) undo.toggleComplete(current) else store.toggleComplete(current.id)
        close()
    }
    // Resolve each edit against the latest snapshot, including changes made between recompositions.
    fun update(change: Task.() -> Task) {
        val current = store.state.value.tasks.find { it.id == task.id && !it.deleted } ?: return
        store.updateTask(current.change())
    }
    val body: @Composable () -> Unit = {
        TaskFields(task, state.visibleLists(), now.day(), ::update)
        KuiSeparator()
        KuiLabel("子任务")
        val children = state.subtasks(task.id)
        if (children.isNotEmpty()) {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                items(children, key = { it.id }) { child ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TaskCheck(child) {
                            if (undo != null) undo.toggleComplete(child) else store.toggleComplete(child.id)
                        }
                        KuiText(child.title, Modifier.weight(1f), color = if (child.completed) LocalKuiColors.current.mutedForeground else LocalKuiColors.current.foreground)
                        Action("删除子任务", KuiIcons.Trash) { deleting = child }
                    }
                }
            }
        }
        AddInput("添加子任务") {
            store.addTask(it, listId = task.listId, parentId = task.id)
            true
        }
    }
    val footer: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            KuiButton({ deleting = task }, variant = KuiButtonVariant.Ghost) {
                KuiIcon(KuiIcons.Trash, "删除任务", color = LocalKuiColors.current.destructive)
                KuiText("删除", color = LocalKuiColors.current.destructive)
            }
            Spacer(Modifier.weight(1f))
            KuiButton(::toggleAndClose) {
                KuiButtonText(if (task.completed) "取消完成" else "完成任务")
            }
        }
    }
    val header: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (wide) KuiDialogTitle("任务详情") else KuiSheetTitle("任务详情")
            Spacer(Modifier.weight(1f))
            Action("关闭", KuiIcons.X, close)
        }
    }
    if (wide) {
        KuiDialog(true, close) {
            KuiDialogHeader(content = header)
            KuiDialogContent(content = body)
            KuiDialogFooter(content = footer)
        }
    } else {
        KuiSheet(true, close, Modifier.fillMaxHeight(), side = KuiSheetSide.Bottom) {
            KuiSheetHeader(content = header)
            KuiSheetContent(content = body)
            KuiSheetFooter(content = footer)
        }
    }
    deleting?.let { target ->
        DeleteConfirmation("删除「${target.title}」？", "任务及所有子任务都会删除。", { deleting = null }) {
            if (undo != null) undo.deleteTask(target) else store.deleteTask(target.id)
            deleting = null
            if (target.id == task.id) close()
        }
    }
}

@Composable
private fun TaskFields(task: Task, lists: List<TaskList>, today: KuiDate, update: (Task.() -> Task) -> Unit) {
    var title by rememberSaveable { mutableStateOf(task.title) }
    var lastTitle by remember { mutableStateOf(task.title) }
    LaunchedEffect(task.title) {
        if (task.title != lastTitle) title = task.title
        lastTitle = task.title
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KuiInput(title, { text ->
            title = text
            if (text.isNotBlank()) {
                lastTitle = text.trim()
                update { copy(title = text) }
            }
        }, Modifier.fillMaxWidth().trackTextFocus(), placeholder = "任务标题", isError = title.isBlank(), errorDescription = "标题不能为空")
        if (title.isBlank()) Hint("标题不能为空，将保留原有标题")
        KuiTextarea(task.notes, { update { copy(notes = it) } }, Modifier.fillMaxWidth().trackTextFocus(), placeholder = "添加备注", minLines = 2, maxLines = 5)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        KuiLabel("清单", Modifier.width(72.dp))
        KuiSelect(task.listId, { update { copy(listId = it) } }, Modifier.weight(1f)) {
            for (list in lists) item(list.id, list.name)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        KuiLabel("优先级", Modifier.width(72.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((index, name) in priorities.withIndex()) {
                KuiButton({ update { copy(priority = index) } }, Modifier.weight(1f),
                    variant = if (index == task.priority) KuiButtonVariant.Default else KuiButtonVariant.Outline) {
                    KuiButtonText(name)
                }
            }
        }
    }
    DateAndTime("到期日期", task.dueAt, today, { value ->
        update {
            val reminder = if (value != null && remindAt != null && remindAt.day() == dueAt?.day()) {
                value.day().millis(remindAt.time())
            } else remindAt
            copy(dueAt = value, remindAt = reminder)
        }
    })
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).toggleable(task.remindAt != null, role = Role.Switch) { enabled ->
        update { copy(remindAt = if (enabled) (dueAt?.day() ?: today).millis(KuiTime(9, 0)) else null) }
    }, verticalAlignment = Alignment.CenterVertically) {
        KuiLabel("提醒我", Modifier.weight(1f))
        KuiSwitch(task.remindAt != null, null)
    }
    if (task.remindAt != null) {
        DateAndTime("提醒日期", task.remindAt, today, { update { copy(remindAt = it) } }, reminder = true)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        KuiLabel("重复", Modifier.width(72.dp))
        KuiSelect(task.repeat.orEmpty(), { update { copy(repeat = it.ifEmpty { null }) } }, Modifier.weight(1f)) {
            for ((value, text) in repeatOptions) item(value, text)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KuiLabel("标签")
        if (task.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (tag in task.tags) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KuiText("#$tag", Modifier.widthIn(max = 160.dp))
                    Action("移除标签 $tag", KuiIcons.X) { update { copy(tags = tags - tag) } }
                }
            }
        }
        AddInput("输入标签，回车添加") { text ->
            val tag = text.removePrefix("#").trim()
            if (tag.isNotEmpty()) update { copy(tags = (tags + tag).distinct()) }
            true
        }
    }
}

@Composable
private fun DateAndTime(label: String, value: Long?, today: KuiDate, change: (Long?) -> Unit, reminder: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KuiLabel(label, Modifier.weight(1f))
            if (value != null) Action("清除$label", KuiIcons.X) { change(null) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KuiDatePicker(value?.day(), { change(it?.millis(value?.time() ?: KuiTime.Min)) }, today, Modifier.width(188.dp))
            KuiTimePicker(value?.time()?.takeIf { reminder || it != KuiTime.Min }, {
                change(if (it == null && reminder) null else (value?.day() ?: today).millis(it ?: KuiTime.Min))
            }, Modifier.width(132.dp))
        }
    }
}
