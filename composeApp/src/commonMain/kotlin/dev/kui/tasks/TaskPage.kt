package dev.kui.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.calendar.KuiDate
import dev.kui.ui.components.checkbox.KuiCheckbox
import dev.kui.ui.components.dropdownmenu.*
import dev.kui.ui.components.icon.*
import dev.kui.ui.components.input.KuiInput
import dev.kui.ui.components.menu.*
import dev.kui.ui.components.separator.KuiSeparator
import dev.kui.ui.components.text.*
import dev.kui.ui.components.timepicker.KuiTime
import dev.kui.ui.components.toast.*
import dev.kui.ui.theme.*

internal fun Task.overdue(now: Long): Boolean {
    val due = dueAt ?: return false
    return !completed && due < now && (due.day() < now.day() || due.time() != KuiTime.Min)
}

internal fun Task.matches(query: String): Boolean = title.contains(query, true) || notes.contains(query, true) ||
    tags.any { it.contains(query.removePrefix("#"), true) }

internal fun TaskStore.quickAdd(text: String, defaultList: String, defaultDay: KuiDate?, now: Long): Task? {
    val parsed = QuickAddParser.parse(text, now)
    if (parsed.title.isBlank()) return null
    val target = state.value.visibleLists().find { it.name == parsed.listNameHint }
    return addTask(parsed.title, target?.id ?: defaultList, dueAt = parsed.dueAt ?: defaultDay?.millis(),
        priority = parsed.priority ?: 0, tags = parsed.tags)
}

private data class Section(val name: String, val tasks: List<Task>, val collapsible: Boolean = false)

