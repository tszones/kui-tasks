package dev.kui.ui.components.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import dev.kui.ui.components.overlay.KuiAnchor
import dev.kui.ui.components.overlay.kuiAnchor
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiControlSizes
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.LocalKuiTypography
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** One row that can be chosen in a [KuiMenuList]. */
internal class KuiMenuEntry(val list: KuiMenuList) {
    /** What typing the first letters looks for. */
    var text: String by mutableStateOf("")
    var enabled: Boolean by mutableStateOf(true)

    /** Called for Enter and Space, a click, a tap, and by screen readers. */
    var onSelect: () -> Unit = {}

    val anchor = KuiAnchor()
    val focusRequester = FocusRequester()
    var pressed by mutableStateOf(false)

    /** The submenu that this row opens. */
    var submenu: KuiMenuList? by mutableStateOf(null)
}

/**
 * The rows of one menu, or of one submenu, and which of them the user is on.
 *
 * That row has the keyboard focus, also when the mouse put it there, so that screen readers follow.
 * When the user is on none, the card has the focus and still gets the keys.
 */
internal open class KuiMenuList {
    private val registered = mutableStateListOf<KuiMenuEntry>()

    /** From top to bottom, whatever order they were added in. */
    open val entries: List<KuiMenuEntry> by derivedStateOf {
        registered.sortedBy { it.anchor.coordinates?.takeIf(LayoutCoordinates::isAttached)?.positionInWindow()?.y ?: 0f }
    }

    var current: KuiMenuEntry? by mutableStateOf(null)

    /** `false` when a search field keeps the keyboard focus. The row that the user is on is then only marked. */
    open val rowsTakeFocus: Boolean get() = true

    /** Where the arrow keys and typing go on from. */
    protected open val position: KuiMenuEntry? get() = current

    /** Whether the user got to [current] with the keyboard. It then has a focus ring and is scrolled into view. */
    var byKeyboard by mutableStateOf(false)

    /** The card around the rows. */
    val card = KuiAnchor()
    val cardFocus = FocusRequester()

    /** The row whose submenu is open. */
    var opened: KuiMenuEntry? by mutableStateOf(null)

    /** The surroundings of the row that opens this list, if it is a submenu. It is drawn elsewhere. */
    var locals: CompositionLocalContext? by mutableStateOf(null)

    private val typing = KuiTyping()
    private var pressedKey: Key? = null

    fun add(entry: KuiMenuEntry) {
        registered += entry
    }

    fun remove(entry: KuiMenuEntry) {
        registered -= entry
        if (current == entry) current = null
    }

    open fun moveTo(entry: KuiMenuEntry, keyboard: Boolean) {
        byKeyboard = keyboard
        entry.focusRequester.requestFocus()
    }

    open fun moveToNone() {
        if (current != null) cardFocus.requestFocus()
    }

    fun moveToFirst() {
        entries.firstOrNull { it.enabled }?.let { moveTo(it, keyboard = true) }
    }

    private fun moveToLast() {
        entries.lastOrNull { it.enabled }?.let { moveTo(it, keyboard = true) }
    }

    private fun moveBy(step: Int) {
        val rows = entries
        val from = rows.indexOf(position)
        when {
            from >= 0 -> {
                var index = from + step
                while (index in rows.indices && !rows[index].enabled) index += step
                rows.getOrNull(index)?.let { moveTo(it, keyboard = true) }
            }
            step > 0 -> moveToFirst()
            else -> moveToLast()
        }
    }

    /** Keys that work the same in every menu. Left and right are up to the menu. */
    fun onKey(event: KeyEvent): Boolean {
        val down = event.type == KeyEventType.KeyDown
        when (event.key) {
            Key.DirectionDown -> if (down) moveBy(1)
            Key.DirectionUp -> if (down) moveBy(-1)
            Key.MoveHome, Key.PageUp -> if (down) moveToFirst()
            Key.MoveEnd, Key.PageDown -> if (down) moveToLast()
            // Focus stays in the menu until it closes.
            Key.Tab -> Unit
            Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter -> when {
                // Part of what is being typed, as in "New York".
                down && event.key == Key.Spacebar && typing.isActive -> type(' ')
                // Chosen when the key comes up, like a button. If the key was still down when the menu
                // closed, its repeats would press the button that has the focus then.
                down -> pressedKey = event.key
                pressedKey == event.key -> {
                    pressedKey = null
                    current?.onSelect?.invoke()
                }
            }
            else -> {
                if (!down || event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return false
                val letter = event.letter ?: return false
                type(letter)
            }
        }
        return true
    }

    private fun type(letter: Char) {
        val search = typing.add(letter)
        val rows = entries.filter { it.enabled }
        findTyped(rows, rows.indexOf(position), search) { it.text }?.let { moveTo(it, keyboard = true) }
    }
}

/** Letters that were typed shortly after each other. */
internal class KuiTyping {
    private var typed = ""
    private var last: TimeMark? = null

    val isActive: Boolean get() = typed.isNotEmpty() && (last?.elapsedNow() ?: 2.seconds) < 1.seconds

