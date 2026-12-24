package dev.kui.ui.components.menu

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import dev.kui.ui.components.modal.rememberKuiModalTransition
import dev.kui.ui.components.overlay.KuiAlign
import dev.kui.ui.components.overlay.KuiAnchor
import dev.kui.ui.components.overlay.KuiAnchorGap
import dev.kui.ui.components.overlay.KuiAnchored
import dev.kui.ui.components.overlay.KuiFloatingCard
import dev.kui.ui.components.overlay.KuiFloatingLayer
import dev.kui.ui.components.overlay.KuiSide
import dev.kui.ui.components.overlay.kuiAnchor
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiSpacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Shared by the menus and Select. Not part of the public API.

/** Space between the border of a menu and its rows, if the app does not set it. */
internal val KuiMenuPadding = PaddingValues(4.dp)

/** Space in a row of a menu around its icon and text, if the app does not set it. */
internal val KuiMenuItemPadding: PaddingValues
    @Composable get() = PaddingValues(horizontal = LocalKuiSpacing.current.sm, vertical = 6.dp)

/** The space around the rows of a menu, and in each of them. Submenus have the same. */
internal data class KuiMenuPaddings(val content: PaddingValues, val item: PaddingValues)

internal val LocalKuiMenuPaddings = staticCompositionLocalOf<KuiMenuPaddings> { error("Not in a menu") }

/** The mouse has to rest this long on a row before its submenu opens. */
private const val SubmenuDelayMillis = 100L

/** How long the mouse may take across other rows on its way to an open submenu. */
private const val DetourMillis = 300L

/** As wide as the longest row. */
internal fun Modifier.kuiMenuWidth(): Modifier = widthIn(128.dp, 320.dp).width(IntrinsicSize.Max)

/** One menu with its submenus. */
internal class KuiMenu(
    val list: KuiMenuList = KuiMenuList(),
    private val requestOpen: (Boolean) -> Unit,
) {
    /** What the menu opens next to. */
    val anchor = KuiAnchor()

    /** The layer as large as the window that everything is drawn in. Positions of the mouse are relative to it. */
    val layer = KuiAnchor()

    /** Whether the user opened the menu with the keyboard. It then starts at the first row. */
    var openedByKeyboard = false

    /**
     * Whether the mouse button that opened the menu is still down. Compose stops reporting its moves
     * as soon as a layer with focus opens, so the layer gets the focus when the button is let go.
     */
    var isHeld by mutableStateOf(false)

    private var scope: CoroutineScope? = null
    private var hover: Job? = null
    private var mouse: Offset? = null
    private var leftRowAt: Offset = Offset.Zero

    fun open() = requestOpen(true)

    fun close() = requestOpen(false)

    fun openSubmenu(row: KuiMenuEntry, keyboard: Boolean) {
        val submenu = row.submenu ?: return
        hover?.cancel()
        if (row.list.opened == row) {
            if (keyboard) submenu.moveToFirst()
        } else {
            row.list.opened = row
            submenu.byKeyboard = keyboard
        }
    }

    fun attach(scope: CoroutineScope) {
        this.scope = scope
    }

    fun reset() {
        hover?.cancel()
        scope = null
        mouse = null
        list.opened = null
        list.current = null
        list.byKeyboard = false
    }

    // Mouse

    /** The menus that are open, the one on top first. */
    private fun openLists(): List<KuiMenuList> =
        generateSequence(list) { it.opened?.submenu }.toList().asReversed()

    private fun boundsOf(anchor: KuiAnchor): IntRect? = anchor.boundsIn(layer)

    private fun listAt(at: Offset): KuiMenuList? =
        openLists().firstOrNull { boundsOf(it.card)?.contains(at.round()) == true }

    private fun rowAt(at: Offset): KuiMenuEntry? =
        listAt(at)?.entries?.firstOrNull { it.enabled && boundsOf(it.anchor)?.contains(at.round()) == true }

    fun contains(at: Offset): Boolean = listAt(at) != null

    /** Where [at] is on the anchor, or `null` if it is outside. */
    fun onAnchor(at: Offset): Offset? {
        val size = anchor.coordinates?.takeIf { it.isAttached }?.size ?: return null
        val inside = at - (anchor.cornerIn(layer) ?: return null)
        return inside.takeIf { it.x >= 0f && it.y >= 0f && it.x < size.width && it.y < size.height }
    }

    fun mouseMoved(at: Offset) {
        // Scrolling with the keys moves rows under a mouse that rests. That does not count.
        if (at == mouse) return
        // Until the mouse has been in the menu, the row that the menu started at stays marked.
        val wasInside = mouse?.let { contains(it) } == true
        mouse = at
        val list = listAt(at) ?: return if (wasInside) leave() else Unit
        val row = rowAt(at) ?: return list.moveToNone()
        val opened = list.opened
        if (opened == row) {
            leftRowAt = at
            hover?.cancel()
            if (list.current != row) list.moveTo(row, keyboard = false)
        } else if (opened != null && isOnTheWayToSubmenu(at, opened)) {
            hover?.cancel()
            hover = scope?.launch {
                delay(DetourMillis)
                rest(row)
            }
        } else if (list.current != row) {
            rest(row)
        }
    }

    fun mouseReleased(at: Offset) {
        rowAt(at)?.onSelect?.invoke()
    }

    /** The mouse is on none of the menus. An open submenu stays, and its row stays marked. */
    private fun leave() {
        hover?.cancel()
        openLists().first().moveToNone()
    }

    private fun rest(row: KuiMenuEntry) {
        val list = row.list
        hover?.cancel()
        list.opened = null
        list.moveTo(row, keyboard = false)
        if (row.submenu != null) {
            hover = scope?.launch {
                delay(SubmenuDelayMillis)
                openSubmenu(row, keyboard = false)
            }
        }
    }

    /** People move in a straight line to the submenu, which crosses the rows below or above. */
    private fun isOnTheWayToSubmenu(at: Offset, row: KuiMenuEntry): Boolean {
        val submenu = row.submenu?.let { boundsOf(it.card) } ?: return false
        val parent = boundsOf(row.list.card) ?: return false
        val isRight = submenu.center.x > parent.center.x
        val edge = (if (isRight) submenu.left else submenu.right).toFloat()
        val behind = leftRowAt.copy(x = leftRowAt.x + if (isRight) -8f else 8f)
        return isInTriangle(at, behind, Offset(edge, submenu.top.toFloat()), Offset(edge, submenu.bottom.toFloat()))
    }
}

