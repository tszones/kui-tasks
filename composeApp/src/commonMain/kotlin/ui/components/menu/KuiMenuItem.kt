package dev.kui.ui.components.menu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.overlay.KuiAlign
import dev.kui.ui.components.overlay.KuiAnchorGap
import dev.kui.ui.components.overlay.KuiSide
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.LocalKuiTypography

/**
 * An action in a menu. Choosing it closes the menu.
 *
 * @param text what the item says. Typing its first letters moves to it.
 * @param onClick called after the menu was asked to close.
 * @param modifier applied to the row.
 * @param enabled when false, the item is dimmed and the arrow keys skip it.
 * @param destructive draws the item in [dev.kui.ui.theme.KuiColors.destructive].
 * @param leadingIcon content before the text, usually a [KuiIcon][dev.kui.ui.components.icon.KuiIcon].
 * @param shortcut keys that do the same, shown at the end. The app has to handle them.
 * @param closeOnClick when false, the menu stays open.
 */
@Composable
fun KuiMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    shortcut: String? = null,
    closeOnClick: Boolean = true,
) {
    val entry = rememberEntry(text, enabled, closeOnClick, onClick)
    KuiMenuRow(
        entry = entry,
        text = text,
        modifier = modifier,
        enabled = enabled,
        destructive = destructive,
        leadingIcon = leadingIcon,
        trailing = shortcut?.let { { KuiMenuShortcut(it) } },
        semantics = { role = Role.Button },
    )
}

/**
 * An option in a menu that can be on or off. It has a check mark while [checked].
 *
 * @param text what the item says. Typing its first letters moves to it.
 * @param checked whether the option is on.
 * @param onCheckedChange called with the opposite of [checked].
 * @param modifier applied to the row.
 * @param enabled when false, the item is dimmed and the arrow keys skip it.
 * @param leadingIcon content before the text, usually a [KuiIcon][dev.kui.ui.components.icon.KuiIcon].
 * @param closeOnClick when false, the menu stays open, for changing several options in a row.
 */
@Composable
fun KuiMenuCheckboxItem(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    closeOnClick: Boolean = true,
) {
    val entry = rememberEntry(text, enabled, closeOnClick) { onCheckedChange(!checked) }
    KuiMenuRow(
        entry = entry,
        text = text,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailing = { Box(Modifier.size(16.dp)) { if (checked) KuiMenuCheck() } },
        semantics = {
            role = Role.Checkbox
            toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
        },
    )
}

/**
 * One of several options in a menu, of which one is [selected]. That one has a dot.
 *
 * @param text what the item says. Typing its first letters moves to it.
 * @param selected whether this is the current option.
 * @param onClick called when the option is chosen.
 * @param modifier applied to the row.
 * @param enabled when false, the item is dimmed and the arrow keys skip it.
 * @param leadingIcon content before the text, usually a [KuiIcon][dev.kui.ui.components.icon.KuiIcon].
 * @param closeOnClick when false, the menu stays open.
 */
@Composable
fun KuiMenuRadioItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    closeOnClick: Boolean = true,
) {
    val entry = rememberEntry(text, enabled, closeOnClick, onClick)
    val isSelected = selected
    KuiMenuRow(
        entry = entry,
        text = text,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailing = {
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                if (isSelected) {
                    Box(Modifier.size(8.dp).background(LocalKuiColors.current.cardForeground, CircleShape))
                }
            }
        },
        semantics = {
            role = Role.RadioButton
            this.selected = isSelected
        },
    )
}

/**
 * An item that opens a submenu next to it: when the mouse rests on it, with the arrow key that
 * points to the submenu, with Enter, and with a tap. A narrow window has no room next to the menu,
 * so the submenu opens below the item and covers the ones after it.
 *
 * @param text what the item says. Typing its first letters moves to it.
 * @param modifier applied to the row.
 * @param enabled when false, the item is dimmed and the arrow keys skip it.
 * @param leadingIcon content before the text, usually a [KuiIcon][dev.kui.ui.components.icon.KuiIcon].
 * @param content the items of the submenu.
 */
@Composable
fun KuiMenuSub(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val menu = currentMenu().menu
    val entry = rememberEntry(text, enabled, closeOnClick = false, onClick = {})
    val submenu = remember(entry) { MenuItems() }
    val locals = currentCompositionLocalContext
    SideEffect {
        entry.onSelect = { menu.openSubmenu(entry, keyboard = entry.list.current == entry && entry.list.byKeyboard) }
        submenu.locals = locals
        submenu.content = content
        entry.submenu = submenu
    }
    KuiMenuRow(
        entry = entry,
        text = text,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailing = { Chevron() },
        semantics = {
            role = Role.Button
            if (entry.list.opened == entry) {
                collapse { entry.list.opened = null; true }
            } else {
                expand { menu.openSubmenu(entry, keyboard = false); true }
            }
        },
    )
}

