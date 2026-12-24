package dev.kui.ui.components.iconbutton

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.spinner.KuiSpinner
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiControlSizes
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.destructiveFill
import dev.kui.ui.theme.collectIsFocusVisibleAsState
import dev.kui.ui.theme.kuiFocusRing
import dev.kui.ui.theme.stateFill

/** Content color supplied to [content] inside [KuiIconButton]. */
val LocalKuiIconButtonContentColor = compositionLocalOf { Color.Unspecified }

/**
 * Square button for a single icon or compact glyph.
 *
 * [contentDescription] is required and exposed to accessibility services. Supports
 * [KuiIconButtonVariant] (Default, Secondary, Outline, Ghost, Destructive),
 * [KuiIconButtonSize] (Small, Medium, Large), disabled, and loading states. When
 * [loading] is true the button ignores clicks and draws a spinner. It keeps keyboard focus, and
 * accessibility services announce it as disabled with [loadingDescription]; pass a localized
 * text.
 *
 * The content slot is a plain composable; Kui does not bundle an icon library.
 * Read [LocalKuiIconButtonContentColor] inside the slot to follow the variant color.
 */
@Composable
fun KuiIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: KuiIconButtonVariant = KuiIconButtonVariant.Default,
    size: KuiIconButtonSize = KuiIconButtonSize.Medium,
    enabled: Boolean = true,
    loading: Boolean = false,
    loadingDescription: String = "Loading",
    content: @Composable () -> Unit,
) {
    val colors = LocalKuiColors.current
    val radius = LocalKuiRadius.current
    val motion = LocalKuiMotion.current
    val controlSizes = LocalKuiControlSizes.current

    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val focusVisible by interactionSource.collectIsFocusVisibleAsState()

    val interactive = enabled && !loading
    val shape = RoundedCornerShape(radius.md)
    val dimension = when (size) {
        KuiIconButtonSize.Small -> controlSizes.small
        KuiIconButtonSize.Medium -> controlSizes.medium
        KuiIconButtonSize.Large -> controlSizes.large
    }
    val spinnerSize = when (size) {
        KuiIconButtonSize.Small -> 14.dp
        KuiIconButtonSize.Medium -> 16.dp
        KuiIconButtonSize.Large -> 18.dp
    }

    val baseStyle = iconButtonStyle(
        variant = variant,
        colors = colors,
        hovered = hovered && interactive,
        pressed = pressed && interactive,
    )

    val animationDelay = if (interactive) motion.fastMillis else 0
    val backgroundColor by animateColorAsState(
        targetValue = baseStyle.background,
        animationSpec = tween(durationMillis = animationDelay),
        label = "kui-icon-button-background",
    )
    val contentColor by animateColorAsState(
        targetValue = baseStyle.content,
        animationSpec = tween(durationMillis = animationDelay),
        label = "kui-icon-button-content",
    )
    val borderColor by animateColorAsState(
        targetValue = baseStyle.border,
        animationSpec = tween(durationMillis = animationDelay),
        label = "kui-icon-button-border",
    )
    val borderWidth = baseStyle.borderWidth

    Box(
        modifier = modifier
            // Outside the opacity, which would clip it.
            .kuiFocusRing(visible = focusVisible && enabled, color = colors.ring, cornerRadius = radius.md)
            .alpha(if (interactive) 1f else 0.5f)
            .size(dimension)
            .clip(shape)
            .background(backgroundColor)
            .then(
                if (borderWidth > 0.dp) {
                    Modifier.border(borderWidth, borderColor, shape)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                // Turning the button off would drop keyboard focus while it loads.
                enabled = enabled,
                role = Role.Button,
                onClick = { if (!loading) onClick() },
            )
            .semantics {
                this.contentDescription = contentDescription
                if (loading) {
                    disabled()
                    stateDescription = loadingDescription
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalKuiIconButtonContentColor provides contentColor,
            LocalKuiContentColor provides contentColor,
        ) {
            if (loading) {
                KuiSpinner(size = spinnerSize, color = contentColor, contentDescription = null)
            } else {
                content()
            }
        }
    }
}

private data class IconButtonStyle(
    val background: Color,
    val content: Color,
    val border: Color,
    val borderWidth: Dp,
)

private fun iconButtonStyle(
    variant: KuiIconButtonVariant,
    colors: dev.kui.ui.theme.KuiColors,
    hovered: Boolean,
    pressed: Boolean,
): IconButtonStyle {
    val transparent = Color.Transparent
    val base = when (variant) {
        KuiIconButtonVariant.Default -> IconButtonStyle(
            background = colors.primary,
            content = colors.primaryForeground,
            border = transparent,
            borderWidth = 0.dp,
        )
        KuiIconButtonVariant.Secondary -> IconButtonStyle(
            background = colors.secondary,
            content = colors.secondaryForeground,
            border = transparent,
            borderWidth = 0.dp,
        )
        KuiIconButtonVariant.Outline -> IconButtonStyle(
            background = colors.background,
            content = colors.foreground,
            border = colors.border,
            borderWidth = 1.dp,
        )
        KuiIconButtonVariant.Ghost -> IconButtonStyle(
            // Not Color.Transparent, which is black: the button would darken on its way to the accent.
            background = colors.accent.copy(alpha = 0f),
            content = colors.foreground,
            border = transparent,
            borderWidth = 0.dp,
        )
        KuiIconButtonVariant.Destructive -> IconButtonStyle(
            background = colors.destructiveFill,
            content = colors.destructiveForeground,
            border = transparent,
            borderWidth = 0.dp,
        )
    }

    return when (variant) {
        KuiIconButtonVariant.Default -> when {
            pressed -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.2f))
            hovered -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.1f))
            else -> base
        }
        KuiIconButtonVariant.Destructive -> when {
            // At 80% the label falls just below 4.5:1 on a white background.
            pressed -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.18f))
            hovered -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.1f))
            else -> base
        }
        KuiIconButtonVariant.Secondary -> when {
            pressed -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.3f))
            hovered -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.2f))
            else -> base
        }
        KuiIconButtonVariant.Outline,
        KuiIconButtonVariant.Ghost,
        -> when {
            pressed -> base.copy(
                background = colors.accent,
                content = colors.accentForeground,
            )
            hovered -> base.copy(
                background = colors.accent,
                content = colors.accentForeground,
            )
            else -> base
        }
    }
}