/**
 * Draws [menu] and its submenus.
 *
 * @param modifier applied to the card. It has to set the width.
 * @param movesTo for a menu that opens at the mouse: called when the right button is pressed elsewhere
 *   on the anchor, with the position on it.
 * @param paddings also for the submenus.
 * @param start the row to start at. Without one, that is the first when the keyboard opened the menu.
 * @param rows the content of a menu or submenu: something that scrolls and holds the rows of the list.
 */
@Composable
internal fun KuiMenuLayer(
    menu: KuiMenu,
    open: Boolean,
    modifier: Modifier,
    side: KuiSide,
    align: KuiAlign,
    gap: Dp = KuiAnchorGap,
    movesTo: ((Offset) -> Unit)? = null,
    paddings: KuiMenuPaddings,
    start: () -> KuiMenuEntry? = { null },
    rows: @Composable (KuiMenuList) -> Unit,
) {
    val currentMovesTo by rememberUpdatedState(movesTo)
    KuiFloatingLayer(
        open = open,
        onClose = menu::close,
        takesFocus = !menu.isHeld,
        modifier = Modifier.kuiMenuMouse(menu) { currentMovesTo },
    ) { progress ->
        val scope = rememberCoroutineScope()
        DisposableEffect(menu) {
            menu.attach(scope)
            menu.list.byKeyboard = menu.openedByKeyboard
            onDispose { menu.reset() }
        }
        CompositionLocalProvider(LocalKuiMenuPaddings provides paddings) {
            MenuLevel(menu, menu.list, null, menu.anchor, side, align, gap, 0.dp, progress, modifier, start, rows)
        }
    }
}

/**
 * Belongs on the layer around the menus. Marks the row under the mouse, and chooses it when the mouse
 * is let go.
 */
internal fun Modifier.kuiMenuMouse(
    menu: KuiMenu,
    movesTo: () -> ((Offset) -> Unit)? = { null },
): Modifier = this
    .kuiAnchor(menu.layer)
    .pointerInput(menu) {
        awaitPointerEventScope {
            var pressed = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.first()
                if (change.type != PointerType.Mouse) continue
                when (event.type) {
                    PointerEventType.Move, PointerEventType.Enter -> menu.mouseMoved(change.position)
                    PointerEventType.Press -> {
                        pressed = event.buttons.isPrimaryPressed && menu.contains(change.position)
                        val move = movesTo()
                        val onAnchor = menu.onAnchor(change.position)
                        if (move != null && onAnchor != null && event.buttons.isSecondaryPressed && !menu.contains(change.position)) {
                            // Otherwise the press closes the menu.
                            change.consume()
                            menu.list.opened = null
                            menu.list.moveToNone()
                            move(onAnchor)
                        }
                    }
                    PointerEventType.Release -> {
                        if (pressed) menu.mouseReleased(change.position)
                        pressed = false
                    }
                }
            }
        }
    }