@Composable
internal fun TaskPage(
    page: Page, list: TaskList?, state: AppState, store: TaskStore, now: Long, wide: Boolean,
    search: String, onSearchChange: (String) -> Unit, quickAddFocus: Int, searchFocus: Int,
    undo: UndoController?, open: (String) -> Unit,
) {
    val today = now.day()
    var selectedDay by rememberSaveable { mutableStateOf(today.toString()) }
    val selected = KuiDate.parse(selectedDay) ?: today
    var expanded by rememberSaveable { mutableStateOf(true) }
    val searchRequester = remember { FocusRequester() }
    var deleting by remember { mutableStateOf<Task?>(null) }
    val toast = LocalKuiToaster.current
    val colors = LocalKuiColors.current
    val spacing = LocalKuiSpacing.current
    val lists = remember(state.lists) { state.visibleLists().associateBy { it.id } }
    LaunchedEffect(searchFocus) {
        if (searchFocus > 0) runCatching { searchRequester.requestFocus() }
    }
    val calendar = remember(state.tasks, page) {
        if (page == Page.Calendar) state.visibleTasks().filter { it.dueAt != null }.sortedBy { it.dueAt }.groupBy { it.dueAt!!.day() }
        else emptyMap()
    }
    val sections = remember(state.tasks, now, search, selected) {
        when (page) {
            Page.Today -> {
                val (late, due) = state.todayTasks(now).partition { it.overdue(now) }
                listOf(Section("已逾期", late), Section("待办事项", due))
            }
            Page.Upcoming -> state.upcoming(now).groupBy { it.dueAt!!.day() }.map { (date, tasks) ->
                val label = when (date) {
                    today -> "今天"
                    today.plusDays(1) -> "明天"
                    else -> date.label()
                }
                Section(label, tasks)
            }
            Page.Calendar -> listOf(Section(selected.label(), calendar[selected].orEmpty()))
            Page.Lists -> {
                val (done, pending) = state.listTasks(requireNotNull(list).id).partition { it.completed }
                listOf(Section("未完成", pending), Section("已完成", done, true))
            }
            Page.Search -> listOf(Section(if (search.isBlank()) "全部任务" else "搜索结果",
                state.visibleTasks().filter { it.matches(search.trim()) }.sortedBy { it.completed }))
            Page.Completed -> listOf(Section("", state.completed()))
            Page.Settings -> emptyList()
        }.filter { it.tasks.isNotEmpty() }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val splitCalendar = page == Page.Calendar && wide && maxWidth >= 800.dp
        Column(Modifier.fillMaxSize()) {
            if (page == Page.Search) {
                KuiInput(search, onSearchChange, Modifier.fillMaxWidth().padding(bottom = 12.dp).trackTextFocus().focusRequester(searchRequester),
                    placeholder = "搜索标题、备注或标签",
                    leadingIcon = { KuiIcon(KuiIcons.Search, null) },
                    trailingIcon = if (search.isEmpty()) null else ({ Action("清空搜索", KuiIcons.X) { onSearchChange("") } }))
            }
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (splitCalendar) spacing.xl else 0.dp)) {
                if (splitCalendar) Box(Modifier.width(392.dp)) {
                    MonthGrid(today, selected, calendar.keys,
                        calendar.filterValues { tasks -> tasks.any { it.overdue(now) } }.keys, true) { selectedDay = it.toString() }
                }
                ScrollingList(Modifier.weight(1f)) {
                    if (page == Page.Calendar && !splitCalendar) item("calendar") {
                        MonthGrid(today, selected, calendar.keys,
                            calendar.filterValues { tasks -> tasks.any { it.overdue(now) } }.keys, wide) { selectedDay = it.toString() }
                    }
                    if (sections.isEmpty()) item("empty") {
                        val message = when (page) {
                            Page.Today -> "今天没有待办"
                            Page.Upcoming -> "最近 7 天没有待办"
                            Page.Calendar -> "${selected.label()} 没有任务"
                            Page.Lists -> "这份清单还没有任务"
                            Page.Search -> if (search.isBlank()) "还没有任务" else "没有找到匹配的任务"
                            else -> "还没有已完成的任务"
                        }
                        EmptyState(message, when (page) {
                            Page.Search -> if (search.isBlank()) "添加第一件事后，就能在这里找到它。" else "换个关键词，或试试搜索标签。"
                            Page.Completed -> "完成任务后，你的进展会留在这里。"
                            Page.Calendar -> "选一个日期，或在下方安排新的任务。"
                            else -> "在下方记下一件事，开始就很简单。"
                        }, if (page == Page.Search) KuiIcons.Search else if (page == Page.Calendar) KuiIcons.Calendar else KuiIcons.CheckCheck,
                            if (page == Page.Calendar) Modifier else Modifier.fillParentMaxHeight(.75f))
                    }
                    for (section in sections) {
                        if (section.name.isNotEmpty()) item("heading:${section.name}") {
                            Row(Modifier.fillMaxWidth().padding(top = spacing.md, bottom = spacing.xs).heightIn(min = 32.dp).then(if (section.collapsible) Modifier.clickable { expanded = !expanded } else Modifier),
                                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (section.collapsible) KuiIcon(if (expanded) KuiIcons.ChevronDown else KuiIcons.ChevronRight, null, size = 16.dp)
                                KuiText(section.name, variant = KuiTextVariant.Label,
                                    color = if (section.name == "已逾期") colors.destructive else colors.foreground)
                                Hint(section.tasks.size.toString())
                            }
                        }
                        if (section.collapsible && !expanded) continue
                        items(section.tasks, key = { it.id }) { task ->
                            TaskRow(task, if (list == null) lists[task.listId]?.name else null, now, page, wide,
                                subtasks = state.subtasks(task.id),
                                open = { open(task.id) },
                                toggle = { if (undo != null) undo.toggleComplete(task) else store.toggleComplete(task.id) },
                                delete = { deleting = task })
                            KuiSeparator(Modifier.padding(start = 44.dp), color = colors.border.copy(alpha = .55f))
                        }
                    }
                }
            }
            if (page in listOf(Page.Today, Page.Lists, Page.Calendar, Page.Upcoming)) {
                Box(Modifier.fillMaxWidth().kuiToastsAbove().padding(top = 12.dp, bottom = if (wide) 24.dp else 12.dp)) {
                    AddInput(
                        if (wide) "添加任务，试试：明天 9:00 交房租 #生活" else "添加任务，试试：明天 9:00 交租",
                        primary = true, multiline = true, focusTick = quickAddFocus,
                    ) { text ->
                        val day = when (page) {
                            Page.Lists -> null
                            Page.Calendar -> selected
                            else -> today
                        }
                        val added = store.quickAdd(text, list?.id ?: INBOX_ID, day, nowMillis()) ?: return@AddInput false
                        val due = added.dueAt?.day()
                        val outside = when (page) {
                            Page.Today -> due != null && due > today
                            Page.Calendar -> due != selected
                            Page.Upcoming -> due != null && due !in today..today.plusDays(6)
                            else -> added.listId != list?.id
                        }
                        if (outside) toast.show("已添加到${lists[added.listId]?.name.orEmpty()}", added.dueAt?.let { formatDueAt(it) },
                            action = KuiToastAction("查看") { open(added.id) }, durationMillis = 4000)
                        true
                    }
                }
            }
        }
    }
    deleting?.let { task ->
        DeleteConfirmation("删除「${task.title}」？", "任务及所有子任务都会删除。", { deleting = null }) {
            if (undo != null) undo.deleteTask(task) else store.deleteTask(task.id)
            deleting = null
        }
    }
}

