package dev.kui.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

enum class KuiAppearance {
    /** Follow the platform's dark-mode setting. */
    System,
    Light,
    Dark,
}

val LocalKuiColors = staticCompositionLocalOf { KuiThemeDefaults.lightColors }
val LocalKuiRadius = staticCompositionLocalOf { KuiThemeDefaults.radius }
val LocalKuiSpacing = staticCompositionLocalOf { KuiThemeDefaults.spacing }
val LocalKuiMotion = staticCompositionLocalOf { KuiMotion.Default }
val LocalKuiTypography = staticCompositionLocalOf { KuiTypography.Default }
val LocalKuiControlSizes = staticCompositionLocalOf { KuiThemeDefaults.controlSizes }

/**
 * Theme entry point for Kui.
 *
 * It supplies tokens and draws nothing. Paint the background once, at the root of the app:
 * `Box(Modifier.fillMaxSize().background(LocalKuiColors.current.background))`.
 *
 * What it is not given comes from [KuiThemeDefaults], which is the file to change for the look of
 * the whole app. The parameters are for the parts of it that differ.
 *
 * Color resolution:
 * - When [colors] is provided, it is used as-is regardless of [appearance].
 * - When [colors] is `null` (the default), [KuiAppearance.Light] uses
 *   [KuiThemeDefaults.lightColors], [KuiAppearance.Dark] uses [KuiThemeDefaults.darkColors], and
 *   [KuiAppearance.System] follows [isSystemInDarkTheme].
 * - With [highContrast], the same choice is made between [KuiThemeDefaults.highContrastLightColors]
 *   and [KuiThemeDefaults.highContrastDarkColors]. Android and iOS have a system setting for it
 *   that common code cannot read, so the app passes it in.
 *
 * Phone apps can pass [KuiControlSizes.Touch] as [controlSizes] for larger buttons and text fields.
 */
@Composable
fun KuiTheme(
    appearance: KuiAppearance = KuiAppearance.System,
    colors: KuiColors? = null,
    radius: KuiRadius = KuiThemeDefaults.radius,
    spacing: KuiSpacing = KuiThemeDefaults.spacing,
    motion: KuiMotion = KuiMotion.Default,
    typography: KuiTypography = KuiTypography.Default,
    controlSizes: KuiControlSizes = KuiThemeDefaults.controlSizes,
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (appearance) {
        KuiAppearance.Light -> false
        KuiAppearance.Dark -> true
        KuiAppearance.System -> isSystemInDarkTheme()
    }
    val resolvedColors = colors ?: when {
        highContrast -> if (dark) KuiThemeDefaults.highContrastDarkColors else KuiThemeDefaults.highContrastLightColors
        else -> if (dark) KuiThemeDefaults.darkColors else KuiThemeDefaults.lightColors
    }

    CompositionLocalProvider(
        LocalKuiColors provides resolvedColors,
        LocalKuiRadius provides radius,
        LocalKuiSpacing provides spacing,
        LocalKuiMotion provides motion,
        LocalKuiTypography provides typography,
        LocalKuiControlSizes provides controlSizes,
        LocalKuiContentColor provides resolvedColors.foreground,
        content = content,
    )
}