@Composable
private fun MenuLevel(
    menu: KuiMenu,
    list: KuiMenuList,
    parent: KuiMenuEntry?,
    anchor: KuiAnchor,
    side: KuiSide,
    align: KuiAlign,
    gap: Dp,
    outset: Dp,
    progress: () -> Float,
    modifier: Modifier,
    start: () -> KuiMenuEntry?,
    rows: @Composable (KuiMenuList) -> Unit,
) {
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Ltr) Key.DirectionRight else Key.DirectionLeft
    val back = if (forward == Key.DirectionRight) Key.DirectionLeft else Key.DirectionRight

    fun onKey(event: KeyEvent): Boolean {
        val row = list.current
        return when {
            event.key == forward && row?.submenu != null -> {
                if (event.type == KeyEventType.KeyDown) menu.openSubmenu(row, keyboard = true)
                true
            }
            event.key == back && parent != null -> {
                if (event.type == KeyEventType.KeyDown) {
                    parent.list.moveTo(parent, keyboard = true)
                    parent.list.opened = null
                }
                true
            }
            else -> list.onKey(event)
        }
    }

    KuiAnchored(anchor, side, align, progress, gap, outset) {
        KuiFloatingCard(
            onDismiss = menu::close,
            modifier = modifier
                .kuiAnchor(list.card)
                // Before the scrolling content, which would take these two.
                .onPreviewKeyEvent { (it.key == Key.PageUp || it.key == Key.PageDown) && onKey(it) }
                .onKeyEvent(::onKey)
                .focusRequester(list.cardFocus)
                .focusable()
                .semantics { collectionInfo = CollectionInfo(list.entries.size, 1) },
        ) {
            rows(list)
        }
    }
    LaunchedEffect(list) {
        val byKeyboard = list.byKeyboard
        // Takes the keys until a row has the focus. When the mouse opens a submenu, it stays on the row it is on.
        if (parent == null) list.cardFocus.requestFocus()
        val first = start()
        if (first != null) list.moveTo(first, byKeyboard) else if (byKeyboard) list.moveToFirst()
    }

    for (row in list.entries) {
        val submenu = row.submenu ?: continue
        key(row) { Submenu(menu, row, submenu, progress, rows) }
    }
}

@Composable
private fun Submenu(
    menu: KuiMenu,
    row: KuiMenuEntry,
    list: KuiMenuList,
    parentProgress: () -> Float,
    rows: @Composable (KuiMenuList) -> Unit,
) {
    val open = row.list.opened == row
    val motion = LocalKuiMotion.current
    val transition = rememberKuiModalTransition()
    val locals = list.locals
    if ((open || transition.present) && locals != null) {
        transition.Run(open, openMillis = motion.fastMillis, closeMillis = motion.fastMillis)
        DisposableEffect(list) {
            onDispose { list.opened = null }
        }
        CompositionLocalProvider(locals) {
            MenuLevel(
                menu = menu,
                list = list,
                parent = row,
                anchor = row.anchor,
                side = KuiSide.End,
                align = KuiAlign.Start,
                gap = 0.dp,
                // To the edge of the menu, so that the first row of the submenu is level with this one.
                outset = LocalKuiMenuPaddings.current.content.calculateTopPadding(),
                progress = { minOf(transition.progress, parentProgress()) },
                modifier = Modifier.kuiMenuWidth(),
                start = { null },
                rows = rows,
            )
        }
    }
}

/**
 * Belongs around or on the button of a menu. Opens the menu when the mouse is pressed on it, and for
 * [Key.DirectionDown] if [opensWithDown]. A click, a tap, Enter, and Space are up to the button.
 */
internal fun Modifier.kuiMenuTrigger(
    menu: KuiMenu,
    enabled: () -> Boolean,
    opensWithDown: Boolean,
    isOpen: () -> Boolean,
): Modifier = this
    .kuiAnchor(menu.anchor)
    .onPreviewKeyEvent {
        menu.openedByKeyboard = true
        false
    }
    .onKeyEvent {
        val opens = opensWithDown && enabled() && it.key == Key.DirectionDown && it.type == KeyEventType.KeyDown && !isOpen()
        if (opens) menu.open()
        opens
    }
    .pointerInput(menu) { openByPress(menu, enabled, isOpen) }

/**
 * Opens the menu when the mouse is pressed on the button, and chooses the item where it is let go.
 */
private suspend fun PointerInputScope.openByPress(
    menu: KuiMenu,
    enabled: () -> Boolean,
    isOpen: () -> Boolean,
) = awaitEachGesture {
    // After the button: only a press on it counts, not one next to it.
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
    menu.openedByKeyboard = false
    if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
    if (!down.isConsumed || isOpen() || !enabled()) return@awaitEachGesture
    openAndFollow(menu, down) { menu.open() }
}

/**
 * Opens [menu] while the mouse is pressed. Hovers the rows while it is held and dragged, and chooses
 * the row where it is let go. The events still come to where the press began.
 */
internal suspend fun AwaitPointerEventScope.openAndFollow(menu: KuiMenu, down: PointerInputChange, open: () -> Unit) {
    var dragged = false
    menu.isHeld = true
    try {
        open()
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            val at = (menu.anchor.cornerIn(menu.layer) ?: Offset.Zero) + change.position
            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) dragged = true
            if (change.changedToUpIgnoreConsumed()) {
                // The menu is open already. A click might close it again.
                change.consume()
                if (dragged) {
                    val inside = change.position.x >= 0f && change.position.y >= 0f &&
                        change.position.x < size.width && change.position.y < size.height
                    if (menu.contains(at)) menu.mouseReleased(at) else if (!inside) menu.close()
                }
                break
            }
            if (dragged) menu.mouseMoved(at)
        }
    } finally {
        menu.isHeld = false
    }
}
