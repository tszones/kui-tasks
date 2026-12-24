package dev.kui.ui.theme

import androidx.compose.runtime.compositionLocalOf

/**
 * Color for icons and other content at this place in the tree.
 *
 * [KuiTheme] sets it to [KuiColors.foreground]. Components that draw on another color, or that
 * change color with their state, set it for the content you pass them. `KuiIcon` reads it.
 */
val LocalKuiContentColor = compositionLocalOf { KuiThemeDefaults.lightColors.foreground }
