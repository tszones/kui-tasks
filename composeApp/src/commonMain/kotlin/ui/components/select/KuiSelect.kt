package dev.kui.ui.components.select

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.input.KuiTextFieldFrame
import dev.kui.ui.components.input.kuiTextFieldTextStyle
import dev.kui.ui.components.menu.KuiMenu
import dev.kui.ui.components.menu.KuiMenuCheck
import dev.kui.ui.components.menu.KuiMenuEntry
import dev.kui.ui.components.menu.KuiMenuLabel
import dev.kui.ui.components.menu.KuiMenuLayer
import dev.kui.ui.components.menu.KuiMenuList
import dev.kui.ui.components.menu.KuiMenuItemPadding
import dev.kui.ui.components.menu.KuiMenuPadding
import dev.kui.ui.components.menu.KuiMenuPaddings
import dev.kui.ui.components.menu.KuiMenuRow
import dev.kui.ui.components.menu.KuiMenuSeparator
import dev.kui.ui.components.menu.KuiTyping
import dev.kui.ui.components.menu.findTyped
import dev.kui.ui.components.menu.kuiMenuTextStyle
import dev.kui.ui.components.menu.kuiMenuTrigger
import dev.kui.ui.components.menu.letter
import dev.kui.ui.components.overlay.KuiAlign
import dev.kui.ui.components.overlay.KuiSide
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiControlSizes
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.collectIsFocusVisibleAsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Rows shown above the selected one when the list opens, so that one sees that it goes on. */
private const val RowsAbove = 2

/** Only this many of the longest options are measured for the width of the list. */
private const val MeasuredOptions = 8

private val MinWidth = 128.dp

/** Declares the options of a [KuiSelect], from top to bottom. */
class KuiSelectScope<T> internal constructor() {
    internal val rows = mutableListOf<SelectRow<T>>()

    /**
     * An option.
     *
     * @param value passed to `onValueChange` when the option is chosen. Each option needs a different one.
     * @param text what the option says, and what the select shows when it is chosen. Typing its
     *   first letters finds it.
     * @param enabled when false, the option is dimmed and cannot be chosen.
     * @param leadingIcon content before the text, usually a [KuiIcon][dev.kui.ui.components.icon.KuiIcon].
     */
    fun item(
        value: T,
        text: String,
        enabled: Boolean = true,
        leadingIcon: (@Composable () -> Unit)? = null,
    ) {
        rows += SelectRow.Option(value, text, enabled, leadingIcon)
    }

    /** Heading above a group of options. */
    fun label(text: String) {
        rows += SelectRow.Label(text)
    }

    /** Line between groups of options. */
    fun separator() {
        rows += SelectRow.Separator
    }
}

internal sealed interface SelectRow<out T> {
    class Option<T>(
        val value: T,
        val text: String,
        val enabled: Boolean,
        val leadingIcon: (@Composable () -> Unit)?,
    ) : SelectRow<T>

    class Label(val text: String) : SelectRow<Nothing>

    data object Separator : SelectRow<Nothing>
}

/** Whether the list of a [KuiSelect] is open, and how far it is scrolled. */
@Stable
class KuiSelectState(open: Boolean = false) {
    /** Set it to open or close the list from code. A disabled select stays closed. */
    var open: Boolean by mutableStateOf(open)

    /** Where the list is scrolled to, for a scroll bar. `null` while the list is not shown. */
    var listState: LazyListState? by mutableStateOf(null)
        internal set
}

/**
 * Picks one of several options from a list that opens next to it. Looks like a
 * [dev.kui.ui.components.input.KuiInput], and like that it fills the available width.
 *
 * ```
 * var country by remember { mutableStateOf<String?>(null) }
 * KuiSelect(
 *     value = country,
 *     onValueChange = { country = it },
 *     modifier = Modifier.semantics { contentDescription = "Country" },
 *     placeholder = "Choose a country",
 * ) {
 *     countries.forEach { item(it.code, it.name) }
 * }
 * ```
 *
 * With the focus on it, the up and down arrows and typing change the value without opening the list.
 * Enter, Space, and Alt with the down arrow open it. A mouse can also be held, dragged to an option,
 * and let go.
 *
 * A separate label is not linked to the select for accessibility services, so name it:
 * `Modifier.semantics { contentDescription = "Country" }`.
 *
 * @param value the chosen option, or `null` for none. Compared with `==`.
 * @param onValueChange called with another option when the user chooses one.
 * @param modifier applied to the control.
 * @param enabled when false, the select is dimmed and cannot be focused or opened.
 * @param isError draws the border in [dev.kui.ui.theme.KuiColors.destructive] and marks the select as
 *   invalid for accessibility services.
 * @param errorDescription what accessibility services announce while [isError] is true. It is not
 *   drawn; pass the same localized message you show below the select.
 * @param placeholder shown while no option is chosen.
 * @param interactionSource pass your own to observe focus and hover.
 * @param state pass your own to open and close the list from code, or to see how far it is scrolled.
 * @param listModifier applied to the card with the options. `Modifier.width` sets a fixed width, and
 *   a scroll bar can be drawn over it. Without a width, the list is as wide as the select, or as its
 *   longest option.
 * @param listPadding space between the border of the list and the options.
 * @param optionPadding space in each option around its icon and text.
 * @param content the options. Runs again whenever something it reads changes. Only the options that
 *   can be seen are composed, so there can be thousands.
 */
