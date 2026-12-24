package dev.kui.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Sizes of buttons, icon buttons, text fields, icons, and menus.
 *
 * [Default] suits a mouse or trackpad. [Compact] is smaller, for apps that show a lot at once, and
 * too small for fingers. [Touch] is larger, for apps used mainly on phones:
 *
 * ```
 * KuiTheme(controlSizes = KuiControlSizes.Touch) { ... }
 * ```
 *
 * Provided through [LocalKuiControlSizes].
 *
 * @property small height of a Small button and icon button.
 * @property medium height of a Medium button and icon button, and the minimum height of a
 *   text field.
 * @property large height of a Large button and icon button.
 * @property fieldFontSize size of the text in a text field. When unspecified, it comes from
 *   [KuiTypography.body].
 * @property fieldLineHeight line height of the text in a text field. When unspecified, it
 *   comes from [KuiTypography.body].
 * @property icon width and height of an icon.
 * @property menuItem minimum height of a row in a menu or a list of options.
 */
@Immutable
data class KuiControlSizes(
    val small: Dp = 32.dp,
    val medium: Dp = 36.dp,
    val large: Dp = 40.dp,
    val fieldFontSize: TextUnit = TextUnit.Unspecified,
    val fieldLineHeight: TextUnit = TextUnit.Unspecified,
    val icon: Dp = 16.dp,
    val menuItem: Dp = 32.dp,
) {
    companion object {
        val Default: KuiControlSizes = KuiControlSizes()

        val Compact: KuiControlSizes = KuiControlSizes(small = 28.dp, medium = 32.dp, large = 36.dp, menuItem = 28.dp)

        val Touch: KuiControlSizes = KuiControlSizes(
            small = 36.dp,
            medium = 40.dp,
            large = 44.dp,
            fieldFontSize = 16.sp,
            fieldLineHeight = 24.sp,
            icon = 20.dp,
            menuItem = 44.dp,
        )
    }
}
