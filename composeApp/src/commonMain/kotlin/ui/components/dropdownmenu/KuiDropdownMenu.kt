package dev.kui.ui.components.dropdownmenu

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import dev.kui.ui.components.menu.KuiMenu
import dev.kui.ui.components.menu.KuiMenuItemPadding
import dev.kui.ui.components.menu.KuiMenuPadding
import dev.kui.ui.components.menu.KuiMenuRows
import dev.kui.ui.components.menu.kuiMenuTrigger
import dev.kui.ui.components.overlay.KuiAlign
import dev.kui.ui.components.overlay.KuiSide

/**
 * A menu of actions that opens next to a button.
 *
 * Put the button and a [KuiDropdownMenuContent] inside. The caller owns [open].
 *
 * ```
 * var open by remember { mutableStateOf(false) }
 * KuiDropdownMenu(open = open, onOpenChange = { open = it }) {
 *     KuiButton(onClick = { open = true }) { KuiButtonText("Actions") }
 *     KuiDropdownMenuContent {
 *         KuiMenuItem("Rename", onClick = ::rename, shortcut = "F2")
 *         KuiMenuSeparator()
 *         KuiMenuItem("Delete", onClick = ::delete, destructive = true)
 *     }
 * }
 * ```
 *
 * The mouse opens the menu when it is pressed, so one can hold it, drag to an item, and let go. The
 * button must still open the menu in `onClick`, for touch and the keyboard. The down arrow opens it
 * as well.
 *
 * @param open whether the menu is shown.
 * @param onOpenChange called with `true` when the mouse or the down arrow opens the menu, and with
 *   `false` when an item is chosen and for Escape, the system back action, or a click outside.
 * @param modifier applied to the box around the button. The menu lines up with this box.
 * @param enabled pass the same as to the button. When false, neither the mouse nor the down arrow
 *   opens the menu.
 * @param content the button and a [KuiDropdownMenuContent].
 */
@Composable
fun KuiDropdownMenu(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOpen by rememberUpdatedState(open)
    val currentOnOpenChange by rememberUpdatedState(onOpenChange)
    val menu = remember { KuiMenu(requestOpen = { currentOnOpenChange(it) }) }

    Box(
        modifier = modifier.kuiMenuTrigger(menu, enabled = { currentEnabled }, opensWithDown = true) { currentOpen },
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalDropdownMenu provides DropdownMenuState(open, menu), content = content)
    }
}

/**
 * The items of a [KuiDropdownMenu]: `KuiMenuItem`, `KuiMenuCheckboxItem`, `KuiMenuRadioItem`,
 * `KuiMenuSub`, `KuiMenuLabel`, and `KuiMenuSeparator`.
 *
 * The menu is as wide as its longest item, between 128dp and 320dp, and scrolls when it is taller
 * than the room next to the button. It moves to the opposite [side] when there is more room.
 *
 * @param modifier applied to the card, not to submenus. `Modifier.width` sets a fixed width.
 * @param side where the menu opens if there is room.
 * @param align how the menu lines up with the button.
 * @param contentPadding space between the border and the items, here and in submenus.
 * @param itemPadding space in each item around its icon and text, here and in submenus.
 * @param scrollState pass your own to draw a scroll bar with [modifier], or to scroll from code.
 * @param content the items.
 */
@Composable
fun KuiDropdownMenuContent(
    modifier: Modifier = Modifier,
    side: KuiSide = KuiSide.Bottom,
    align: KuiAlign = KuiAlign.Start,
    contentPadding: PaddingValues = KuiMenuPadding,
    itemPadding: PaddingValues = KuiMenuItemPadding,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = checkNotNull(LocalDropdownMenu.current) { "KuiDropdownMenuContent has to be inside KuiDropdownMenu" }
    KuiMenuRows(
        menu = state.menu,
        open = state.open,
        modifier = modifier,
        side = side,
        align = align,
        contentPadding = contentPadding,
        itemPadding = itemPadding,
        scrollState = scrollState,
        content = content,
    )
}

private data class DropdownMenuState(val open: Boolean, val menu: KuiMenu)

private val LocalDropdownMenu = staticCompositionLocalOf<DropdownMenuState?> { null }