@Composable
internal fun TaskCheck(task: Task, toggle: () -> Unit) {
    Box(Modifier.size(44.dp).semantics { contentDescription = task.title }
        .toggleable(task.completed, role = Role.Checkbox) { toggle() }, Alignment.Center) {
        KuiCheckbox(checked = task.completed, onCheckedChange = null)
    }
}

internal val priorities = listOf("无", "低", "中", "高")

@Composable
private fun TaskRow(task: Task, listName: String?, now: Long, page: Page, wide: Boolean, subtasks: List<Task>, open: () -> Unit, toggle: () -> Unit, delete: () -> Unit) {
    val colors = LocalKuiColors.current
    val clipboard = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    val spacing = LocalKuiSpacing.current
    Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 64.dp else 76.dp)
        .clip(RoundedCornerShape(LocalKuiRadius.current.md)).clickable(onClick = open), verticalAlignment = Alignment.CenterVertically) {
        TaskCheck(task, toggle)
        Column(Modifier.weight(1f).padding(vertical = LocalKuiSpacing.current.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            KuiText(task.title, color = if (task.completed) colors.mutedForeground else colors.foreground,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val due = task.dueAt?.let {
                when {
                    page == Page.Today && it.day() != now.day() -> formatDueAt(it, now)
                    page in listOf(Page.Today, Page.Calendar, Page.Upcoming) -> if (it.time() == KuiTime.Min) null else it.hhmm()
                    else -> formatDueAt(it, now)
                }
            }
            val meta = (listOfNotNull(listName) + task.tags.take(2).map { "#$it" } +
                if (subtasks.isNotEmpty()) listOf("${subtasks.count { it.completed }}/${subtasks.size} 子任务") else emptyList()).joinToString("  ·  ")
            if (due != null || meta.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                if (due != null) KuiText(due, variant = KuiTextVariant.Caption,
                    color = if (task.overdue(now)) colors.destructive else colors.mutedForeground)
                if (meta.isNotEmpty()) KuiText(meta, variant = KuiTextVariant.Caption, color = colors.mutedForeground,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (task.priority in 1..3) {
            val tint = when (task.priority) {
                3 -> colors.destructive
                2 -> colors.foreground
                else -> colors.mutedForeground
            }
            KuiIcon(KuiIcons.Flag, "${priorities[task.priority]}优先级", Modifier.padding(horizontal = spacing.sm), size = 16.dp, color = tint)
        }
        KuiDropdownMenu(menu, { menu = it }) {
            Action("任务选项", KuiIcons.Ellipsis) { menu = true }
            KuiDropdownMenuContent {
                KuiMenuItem(if (task.completed) "取消完成" else "完成", toggle)
                KuiMenuItem("编辑任务", open)
                KuiMenuItem("复制标题", { clipboard.setText(AnnotatedString(task.title)) })
                KuiMenuItem("删除任务", delete, destructive = true)
            }
        }
    }
}
