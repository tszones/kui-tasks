package dev.kui.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Theme: neutral
// Others, and one with your own color: https://kui.tszones.com/themes

/**
 * How the app looks: what [KuiTheme] uses for everything that it is not given.
 *
 * This is the file to change for colors, corners, and sizes of your own. `kui update` keeps what
 * you change here. [KuiColors] says what each color is for and how much contrast it needs.
 */
object KuiThemeDefaults {
    val lightColors: KuiColors = KuiColors(
        background = Color(0xFFFFFFFF),
        foreground = Color(0xFF09090B),
        card = Color(0xFFFFFFFF),
        cardForeground = Color(0xFF09090B),
        primary = Color(0xFF18181B),
        primaryForeground = Color(0xFFFAFAFA),
        secondary = Color(0xFFF4F4F5),
        secondaryForeground = Color(0xFF18181B),
        muted = Color(0xFFF4F4F5),
        mutedForeground = Color(0xFF6B6B74),
        accent = Color(0xFFF4F4F5),
        accentForeground = Color(0xFF18181B),
        destructive = Color(0xFFB91C1C),
        destructiveForeground = Color(0xFFFAFAFA),
        border = Color(0xFFE4E4E7),
        input = Color(0xFF85858E),
        ring = Color(0xFF71717A),
    )

    val darkColors: KuiColors = KuiColors(
        background = Color(0xFF09090B),
        foreground = Color(0xFFFAFAFA),
        card = Color(0xFF18181B),
        cardForeground = Color(0xFFFAFAFA),
        primary = Color(0xFFFAFAFA),
        primaryForeground = Color(0xFF18181B),
        secondary = Color(0xFF27272A),
        secondaryForeground = Color(0xFFFAFAFA),
        muted = Color(0xFF27272A),
        mutedForeground = Color(0xFFA1A1AA),
        accent = Color(0xFF27272A),
        accentForeground = Color(0xFFFAFAFA),
        destructive = Color(0xFFFF6467),
        destructiveForeground = Color(0xFFFAFAFA),
        border = Color(0xFF27272A),
        input = Color(0xFF71717A),
        ring = Color(0xFF8B8B95),
    )

    /** For people who need more contrast: text has at least 7:1, and borders are visible lines instead of hints. */
    val highContrastLightColors: KuiColors = KuiColors(
        background = Color(0xFFFFFFFF),
        foreground = Color(0xFF000000),
        card = Color(0xFFFFFFFF),
        cardForeground = Color(0xFF000000),
        primary = Color(0xFF000000),
        primaryForeground = Color(0xFFFFFFFF),
        secondary = Color(0xFFE4E4E7),
        secondaryForeground = Color(0xFF000000),
        muted = Color(0xFFE4E4E7),
        mutedForeground = Color(0xFF3F3F46),
        accent = Color(0xFFE4E4E7),
        accentForeground = Color(0xFF000000),
        destructive = Color(0xFF991B1B),
        destructiveForeground = Color(0xFFFFFFFF),
        border = Color(0xFF71717A),
        input = Color(0xFF3F3F46),
        ring = Color(0xFF000000),
    )

    val highContrastDarkColors: KuiColors = KuiColors(
        background = Color(0xFF000000),
        foreground = Color(0xFFFFFFFF),
        card = Color(0xFF18181B),
        cardForeground = Color(0xFFFFFFFF),
        primary = Color(0xFFFFFFFF),
        primaryForeground = Color(0xFF000000),
        secondary = Color(0xFF3F3F46),
        secondaryForeground = Color(0xFFFFFFFF),
        muted = Color(0xFF27272A),
        mutedForeground = Color(0xFFD4D4D8),
        accent = Color(0xFF27272A),
        accentForeground = Color(0xFFFFFFFF),
        destructive = Color(0xFFFF9C9C),
        destructiveForeground = Color(0xFF000000),
        border = Color(0xFF8B8B95),
        input = Color(0xFFD4D4D8),
        ring = Color(0xFFFFFFFF),
    )

    val radius: KuiRadius = KuiRadius(
        sm = 6.dp,
        md = 8.dp,
        lg = 10.dp,
    )

    val spacing: KuiSpacing = KuiSpacing.Default

    val controlSizes: KuiControlSizes = KuiControlSizes.Default
}