/** Heading above a group of items in a menu. */
@Composable
fun KuiMenuLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        modifier = modifier.semantics { heading() }.padding(LocalKuiMenuPaddings.current.item),
        style = LocalKuiTypography.current.caption.copy(color = LocalKuiColors.current.mutedForeground),
    )
}

/** Line between groups of items in a menu, from edge to edge. */
@Composable
fun KuiMenuSeparator(modifier: Modifier = Modifier) {
    val padding = LocalKuiMenuPaddings.current.content
    Box(
        modifier
            .padding(vertical = 4.dp)
            .layout { measurable, constraints ->
                // Out to the border of the menu, across the space around the items.
                val left = padding.calculateLeftPadding(layoutDirection).roundToPx()
                val right = padding.calculateRightPadding(layoutDirection).roundToPx()
                val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
                val wide = left + width + right
                val line = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
                layout(width, line.height) { line.place(-left, 0) }
            }
            .fillMaxWidth()
            .height(1.dp)
            .background(LocalKuiColors.current.border),
    )
}

/** The menu that items belong to, and the submenu if they are in one. */
private data class MenuScope(val menu: KuiMenu, val list: KuiMenuList)

private val LocalMenu = staticCompositionLocalOf<MenuScope?> { null }

/** A submenu is drawn next to its menu and not in it, so its items are handed up. */
private class MenuItems : KuiMenuList() {
    var content: @Composable ColumnScope.() -> Unit by mutableStateOf({})
}

/** Draws [menu] with the items in [content]. Shared by the dropdown menu and the context menu. */
@Composable
internal fun KuiMenuRows(
    menu: KuiMenu,
    open: Boolean,
    modifier: Modifier,
    side: KuiSide,
    align: KuiAlign,
    gap: Dp = KuiAnchorGap,
    movesTo: ((Offset) -> Unit)? = null,
    contentPadding: PaddingValues,
    itemPadding: PaddingValues,
    scrollState: ScrollState,
    content: @Composable ColumnScope.() -> Unit,
) {
    KuiMenuLayer(
        menu = menu,
        open = open,
        modifier = modifier.kuiMenuWidth(),
        side = side,
        align = align,
        gap = gap,
        movesTo = movesTo,
        paddings = KuiMenuPaddings(contentPadding, itemPadding),
    ) { list ->
        val scroll = if (list is MenuItems) rememberScrollState() else scrollState
        DisposableEffect(scroll) {
            // The next time, the menu starts at the top again.
            onDispose { scroll.dispatchRawDelta(-scroll.value.toFloat()) }
        }
        CompositionLocalProvider(LocalMenu provides MenuScope(menu, list)) {
            Column(
                modifier = Modifier.verticalScroll(scroll).padding(contentPadding),
                content = if (list is MenuItems) list.content else content,
            )
        }
    }
}

@Composable
private fun currentMenu(): MenuScope =
    checkNotNull(LocalMenu.current) { "Menu items have to be inside the content of a menu" }

/** Adds a row to the menu for as long as it is shown. */
@Composable
private fun rememberEntry(
    text: String,
    enabled: Boolean,
    closeOnClick: Boolean,
    onClick: () -> Unit,
): KuiMenuEntry {
    val scope = currentMenu()
    val entry = remember(scope.list) { KuiMenuEntry(scope.list) }
    SideEffect {
        entry.text = text
        entry.enabled = enabled
        entry.onSelect = {
            if (closeOnClick) scope.menu.close()
            onClick()
        }
    }
    DisposableEffect(entry) {
        entry.list.add(entry)
        onDispose { entry.list.remove(entry) }
    }
    return entry
}

/** Keys at the end of a row that do the same. */
@Composable
internal fun KuiMenuShortcut(text: String) {
    BasicText(
        text = text,
        // Apart from the text of the item, also in the row that sets the width of the menu.
        modifier = Modifier.padding(start = LocalKuiSpacing.current.sm),
        style = LocalKuiTypography.current.caption.copy(color = LocalKuiColors.current.mutedForeground),
        softWrap = false,
    )
}

/** Marks what is chosen in a menu or a list of options. */
@Composable
internal fun KuiMenuCheck(color: Color = LocalKuiColors.current.cardForeground) {
    Canvas(Modifier.size(16.dp)) {
        val path = Path().apply {
            moveTo(3.5.dp.toPx(), 8.5.dp.toPx())
            lineTo(6.5.dp.toPx(), 11.5.dp.toPx())
            lineTo(12.5.dp.toPx(), 5.dp.toPx())
        }
        drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Points to the side where the submenu opens. */
@Composable
private fun Chevron() {
    val color = LocalKuiColors.current.mutedForeground
    val towardsEnd = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    Canvas(Modifier.size(16.dp)) {
        val tip = Offset(center.x + towardsEnd * 2.dp.toPx(), center.y)
        val back = tip.x - towardsEnd * 4.dp.toPx()
        val path = Path().apply {
            moveTo(back, center.y - 4.dp.toPx())
            lineTo(tip.x, tip.y)
            lineTo(back, center.y + 4.dp.toPx())
        }
        drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