@Composable
fun <T : Any> KuiSelect(
    value: T?,
    onValueChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    errorDescription: String = "Invalid selection",
    placeholder: String? = null,
    interactionSource: MutableInteractionSource? = null,
    state: KuiSelectState = remember { KuiSelectState() },
    listModifier: Modifier = Modifier,
    listPadding: PaddingValues = KuiMenuPadding,
    optionPadding: PaddingValues = KuiMenuItemPadding,
    content: KuiSelectScope<T>.() -> Unit,
) {
    val rows = KuiSelectScope<T>().apply(content).rows
    val options = rows.filterIsInstance<SelectRow.Option<T>>()
    val chosen = options.firstOrNull { it.value == value }
    val resolvedSource = interactionSource ?: remember { MutableInteractionSource() }
    val focusVisible by resolvedSource.collectIsFocusVisibleAsState()

    val open = state.open && enabled
    val currentEnabled by rememberUpdatedState(enabled)
    val list = remember { SelectList() }
    val menu = remember(state) { KuiMenu(list) { state.open = it && currentEnabled } }

    fun choose(option: SelectRow.Option<T>) {
        if (option.value != value) onValueChange(option.value)
    }
    SideEffect {
        if (!enabled) state.open = false
        list.update(rows) { option ->
            menu.close()
            @Suppress("UNCHECKED_CAST")
            choose(option as SelectRow.Option<T>)
        }
    }

    val typing = remember { KuiTyping() }
    // Keys of the closed select. Enter and Space without Alt are a click.
    fun onKey(event: KeyEvent): Boolean {
        val choices = options.filter { it.enabled }
        val at = choices.indexOf(chosen)
        val isArrow = event.key == Key.DirectionDown || event.key == Key.DirectionUp
        val target = when {
            isArrow && event.isAltPressed -> {
                if (event.type == KeyEventType.KeyDown) menu.open()
                return true
            }
            event.isCtrlPressed || event.isMetaPressed || event.isAltPressed -> return false
            event.key == Key.DirectionDown -> choices.getOrNull(at + 1)
            event.key == Key.DirectionUp -> if (at < 0) choices.lastOrNull() else choices.getOrNull(at - 1)
            event.key == Key.MoveHome -> choices.firstOrNull()
            event.key == Key.MoveEnd -> choices.lastOrNull()
            else -> {
                // Space is part of what is being typed, as in "New York", or a click.
                val letter = event.letter ?: ' '.takeIf { event.key == Key.Spacebar && typing.isActive }
                if (letter == null) return false
                if (event.type != KeyEventType.KeyDown) return true
                findTyped(choices, at, typing.add(letter)) { it.text }
            }
        }
        if (event.type == KeyEventType.KeyDown && target != null) choose(target)
        return true
    }

    Box(
        modifier = modifier
            .semantics {
                val shown = chosen?.text ?: placeholder.orEmpty()
                text = AnnotatedString(shown)
                stateDescription = shown
                if (isError) error(errorDescription)
                if (enabled) {
                    if (open) collapse { menu.close(); true } else expand { menu.open(); true }
                }
            }
            .kuiMenuTrigger(menu, enabled = { currentEnabled }, opensWithDown = false) { open }
            .onPreviewKeyEvent { enabled && !open && onKey(it) }
            .clickable(
                interactionSource = resolvedSource,
                indication = null,
                enabled = enabled,
                role = Role.DropdownList,
                onClick = menu::open,
            ),
    ) {
        KuiTextFieldFrame(
            isEmpty = chosen == null,
            singleLine = true,
            enabled = enabled,
            isError = isError,
            focused = focusVisible,
            placeholder = null,
            leadingIcon = chosen?.leadingIcon,
            trailingIcon = { ChevronDown() },
        ) {
            BasicText(
                text = chosen?.text ?: placeholder.orEmpty(),
                // The control itself says it.
                modifier = Modifier.clearAndSetSemantics {},
                style = kuiTextFieldTextStyle().let {
                    if (chosen == null) it.copy(color = LocalKuiColors.current.mutedForeground) else it
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // In here, because the layer is a child of the layout that it is in, and a row would leave space for it.
        val paddings = KuiMenuPaddings(listPadding, optionPadding)
        KuiMenuLayer(
            menu = menu,
            open = open,
            modifier = listModifier.width(listWidth(menu, options, paddings)),
            side = KuiSide.Bottom,
            align = KuiAlign.Start,
            paddings = paddings,
            start = { list.entries.getOrNull(options.indexOf(chosen))?.takeIf { it.enabled } },
        ) {
            SelectRows(state, list, rows, chosen, listPadding)
        }
    }
}

/**
 * As wide as the control, or as the longest option. The rows are not all composed, so they cannot
 * be asked.
 */
@Composable
private fun listWidth(menu: KuiMenu, options: List<SelectRow.Option<*>>, paddings: KuiMenuPaddings): Dp {
    val density = LocalDensity.current
    val control = with(density) { (menu.anchor.coordinates?.size?.width ?: 0).toDp() }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val style = kuiMenuTextStyle()
    val spacing = LocalKuiSpacing.current.sm
    val texts = options.map { it.text }
    val longest = remember(texts, style, density) {
        val width = texts.sortedByDescending { it.length }.take(MeasuredOptions)
            .maxOfOrNull { measurer.measure(it, style, maxLines = 1, density = density).size.width } ?: 0
        with(density) { width.toDp() }
    }
    val icon = if (options.any { it.leadingIcon != null }) LocalKuiControlSizes.current.icon + spacing else 0.dp
    // Padding on both sides, the check mark, the icon, and a pixel for rounding.
    val around = paddings.content.width() + paddings.item.width() + (16.dp + spacing) + icon + 3.dp
    return maxOf(control, longest + around, MinWidth)
}

private fun PaddingValues.width(): Dp =
    calculateLeftPadding(LayoutDirection.Ltr) + calculateRightPadding(LayoutDirection.Ltr)

@Composable
private fun <T> SelectRows(
    state: KuiSelectState,
    list: SelectList,
    rows: List<SelectRow<T>>,
    chosen: SelectRow.Option<T>?,
    padding: PaddingValues,
) {
    val chosenRow = rows.indexOfFirst { it === chosen }
    val listState = rememberLazyListState((chosenRow - RowsAbove).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    DisposableEffect(state, list, listState) {
        state.listState = listState
        list.attach(listState, scope)
        onDispose {
            state.listState = null
            list.detach()
        }
    }
    LazyColumn(state = listState, contentPadding = padding) {
        items(
            count = rows.size,
            contentType = { rows[it]::class },
        ) { index ->
            when (val row = rows[index]) {
                is SelectRow.Label -> KuiMenuLabel(row.text)
                SelectRow.Separator -> KuiMenuSeparator()
                is SelectRow.Option -> {
                    val entry = list.entryAt(index) ?: return@items
                    KuiMenuRow(
                        entry = entry,
                        text = row.text,
                        enabled = row.enabled,
                        leadingIcon = row.leadingIcon,
                        trailing = { Box(Modifier.size(16.dp)) { if (row === chosen) KuiMenuCheck() } },
                        semantics = { selected = row === chosen },
                    )
                }
            }
        }
    }
}

/** The options as rows of a menu. All of them are known, also those that are not composed. */
private class SelectList : KuiMenuList() {
    override var entries: List<KuiMenuEntry> by mutableStateOf(emptyList())
        private set

    /** For each row of the select its entry, or `null` for labels and separators. */
    private var byRow: List<KuiMenuEntry?> by mutableStateOf(emptyList())
    private var state: LazyListState? = null
    private var scope: CoroutineScope? = null
    private var move: Job? = null

    /** The option that the keyboard is on its way to, while the list scrolls there. */
    private var target: KuiMenuEntry? = null

    fun entryAt(row: Int): KuiMenuEntry? = byRow.getOrNull(row)

    fun update(rows: List<SelectRow<*>>, onSelect: (SelectRow.Option<*>) -> Unit) {
        val old = entries
        var count = 0
        val next = rows.map { row ->
            if (row !is SelectRow.Option) return@map null
            val entry = old.getOrNull(count) ?: KuiMenuEntry(this)
            count++
            entry.text = row.text
            entry.enabled = row.enabled
            entry.onSelect = { if (row.enabled) onSelect(row) }
            entry
        }
        if (next != byRow) {
            byRow = next
            entries = next.filterNotNull()
        }
    }

    fun attach(state: LazyListState, scope: CoroutineScope) {
        this.state = state
        this.scope = scope
    }

    fun detach() {
        state = null
        scope = null
        target = null
    }

    override fun moveTo(entry: KuiMenuEntry, keyboard: Boolean) {
        move?.cancel()
        target = null
        val state = state ?: return
        val row = byRow.indexOf(entry)
        if (state.layoutInfo.visibleItemsInfo.any { it.index == row }) return super.moveTo(entry, keyboard)
        byKeyboard = keyboard
        target = entry
        move = scope?.launch {
            // Empty when the list has just opened.
            val visible = snapshotFlow { state.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
            if (visible.none { it.index == row }) {
                // To the edge that it comes from. The focus then brings all of it into view.
                val height = visible.maxOf { it.size }
                val below = row > visible.last().index
                val room = state.layoutInfo.viewportSize.height - height
                state.scrollToItem(row, if (below) -room else 0)
                withFrameNanos {}
            }
            target = null
            super.moveTo(entry, keyboard)
        }
    }

    override val position: KuiMenuEntry? get() = target ?: current
}

@Composable
private fun ChevronDown() {
    val color = LocalKuiColors.current.mutedForeground
    Canvas(Modifier.size(16.dp)) {
        val path = Path().apply {
            moveTo(4.dp.toPx(), 6.dp.toPx())
            lineTo(8.dp.toPx(), 10.dp.toPx())
            lineTo(12.dp.toPx(), 6.dp.toPx())
        }
        drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
