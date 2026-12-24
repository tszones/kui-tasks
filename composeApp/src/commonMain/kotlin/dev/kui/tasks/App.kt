package dev.kui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.calendar.LocalKuiDateLocale
import dev.kui.ui.components.icon.*
import dev.kui.ui.components.separator.KuiSeparator
import dev.kui.ui.components.separator.KuiSeparatorOrientation
import dev.kui.ui.components.tabbar.KuiTabBar
import dev.kui.ui.components.tabbar.KuiTabBarItem
import dev.kui.ui.components.toast.KuiToaster
import dev.kui.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun App(store: TaskStore = rememberTaskStore()) {
    val state by store.state.collectAsState()
    val appearance = when (state.themeMode) {
        "dark" -> KuiAppearance.Dark
        "light" -> KuiAppearance.Light
        else -> KuiAppearance.System
    }
    KuiTheme(appearance = appearance, controlSizes = KuiControlSizes.Touch) {
        CompositionLocalProvider(LocalKuiDateLocale provides chineseLocale) {
            KuiToaster {
                BoxWithConstraints(Modifier.fillMaxSize().background(LocalKuiColors.current.background).safeDrawingPadding()) {
                    Workspace(state, store, maxWidth >= 720.dp)
                }
            }
        }
    }
}

internal enum class Page(val label: String, val icon: ImageVector) {
    Today("今天", KuiIcons.CalendarCheck), Upcoming("最近 7 天", KuiIcons.Clock),
    Calendar("日历", KuiIcons.CalendarDays), Lists("清单", KuiIcons.List),
    Search("搜索", KuiIcons.Search), Completed("已完成", KuiIcons.CircleCheck), Settings("设置", KuiIcons.Settings)
}

@Composable
private fun Workspace(state: AppState, store: TaskStore, wide: Boolean) {
    var page by rememberSaveable { mutableStateOf(Page.Today) }
    var listId by rememberSaveable { mutableStateOf<String?>(null) }
    var settingsFrom by rememberSaveable { mutableStateOf(Page.Lists) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(nowMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = nowMillis()
            delay(60_000 - now % 60_000)
        }
    }
    val sync = rememberSync(store, state)
    val lists = remember(state.lists) { state.visibleLists() }
    val list = lists.find { it.id == listId }
    val task = state.tasks.find { it.id == detail && !it.deleted }
    fun navigate(to: Page, id: String? = null) {
        if (to == Page.Settings) settingsFrom = if (page == Page.Today) Page.Today else Page.Lists
        page = to
        listId = id
    }
    fun create() { editorId = "" }
    Row(Modifier.fillMaxSize()) {
        if (wide) {
            Navigation(state, now, page, list, true, ::navigate, ::create)
            KuiSeparator(orientation = KuiSeparatorOrientation.Vertical)
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.weight(1f).fillMaxWidth().imePadding(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 840.dp).fillMaxSize().padding(horizontal = if (wide) 32.dp else 16.dp)) {
                    PageHeader(page, list, now, wide, if (page == Page.Settings) settingsFrom else Page.Lists,
                        ::navigate, ::create, { editorId = listId }, store)
                    when {
                        page == Page.Settings -> Settings(state, store, sync)
                        page == Page.Lists && list == null -> Navigation(state, now, page, null, false, ::navigate, ::create)
                        else -> key(page, list?.id) {
                            TaskPage(page, list, state, store, now, wide) { detail = it }
                        }
                    }
                }
            }
            if (!wide) {
                KuiTabBar {
                    for (tab in listOf(Page.Today, Page.Upcoming, Page.Calendar, Page.Lists, Page.Search)) {
                        KuiTabBarItem(
                            selected = tab == when (page) {
                                Page.Settings -> settingsFrom
                                Page.Completed -> Page.Lists
                                else -> page
                            },
                            onClick = { navigate(tab) }, label = if (tab == Page.Upcoming) "最近" else tab.label,
                        ) { KuiIcon(tab.icon, null) }
                    }
                }
            }
        }
    }
    val editing = lists.find { it.id == editorId }
    if (editorId == "" || editing != null) {
        ListEditor(editing, store, onDismiss = { editorId = null }) {
            editorId = null
            navigate(Page.Lists, it)
        }
    }
    if (task != null) key(task.id) {
        TaskDetails(task, state, store, now, wide) { detail = null }
    }
}
