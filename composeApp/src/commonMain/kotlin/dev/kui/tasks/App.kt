package dev.kui.tasks

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.calendar.LocalKuiDateLocale
import dev.kui.ui.components.icon.*
import dev.kui.ui.components.separator.KuiSeparator
import dev.kui.ui.components.separator.KuiSeparatorOrientation
import dev.kui.ui.components.tabbar.KuiTabBar
import dev.kui.ui.components.tabbar.KuiTabBarItem
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.components.toast.KuiToaster
import dev.kui.ui.components.toast.KuiToasterState
import dev.kui.ui.components.toast.LocalKuiToaster
import dev.kui.ui.components.toast.rememberKuiToasterState
import dev.kui.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun App(
    store: TaskStore = rememberTaskStore(),
    desktopHost: DesktopHost? = null,
    sharedToaster: KuiToasterState? = null,
) {
    val state by store.state.collectAsState()
    val appearance = when (state.themeMode) {
        "dark" -> KuiAppearance.Dark
        "light" -> KuiAppearance.Light
        else -> KuiAppearance.System
    }
    val fallbackToaster = rememberKuiToasterState()
    val toasterState = sharedToaster ?: fallbackToaster
    KuiTheme(appearance = appearance, controlSizes = KuiControlSizes.Touch) {
        CompositionLocalProvider(
            LocalKuiDateLocale provides chineseLocale,
            LocalDesktopHost provides desktopHost,
        ) {
            KuiToaster(state = toasterState) {
                val toaster = LocalKuiToaster.current
                if (desktopHost != null) {
                    LaunchedEffect(desktopHost, store) {
                        desktopHost.reminderLoop?.invoke(store, toaster)
                    }
                }
                BoxWithConstraints(Modifier.fillMaxSize().background(LocalKuiColors.current.background).safeDrawingPadding()) {
                    val wide = maxWidth >= 720.dp
                    val typography = LocalKuiTypography.current
                    CompositionLocalProvider(
                        LocalKuiControlSizes provides if (desktopHost != null && wide) KuiControlSizes.Default else KuiControlSizes.Touch,
                        LocalKuiTypography provides if (wide) typography else typography.copy(
                            body = typography.body.copy(fontSize = 15.sp, lineHeight = 22.sp),
                            label = typography.label.copy(fontSize = 15.sp, lineHeight = 22.sp),
                        ),
                    ) {
                        Workspace(state, store, wide, desktopHost)
                    }
                    if (desktopHost?.dragging == true) DropOverlay()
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
private fun Workspace(state: AppState, store: TaskStore, wide: Boolean, desktopHost: DesktopHost?) {
    var page by rememberSaveable { mutableStateOf(Page.Today) }
    var listId by rememberSaveable { mutableStateOf<String?>(null) }
    var settingsFrom by rememberSaveable { mutableStateOf(Page.Lists) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var search by rememberSaveable { mutableStateOf("") }
    var quickAddFocus by remember { mutableIntStateOf(0) }
    var searchFocus by remember { mutableIntStateOf(0) }
    var showShortcuts by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(nowMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = nowMillis()
            delay(60_000 - now % 60_000)
        }
    }
    val sync = rememberSync(store, state)
    val toaster = LocalKuiToaster.current
    val undo = remember(store, desktopHost, toaster) {
        if (desktopHost != null) UndoController(store, toaster) else null
    }
    val lists = remember(state.lists) { state.visibleLists() }
    val list = lists.find { it.id == listId }
    val task = state.tasks.find { it.id == detail && !it.deleted }
    fun navigate(to: Page, id: String? = null) {
        if (to == Page.Settings) settingsFrom = if (page == Page.Today) Page.Today else Page.Lists
        page = to
        listId = id
    }
    fun create() { editorId = "" }
    fun requestQuickAdd() {
        val available = when (page) {
            Page.Today, Page.Upcoming, Page.Calendar -> true
            Page.Lists -> list != null
            else -> false
        }
        if (!available) navigate(Page.Today, null)
        quickAddFocus += 1
    }
    fun requestSearch() {
        navigate(Page.Search, null)
        searchFocus += 1
    }

    val quickAddRequest = desktopHost?.quickAddRequest ?: 0
    LaunchedEffect(quickAddRequest) {
        if (desktopHost != null && quickAddRequest > 0) requestQuickAdd()
    }
    val locateTaskId = desktopHost?.locateTaskId
    LaunchedEffect(locateTaskId) {
        val target = locateTaskId ?: return@LaunchedEffect
        if (store.state.value.visibleTasks().any { it.id == target }) detail = target
        desktopHost.locateTaskId = null
    }

    val overlayOpen = task != null || editorId != null || showShortcuts
    fun handleDesktopShortcut(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val action = shortcutAction(
            event.key, event.isCtrlPressed, event.isMetaPressed, event.isShiftPressed, event.isAltPressed,
        ) ?: return false
        return when (action) {
            ShortcutAction.Help -> {
                if (task != null || editorId != null) return false
                showShortcuts = !showShortcuts
                true
            }
            ShortcutAction.Close -> when {
                showShortcuts -> { showShortcuts = false; true }
                task != null -> { detail = null; true }
                editorId != null -> { editorId = null; true }
                page == Page.Search && search.isNotEmpty() -> { search = ""; true }
                else -> false
            }
            ShortcutAction.CompleteDetail -> {
                if (task == null) return false
                if (undo != null) undo.toggleComplete(task) else store.toggleComplete(task.id)
                detail = null
                true
            }
            ShortcutAction.Undo -> if (desktopHost?.hasTextFocus == true) false else undo?.undo() == true
            else -> {
                if (overlayOpen) return false
                when (action) {
                    ShortcutAction.QuickAdd -> requestQuickAdd()
                    ShortcutAction.Search -> requestSearch()
                    ShortcutAction.Today -> navigate(Page.Today, null)
                    ShortcutAction.Upcoming -> navigate(Page.Upcoming, null)
                    ShortcutAction.Calendar -> navigate(Page.Calendar, null)
                    ShortcutAction.Lists -> navigate(Page.Lists, null)
                    ShortcutAction.SearchPage -> requestSearch()
                    else -> return false
                }
                true
            }
        }
    }
    SideEffect {
        if (desktopHost != null) desktopHost.shortcutHandler = ::handleDesktopShortcut
    }
    DisposableEffect(desktopHost) {
        onDispose {
            if (desktopHost != null) desktopHost.shortcutHandler = null
        }
    }

    val pageOpacity = remember { Animatable(1f) }
    val motion = LocalKuiMotion.current
    LaunchedEffect(page, listId) {
        pageOpacity.snapTo(0f)
        pageOpacity.animateTo(1f, tween(motion.baseMillis))
    }
    val spacing = LocalKuiSpacing.current
    Row(Modifier.fillMaxSize()) {
        if (wide) {
            Navigation(state, now, page, list, true, ::navigate, ::create)
            KuiSeparator(orientation = KuiSeparatorOrientation.Vertical)
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.weight(1f).fillMaxWidth().imePadding(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 1000.dp).fillMaxSize()
                    .padding(horizontal = if (wide) spacing.xxl else spacing.lg)
                    .graphicsLayer { alpha = pageOpacity.value }) {
                    PageHeader(page, list, now, wide, if (page == Page.Settings) settingsFrom else Page.Lists,
                        ::navigate, ::create, { editorId = listId }, store)
                    when {
                        page == Page.Settings -> Settings(
                            state, store, sync, desktopHost, onShowShortcuts = { showShortcuts = true },
                        )
                        page == Page.Lists && list == null -> Navigation(state, now, page, null, false, ::navigate, ::create)
                        else -> key(page, list?.id) {
                            TaskPage(
                                page, list, state, store, now, wide,
                                search = search, onSearchChange = { search = it },
                                quickAddFocus = quickAddFocus, searchFocus = searchFocus,
                                undo = undo, open = { detail = it },
                            )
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
        TaskDetails(task, state, store, now, wide, undo) { detail = null }
    }
    if (showShortcuts) ShortcutsDialog { showShortcuts = false }
}

@Composable
private fun DropOverlay() {
    val colors = LocalKuiColors.current
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize()
                .background(colors.background, RoundedCornerShape(12.dp))
                .border(2.dp, colors.primary, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KuiIcon(KuiIcons.ListChecks, null, size = 28.dp, color = colors.primary)
                KuiText("松开以导入", variant = KuiTextVariant.Title)
                Hint("支持 .json 备份、.md / .txt 文件或文本任务，每行一条（最多 $MAX_DROP_TASKS 条）")
            }
        }
    }
}
