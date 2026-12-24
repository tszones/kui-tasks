package dev.kui.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * What each color of the theme is for. The colors have the name of their use, so components work in
 * light and dark without asking which one it is.
 *
 * Text and what is behind it need a contrast of 4.5:1, or 7:1 in the high contrast colors. The names
 * say what belongs together: [primaryForeground] is on [primary].
 *
 * @property background the page, and the inside of text fields and outline buttons.
 * @property foreground text on [background].
 * @property card cards, menus, and dialogs.
 * @property primary filled buttons, and controls that are on. It is also the text of link buttons,
 *   so it needs 4.5:1 with [background], [card], and [muted].
 * @property secondary quieter buttons and badges.
 * @property muted surfaces that step back, such as the bar of tabs.
 * @property mutedForeground text that matters less, on [background], [card], and [muted].
 * @property accent the row or button under the pointer, and the selected one. It is not the color of
 *   your brand, which is [primary].
 * @property destructive what deletes something, and errors. It is a fill, a text, and a border.
 * @property border decorative lines, for example around cards and outline buttons and between rows.
 *   Nothing depends on seeing them, so they may be faint.
 * @property input outline of controls that are only recognizable by it, such as text fields. It
 *   needs a contrast of 3:1 with [background], [card], and [muted].
 * @property ring focus ring. It also needs 3:1; see [kuiFocusRing].
 */
@Immutable
data class KuiColors(
    val background: Color,
    val foreground: Color,
    val card: Color,
    val cardForeground: Color,
    val primary: Color,
    val primaryForeground: Color,
    val secondary: Color,
    val secondaryForeground: Color,
    val muted: Color,
    val mutedForeground: Color,
    val accent: Color,
    val accentForeground: Color,
    val destructive: Color,
    val destructiveForeground: Color,
    val border: Color,
    val input: Color,
    val ring: Color,
)

/**
 * Background for [KuiColors.destructiveForeground] on solid destructive controls.
 *
 * A red that is readable as text on a dark background is too light behind light text, so there
 * the fill is translucent and the background darkens it. Palettes that pair the red with a dark
 * [KuiColors.destructiveForeground] keep the solid color.
 */
internal val KuiColors.destructiveFill: Color
    get() = if (background.luminance() < 0.5f && destructiveForeground.luminance() > 0.5f) {
        destructive.copy(alpha = destructive.alpha * 0.6f)
    } else {
        destructive
    }

/**
 * [fill] behind [label] while the control is hovered or pressed.
 *
 * It fades by [fade], which moves it towards the page. A color with little contrast to spare would
 * lose its label that way, so it moves away from the label instead: darker behind a light one.
 */
internal fun KuiColors.stateFill(fill: Color, label: Color, fade: Float): Color {
    fun contrastWithLabel(color: Color): Float = listOf(background, card, muted).minOf { surface ->
        val behind = color.compositeOver(surface).luminance() + 0.05f
        val text = label.luminance() + 0.05f
        if (behind > text) behind / text else text / behind
    }
    val faded = fill.copy(alpha = fill.alpha * (1f - fade))
    val needed = if (contrastWithLabel(fill) >= 7f) 7f else 4.5f
    if (contrastWithLabel(faded) >= needed) return faded
    val away = if (label.luminance() > 0.5f) Color.Black else Color.White
    return lerp(fill, away.copy(alpha = fill.alpha), fade)
}
