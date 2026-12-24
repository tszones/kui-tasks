package dev.kui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.kui.ui.components.toast.KuiToasterState
import dev.kui.ui.theme.KuiAppearance
import dev.kui.ui.theme.KuiTheme
import dev.kui.ui.theme.LocalKuiColors
import kotlinx.coroutines.delay
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.awt.dnd.DropTargetListener
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlin.math.roundToInt

private const val WINDOW_TITLE = "Kui Tasks"

fun main() = application {
    val store = remember { TaskStore(DesktopLocalStore()) }
    val state by store.state.collectAsState()
    val toaster = remember { KuiToasterState() }
    val appearance = when (state.themeMode) {
        "dark" -> KuiAppearance.Dark
        "light" -> KuiAppearance.Light
        else -> KuiAppearance.System
    }

    val windowStore = remember { DesktopWindowStore() }
    val saved = remember { windowStore.load() }
    val windowState: WindowState = rememberWindowState(
        size = DpSize(saved.width.dp, saved.height.dp),
        position = if (saved.x != null && saved.y != null) {
            WindowPosition(saved.x.dp, saved.y.dp)
        } else {
            WindowPosition.PlatformDefault
        },
    )

    var maximized by remember { mutableStateOf(saved.maximized) }
    var windowVisible by remember { mutableStateOf(true) }
    // Physical pixels of the last floating (not maximized) window bounds.
    var floatingBounds by remember { mutableStateOf(Rectangle()) }
    var density by remember { mutableStateOf(1f) }
    var saveTick by remember { mutableStateOf(0) }
    val windowRef = remember { mutableStateOf<ComposeWindow?>(null) }
    val trayRef = remember { mutableStateOf<DesktopTray?>(null) }

    fun persistWindow() {
        val window = windowRef.value ?: return
        val bounds = if (maximized) {
            floatingBounds
        } else {
            Rectangle(window.bounds).also { floatingBounds = it }
        }
        if (bounds.width <= 0 || bounds.height <= 0) return
        val scale = density.takeIf { it > 0f } ?: 1f
        runCatching {
            windowStore.save(
                WindowSettings(
                    x = (bounds.x / scale).roundToInt(),
                    y = (bounds.y / scale).roundToInt(),
                    width = (bounds.width / scale).roundToInt().coerceAtLeast(MIN_WINDOW_WIDTH),
                    height = (bounds.height / scale).roundToInt().coerceAtLeast(MIN_WINDOW_HEIGHT),
                    maximized = maximized,
                ),
            )
        }
    }

    fun recordBounds(window: ComposeWindow) {
        if (!maximized && window.extendedState and Frame.ICONIFIED == 0) {
            floatingBounds = Rectangle(window.bounds)
        }
        saveTick += 1
    }

    fun maximize() {
        val window = windowRef.value ?: return
        if (maximized) return
        floatingBounds = Rectangle(window.bounds)
        maximized = true
        window.setBounds(GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds)
        saveTick += 1
    }

    fun restore() {
        val window = windowRef.value ?: return
        if (!maximized) return
        maximized = false
        if (floatingBounds.width > 0 && floatingBounds.height > 0) {
            window.setBounds(floatingBounds)
        }
        saveTick += 1
    }

    fun toggleMaximize() {
        if (maximized) restore() else maximize()
    }

    fun showWindowNow(window: ComposeWindow) {
        windowVisible = true
        if (window.extendedState and Frame.ICONIFIED != 0) {
            window.extendedState = window.extendedState and Frame.ICONIFIED.inv()
        }
        window.isVisible = true
        window.toFront()
        window.requestFocus()
    }

    fun showWindow() {
        val window = windowRef.value ?: return
        EventQueue.invokeLater { showWindowNow(window) }
    }

    fun hideWindow() {
        val window = windowRef.value ?: return
        EventQueue.invokeLater {
            windowVisible = false
            window.isVisible = false
        }
    }

    fun toggleWindow() {
        val window = windowRef.value ?: return
        EventQueue.invokeLater {
            val visible = window.isVisible && window.extendedState and Frame.ICONIFIED == 0
            if (visible) {
                windowVisible = false
                window.isVisible = false
            } else {
                showWindowNow(window)
            }
        }
    }

    val host = remember {
        DesktopHost(
            exportBackup = { s, t -> DesktopTransfer.exportBackup(s, t, windowRef.value) },
            exportMarkdown = { s, t -> DesktopTransfer.exportMarkdown(s, t, windowRef.value) },
            importBackup = { s, t -> DesktopTransfer.importBackup(s, t, windowRef.value) },
        ).also { created ->
            created.reminderLoop = { s, t ->
                DesktopReminderService(
                    store = s,
                    toaster = t,
                    host = created,
                    tray = { trayRef.value },
                    showWindow = { showWindow() },
                ).run()
            }
        }
    }

    fun quit() {
        persistWindow()
        trayRef.value?.close()
        trayRef.value = null
        exitApplication()
    }

    fun requestClose() {
        if (host.trayAvailable && store.state.value.closeToTray) {
            persistWindow()
            hideWindow()
        } else {
            quit()
        }
    }

    Window(
        onCloseRequest = ::requestClose,
        state = windowState,
        visible = windowVisible,
        title = WINDOW_TITLE,
        undecorated = true,
        transparent = false,
        resizable = true,
        onPreviewKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else {
                when {
                    (event.isCtrlPressed || event.isMetaPressed) && event.key == Key.Q -> {
                        quit()
                        true
                    }
                    event.key == Key.F11 -> {
                        toggleMaximize()
                        true
                    }
                    host.shortcutHandler?.invoke(event) == true -> true
                    else -> false
                }
            }
        },
    ) {
        val windowDensity = LocalDensity.current.density

        KuiTheme(appearance = appearance) {
            val colors = LocalKuiColors.current
            Column(Modifier.fillMaxSize().background(colors.background)) {
                KuiDesktopTitleBar(
                    window = window,
                    title = WINDOW_TITLE,
                    maximized = maximized,
                    onMinimize = { window.extendedState = window.extendedState or Frame.ICONIFIED },
                    onToggleMaximize = ::toggleMaximize,
                    onClose = ::requestClose,
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    App(store, host, toaster)
                }
            }
            LaunchedEffect(window, colors.background) {
                val awtColor = java.awt.Color(colors.background.toArgb())
                window.background = awtColor
                window.contentPane?.background = awtColor
            }
        }

        SideEffect {
            density = windowDensity
            windowRef.value = window
        }

        DisposableEffect(window) {
            window.minimumSize = Dimension(
                (MIN_WINDOW_WIDTH * windowDensity).roundToInt(),
                (MIN_WINDOW_HEIGHT * windowDensity).roundToInt(),
            )
            runCatching { loadDesktopIcon(64)?.let { window.iconImage = it } }
            val listener = object : ComponentAdapter() {
                override fun componentMoved(e: ComponentEvent) = recordBounds(window)
                override fun componentResized(e: ComponentEvent) = recordBounds(window)
            }
            window.addComponentListener(listener)
            onDispose {
                window.removeComponentListener(listener)
                if (windowRef.value === window) windowRef.value = null
            }
        }

        DisposableEffect(window, store, host, toaster) {
            val dropListener = object : DropTargetListener {
                override fun dragEnter(dtde: DropTargetDragEvent) {
                    if (DesktopTransfer.isAcceptedTransferable(dtde.transferable)) {
                        dtde.acceptDrag(DnDConstants.ACTION_COPY)
                        host.dragging = true
                    } else {
                        dtde.rejectDrag()
                    }
                }

                override fun dragOver(dtde: DropTargetDragEvent) {
                    if (DesktopTransfer.isAcceptedTransferable(dtde.transferable)) {
                        dtde.acceptDrag(DnDConstants.ACTION_COPY)
                    } else {
                        dtde.rejectDrag()
                    }
                }

                override fun dropActionChanged(dtde: DropTargetDragEvent) = Unit

                override fun dragExit(dte: DropTargetEvent) {
                    host.dragging = false
                }

                override fun drop(dtde: DropTargetDropEvent) {
                    host.dragging = false
                    val transferable = runCatching { dtde.transferable }.getOrNull()
                    if (transferable == null || !DesktopTransfer.isAcceptedTransferable(transferable)) {
                        dtde.rejectDrop()
                        return
                    }
                    dtde.acceptDrop(DnDConstants.ACTION_COPY)
                    val complete = runCatching {
                        DesktopTransfer.handleDrop(store, toaster, transferable)
                    }.getOrDefault(false)
                    dtde.dropComplete(complete)
                }
            }
            val dropTarget = runCatching {
                DropTarget(window, DnDConstants.ACTION_COPY, dropListener, true)
            }.getOrNull()
            onDispose {
                host.dragging = false
                if (dropTarget != null) {
                    runCatching { dropTarget.removeDropTargetListener(dropListener) }
                    runCatching { if (window.dropTarget === dropTarget) window.dropTarget = null }
                }
            }
        }

        DisposableEffect(window, host) {
            val tray = DesktopTray.create(
                onToggle = { toggleWindow() },
                onQuickAdd = {
                    showWindow()
                    host.requestQuickAdd()
                },
                onQuit = { quit() },
                onReminderClick = { id ->
                    showWindow()
                    host.locateTask(id)
                },
            )
            trayRef.value = tray
            host.trayAvailable = tray != null
            onDispose {
                tray?.close()
                if (trayRef.value === tray) trayRef.value = null
                host.trayAvailable = false
            }
        }

        LaunchedEffect(window) {
            val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
            val width = (saved.width * windowDensity).roundToInt().coerceAtMost(screen.width)
            val height = (saved.height * windowDensity).roundToInt().coerceAtMost(screen.height)
            val initial = if (saved.x != null && saved.y != null) {
                val x = (saved.x * windowDensity).roundToInt()
                val y = (saved.y * windowDensity).roundToInt()
                fitToScreen(Rectangle(x, y, width, height), screen)
            } else {
                Rectangle(
                    screen.x + (screen.width - width) / 2,
                    screen.y + (screen.height - height) / 2,
                    width,
                    height,
                )
            }
            window.setBounds(initial)
            floatingBounds = initial
            if (saved.maximized) {
                // The state starts as maximized so the title bar shows the restore glyph at once;
                // apply the screen bounds after Compose has set the initial size.
                withFrameNanos { }
                if (windowRef.value === window) {
                    maximized = true
                    window.setBounds(screen)
                }
            }
        }

        LaunchedEffect(saveTick) {
            if (saveTick == 0) return@LaunchedEffect
            delay(250)
            persistWindow()
        }
    }
}

private fun fitToScreen(bounds: Rectangle, screen: Rectangle): Rectangle {
    val width = bounds.width.coerceAtMost(screen.width)
    val height = bounds.height.coerceAtMost(screen.height)
    val x = bounds.x.coerceIn(screen.x, screen.x + screen.width - width)
    val y = bounds.y.coerceIn(screen.y, screen.y + screen.height - height)
    return Rectangle(x, y, width, height)
}

@Composable
internal actual fun rememberTaskStore(): TaskStore = remember { TaskStore(DesktopLocalStore()) }

class DesktopLocalStore(
    private val directory: Path = Path.of(System.getProperty("user.home"), ".kui-tasks"),
) : LocalStore {
    private val file = directory.resolve("state.json")

    override fun load(): String? = if (Files.notExists(file)) null else Files.readString(file)

    override fun save(json: String) {
        Files.createDirectories(directory)
        val temporary = Files.createTempFile(directory, "state", ".tmp")
        try {
            Files.writeString(temporary, json)
            Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
