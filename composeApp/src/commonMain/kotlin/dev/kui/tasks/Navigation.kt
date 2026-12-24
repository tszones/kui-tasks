package dev.kui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.button.*
import dev.kui.ui.components.dialog.*
import dev.kui.ui.components.dropdownmenu.*
import dev.kui.ui.components.icon.*
import dev.kui.ui.components.input.KuiInput
import dev.kui.ui.components.label.KuiLabel
import dev.kui.ui.components.menu.KuiMenuItem
import dev.kui.ui.components.separator.KuiSeparator
import dev.kui.ui.components.text.*
import dev.kui.ui.components.surface.KuiSurface
import dev.kui.ui.theme.*

private val icons = linkedMapOf(
    "list" to KuiIcons.List, "star" to KuiIcons.Star, "flag" to KuiIcons.Flag,
    "inbox" to KuiIcons.Inbox, "tag" to KuiIcons.Tag, "calendar" to KuiIcons.Calendar,
)
private val palette = linkedMapOf(
    "#64748B" to "灰", "#3170C8" to "蓝", "#168682" to "青", "#3D8B40" to "绿",
    "#C18A18" to "黄", "#DB6F27" to "橙", "#CE4552" to "红", "#8951C6" to "紫",
)
private fun String.tint() = Color(removePrefix("#").toIntOrNull(16)?.or(0xff000000.toInt()) ?: 0xff64748b.toInt())

@Composable
internal fun Navigation(
    state: AppState, now: Long, page: Page, selected: TaskList?, sidebar: Boolean,
    navigate: (Page, String?) -> Unit, create: () -> Unit,
) {
    val colors = LocalKuiColors.current
    val counts = remember(state.tasks) { state.tasks.filterNot { it.deleted || it.completed }.groupingBy { it.listId }.eachCount() }
    val spacing = LocalKuiSpacing.current
    val panel = if (sidebar) Modifier.width(228.dp).background(colors.muted.copy(alpha = .4f)).padding(spacing.md) else Modifier
    Column(panel.fillMaxHeight()) {
        if (sidebar) Row(Modifier.height(72.dp).padding(start = spacing.md), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(28.dp).background(colors.primary, RoundedCornerShape(7.dp)), Alignment.Center) {
                KuiIcon(KuiIcons.ListChecks, null, color = colors.primaryForeground)
            }
            KuiText("Kui Tasks", variant = KuiTextVariant.Title)
        }
        ScrollingList(Modifier.weight(1f)) {
            if (sidebar) {
                items(listOf(Page.Today, Page.Upcoming, Page.Calendar, Page.Search, Page.Completed)) { target ->
                    val count = when (target) {
                        Page.Today -> state.todayTasks(now).size
                        Page.Upcoming -> state.upcoming(now).size
                        else -> null
                    }
                    NavItem(target.label, target.icon, page == target, count) { navigate(target, null) }
                }
                item {
                    KuiSeparator(Modifier.padding(vertical = 12.dp))
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Hint("清单", Modifier.weight(1f))
                        Action("新建清单", KuiIcons.Plus, create)
                    }
                }
            }
            if (!sidebar) item { Hint("按清单整理，让每件事各得其所。", Modifier.padding(bottom = spacing.xl)) }
            if (sidebar) items(state.visibleLists(), key = { it.id }) { list ->
                NavItem(list.name, icons[list.icon] ?: KuiIcons.List, selected?.id == list.id, counts[list.id] ?: 0, list.color.tint()) {
                    navigate(Page.Lists, list.id)
                }
            } else items(state.visibleLists().chunked(2), key = { it.first().id }) { pair ->
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth >= 700.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
                            for (list in pair) Box(Modifier.weight(1f)) {
                                ListCard(list, counts[list.id] ?: 0) { navigate(Page.Lists, list.id) }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    } else Column {
                        for (list in pair) ListCard(list, counts[list.id] ?: 0) { navigate(Page.Lists, list.id) }
                    }
                }
            }
            if (!sidebar) item {
                KuiSeparator(Modifier.padding(vertical = spacing.lg))
                NavItem("已完成", Page.Completed.icon) { navigate(Page.Completed, null) }
                NavItem("设置", Page.Settings.icon) { navigate(Page.Settings, null) }
            }
        }
        if (sidebar) {
            KuiSeparator(Modifier.padding(vertical = 8.dp))
            NavItem("设置", Page.Settings.icon, page == Page.Settings) { navigate(Page.Settings, null) }
        }
    }
}