    /** Returns all letters so far. */
    fun add(letter: Char): String {
        typed = if (isActive) typed + letter else letter.toString()
        last = TimeSource.Monotonic.markNow()
        return typed
    }
}

/** The letter or digit of a key that was pressed, or `null` for keys that do not type anything. */
internal val KeyEvent.letter: Char?
    get() = utf16CodePoint.takeIf { it in 0x21..0xFFFF }?.toChar()?.takeIf { it.isLetterOrDigit() }

/**
 * The next of [rows] that starts with [typed], after the one at [from] and around the end. While
 * more letters are typed, the row at [from] may stay. The same letter again and again goes through
 * all rows that start with it.
 */
internal fun <T> findTyped(rows: List<T>, from: Int, typed: String, text: (T) -> String): T? {
    val repeated = typed.length > 1 && typed.all { it.equals(typed[0], ignoreCase = true) }
    val search = if (repeated) typed.take(1) else typed
    val start = if (search.length == 1) from + 1 else from.coerceAtLeast(0)
    return rows.indices
        .map { rows[(start + it) % rows.size] }
        .firstOrNull { text(it).startsWith(search, ignoreCase = true) }
}

/** Text of the rows. Phones use the size of the text fields. */
@Composable
internal fun kuiMenuTextStyle(): TextStyle {
    val body = LocalKuiTypography.current.body
    val sizes = LocalKuiControlSizes.current
    return body.copy(
        fontSize = if (sizes.fieldFontSize.isSpecified) sizes.fieldFontSize else body.fontSize,
        lineHeight = if (sizes.fieldLineHeight.isSpecified) sizes.fieldLineHeight else body.lineHeight,
    )
}

/**
 * Looks and behavior of one row: icon, text, and something at the end.
 *
 * The mouse is not handled here but by the menu, because a press can start on the button that opens
 * the menu and end on a row.
 */
@Composable
internal fun KuiMenuRow(
    entry: KuiMenuEntry,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    semantics: SemanticsPropertyReceiver.() -> Unit,
) {
    val colors = LocalKuiColors.current
    val spacing = LocalKuiSpacing.current
    val paddings = LocalKuiMenuPaddings.current
    val shape = RoundedCornerShape(LocalKuiRadius.current.sm)
    val list = entry.list
    val isCurrent = list.current == entry
    val highlighted = isCurrent || list.opened == entry || (entry.pressed && enabled)
    val background = when {
        !highlighted -> Color.Transparent
        destructive -> colors.destructive.copy(alpha = if (colors.card.luminance() < 0.5f) 0.2f else 0.1f)
        else -> colors.accent
    }
    val color = when {
        destructive -> colors.destructive
        highlighted -> colors.accentForeground
        else -> colors.cardForeground
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .kuiAnchor(entry.anchor)
            .then(IntoViewByKeyboardElement(list, paddings.content))
            .then(if (list.rowsTakeFocus) Modifier.takesFocus(entry, enabled) else Modifier)
            .semantics(mergeDescendants = true) {
                semantics()
                if (enabled) onClick { entry.onSelect(); true } else disabled()
                val rows = list.entries
                collectionItemInfo = CollectionItemInfo(rows.indexOf(entry).coerceAtLeast(0), 1, 0, 1)
            }
            .pointerInput(entry, enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    if (awaitFirstDown().type == PointerType.Mouse) return@awaitEachGesture
                    entry.pressed = true
                    val up = try {
                        waitForUpOrCancellation()
                    } finally {
                        entry.pressed = false
                    }
                    if (up != null) {
                        up.consume()
                        entry.onSelect()
                    }
                }
            }
            .background(background, shape)
            .then(if (isCurrent && list.byKeyboard) Modifier.border(2.dp, colors.ring, shape) else Modifier)
            .heightIn(min = LocalKuiControlSizes.current.menuItem)
            .padding(paddings.item)
            .alpha(if (enabled) 1f else 0.5f),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(
                LocalKuiContentColor provides if (destructive) colors.destructive else colors.mutedForeground,
                content = leadingIcon,
            )
        }
        BasicText(text = text, modifier = Modifier.weight(1f), style = kuiMenuTextStyle().copy(color = color))
        if (trailing != null) trailing()
    }
}

private fun Modifier.takesFocus(entry: KuiMenuEntry, enabled: Boolean): Modifier = this
    .focusRequester(entry.focusRequester)
    .onFocusChanged {
        val list = entry.list
        if (it.isFocused) list.current = entry else if (list.current == entry) list.current = null
    }
    .focusable(enabled)

/**
 * Lets a row scroll into view only when the keyboard got there. The mouse is on a row that can be
 * seen, and scrolling would put another row under it, and then the next.
 */
private data class IntoViewByKeyboardElement(
    val list: KuiMenuList,
    val padding: PaddingValues,
) : ModifierNodeElement<IntoViewByKeyboardNode>() {
    override fun create() = IntoViewByKeyboardNode(list, padding)

    override fun update(node: IntoViewByKeyboardNode) {
        node.list = list
        node.padding = padding
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "kuiIntoViewByKeyboard"
    }
}

private class IntoViewByKeyboardNode(
    var list: KuiMenuList,
    var padding: PaddingValues,
) : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) {
        if (!list.byKeyboard) return
        // With the space around the rows, which otherwise stays out of sight at the first and the last one.
        val size = requireLayoutCoordinates().size
        val (above, below) = with(requireDensity()) {
            padding.calculateTopPadding().toPx() to padding.calculateBottomPadding().toPx()
        }
        bringIntoView { Rect(0f, -above, size.width.toFloat(), size.height + below) }
    }
}

/** Whether [point] is inside of the triangle of [a], [b], and [c]. */
internal fun isInTriangle(point: Offset, a: Offset, b: Offset, c: Offset): Boolean {
    fun side(p: Offset, q: Offset) = (point.x - q.x) * (p.y - q.y) - (p.x - q.x) * (point.y - q.y)
    val sides = listOf(side(a, b), side(b, c), side(c, a))
    return sides.all { it >= 0f } || sides.all { it <= 0f }
}