@Composable
private fun ListCard(list: TaskList, count: Int, open: () -> Unit) {
    val spacing = LocalKuiSpacing.current
    val colors = LocalKuiColors.current
    KuiSurface(Modifier.fillMaxWidth().padding(bottom = spacing.md)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(spacing.lg),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
            KuiSurface(color = colors.muted, border = null) {
                Box(Modifier.size(44.dp), Alignment.Center) {
                    KuiIcon(icons[list.icon] ?: KuiIcons.List, null, color = list.color.tint())
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                KuiText(list.name, variant = KuiTextVariant.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Hint(if (count == 0) "暂无待办" else "$count 项待办")
            }
            KuiIcon(KuiIcons.ChevronRight, null, size = 16.dp, color = colors.mutedForeground)
        }
    }
}

@Composable
private fun NavItem(title: String, icon: ImageVector, selected: Boolean = false, count: Int? = null,
                    tint: Color? = null, onClick: () -> Unit) {
    val colors = LocalKuiColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(LocalKuiRadius.current.md))
        .background(if (selected) colors.accent else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KuiIcon(icon, null, size = 18.dp, color = tint ?: if (selected) colors.foreground else colors.mutedForeground)
        KuiText(title, Modifier.weight(1f), if (selected) KuiTextVariant.Label else KuiTextVariant.Body,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Hint(count.toString())
    }
}

@Composable
internal fun PageHeader(
    page: Page, list: TaskList?, now: Long, wide: Boolean, back: Page, navigate: (Page, String?) -> Unit,
    create: () -> Unit, edit: () -> Unit, store: TaskStore,
) {
    val spacing = LocalKuiSpacing.current
    Row(Modifier.fillMaxWidth().padding(top = if (wide) spacing.xxl else spacing.lg, bottom = spacing.lg).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (!wide && (list != null || page == Page.Completed || page == Page.Settings)) {
            Action("返回${back.label}", KuiIcons.ArrowLeft) { navigate(back, null) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (page == Page.Today) Hint(now.day().label())
            KuiText(list?.name ?: page.label, variant = if (wide || page == Page.Calendar) KuiTextVariant.Heading else KuiTextVariant.Display,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val caption = when (page) {
                Page.Today -> store.state.value.todayTasks(now).size.let { if (it == 0) "留一点时间，给自己。" else "$it 项待办，一件件来。" }
                Page.Upcoming -> "把这一周，安排得从容一些。"
                Page.Calendar -> "每一个日子，都有自己的节奏。"
                Page.Search -> "从标题、备注和标签中查找。"
                Page.Completed -> "做过的每一件小事，都算数。"
                Page.Settings -> "让 Kui Tasks 更适合你。"
                else -> null
            }
            if (caption != null && page != Page.Calendar) Hint(caption)
        }
        if (page == Page.Lists && list == null) Action("新建清单", KuiIcons.Plus, create)
        if (list != null && list.id != INBOX_ID) {
            var open by remember { mutableStateOf(false) }
            var confirm by remember { mutableStateOf(false) }
            KuiDropdownMenu(open, { open = it }) {
                Action("清单选项", KuiIcons.Ellipsis) { open = true }
                KuiDropdownMenuContent {
                    KuiMenuItem("编辑清单", edit, leadingIcon = { KuiIcon(KuiIcons.Pencil, null) })
                    KuiMenuItem("删除清单", { confirm = true }, destructive = true)
                }
            }
            if (confirm) DeleteConfirmation("删除「${list.name}」？", "清单内的任务会移到收集箱。", { confirm = false }) {
                store.deleteList(list.id)
                navigate(Page.Lists, INBOX_ID)
            }
        }
        if (!wide && page == Page.Today) Action("设置", KuiIcons.Settings) { navigate(Page.Settings, null) }
    }
}

@Composable
internal fun ListEditor(list: TaskList?, store: TaskStore, onDismiss: () -> Unit, saved: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(list?.name.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(list?.color ?: palette.keys.first()) }
    var icon by rememberSaveable { mutableStateOf(list?.icon ?: "list") }
    val colors = LocalKuiColors.current
    KuiDialog(true, onDismiss) {
        KuiDialogHeader { KuiDialogTitle(if (list == null) "新建清单" else "编辑清单") }
        KuiDialogContent {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KuiInput(name, { name = it }, Modifier.fillMaxWidth().trackTextFocus(), placeholder = "清单名称")
                KuiLabel("颜色")
                FlowRow {
                    for ((value, label) in palette) {
                        Box(Modifier.size(40.dp).semantics { contentDescription = label + "色" }.clickable { color = value }, Alignment.Center) {
                            Box(Modifier.size(30.dp).border(1.dp, if (value == color) colors.foreground else Color.Transparent, CircleShape)
                                .padding(4.dp).background(value.tint(), CircleShape))
                        }
                    }
                }
                KuiLabel("图标")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((key, image) in icons) {
                        Box(Modifier.size(40.dp).background(if (key == icon) colors.secondary else Color.Transparent, RoundedCornerShape(6.dp))) {
                            Action(key, image) { icon = key }
                        }
                    }
                }
            }
        }
        KuiDialogFooter {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KuiButton(onDismiss, variant = KuiButtonVariant.Outline) { KuiButtonText("取消") }
                KuiButton(onClick = {
                    if (list == null) saved(store.addList(name, color, icon).id)
                    else {
                        store.updateList(list.copy(name = name, color = color, icon = icon))
                        saved(list.id)
                    }
                }, enabled = name.isNotBlank()) { KuiButtonText(if (list == null) "创建" else "保存") }
            }
        }
    }
}
