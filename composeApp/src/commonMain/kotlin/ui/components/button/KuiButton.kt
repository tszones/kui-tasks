package dev.kui.ui.components.button

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kui.ui.components.spinner.KuiSpinner
import dev.kui.ui.theme.KuiControlSizes
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiControlSizes
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.LocalKuiTypography
import dev.kui.ui.theme.destructiveFill
import dev.kui.ui.theme.collectIsFocusVisibleAsState
import dev.kui.ui.theme.kuiFocusRing
import dev.kui.ui.theme.stateFill

/** Content color supplied to [content] inside [KuiButton]. */
val LocalKuiButtonContentColor = compositionLocalOf { Color.Unspecified }

/** Text style supplied to [KuiButtonText] inside [KuiButton]. */
val LocalKuiButtonTextStyle = compositionLocalOf { TextStyle.Default }

/**
 * Neutral action control.
 *
 * Draws its own background, border, radius, and content color from the active theme.
 * Supports [KuiButtonVariant] (Default, Secondary, Outline, Ghost, Destructive, Link),
 * [KuiButtonSize] (Small, Medium, Large, Icon), disabled, and loading states.
 *
 * When [loading] is true the button does not accept clicks and shows a spinner. It keeps
 * keyboard focus, and accessibility services announce it as disabled with [loadingDescription];
 * pass a localized text. [content] is laid out in a row, so an icon and a label stand next to
 * each other. Use [KuiButtonText] or read [LocalKuiButtonContentColor] / [LocalKuiButtonTextStyle]
 * so custom content follows the variant's foreground color.
 *
 * Heights come from [dev.kui.ui.theme.KuiControlSizes] and are minimums: a label that wraps, for example at a large
 * system font size, makes the button taller.
 *
 * Only Compose Runtime, Foundation, UI, and Animation are used. No Material dependency.
 */
@Composable
fun KuiButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: KuiButtonVariant = KuiButtonVariant.Default,
    size: KuiButtonSize = KuiButtonSize.Medium,
    enabled: Boolean = true,
    loading: Boolean = false,
    loadingDescription: String = "Loading",
    content: @Composable () -> Unit,
) {
    val colors = LocalKuiColors.current
    val radius = LocalKuiRadius.current
    val spacing = LocalKuiSpacing.current
    val motion = LocalKuiMotion.current

    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val focusVisible by interactionSource.collectIsFocusVisibleAsState()

    val interactive = enabled && !loading
    val shape = RoundedCornerShape(radius.md)

    val metrics = sizeMetrics(size, variant, LocalKuiControlSizes.current)
    val baseStyle = buttonStyle(
        variant = variant,
        colors = colors,
        hovered = hovered && interactive,
        pressed = pressed && interactive,
    )

    val animationDelay = if (interactive) motion.fastMillis else 0
    val backgroundColor by animateColorAsState(
        targetValue = baseStyle.background,
        animationSpec = tween(durationMillis = animationDelay),
        label = "kui-button-background",
    )
    val contentColor by animateColorAsState(
        targetValue = baseStyle.content,
        animationSpec = tween(durationMillis = animationDelay),
        label = "kui-button-content",
    )
    val borderColor by animateColorAsState(
        targetValue = baseStyle.border,
        animationSpec = tween(durationMillis = animationDelay),
        label = "kui-button-border",
    )
    val borderWidth = baseStyle.borderWidth

    // The button size sets the text size; the label token supplies the font and weight.
    val textStyle = LocalKuiTypography.current.label.copy(
        color = contentColor,
        fontSize = metrics.fontSize,
        lineHeight = TextUnit.Unspecified,
        textDecoration = if (variant == KuiButtonVariant.Link && hovered && interactive) {
            TextDecoration.Underline
        } else {
            TextDecoration.None
        },
    )

    val alpha = if (interactive) 1f else 0.5f

    Box(
        modifier = modifier
            // Outside the opacity, which would clip it.
            .kuiFocusRing(visible = focusVisible && enabled, color = colors.ring, cornerRadius = radius.md)
            .alpha(alpha)
            .then(metrics.sizeModifier)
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
                if (loading) {
                    disabled()
                    stateDescription = loadingDescription
                }
            }
            .padding(horizontal = metrics.horizontalPadding, vertical = metrics.verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalKuiButtonContentColor provides contentColor,
            LocalKuiContentColor provides contentColor,
            LocalKuiButtonTextStyle provides textStyle,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                val iconOnly = size == KuiButtonSize.Icon
                if (loading) KuiSpinner(size = if (iconOnly) 16.dp else 14.dp, color = contentColor, contentDescription = null)
                if (!loading || !iconOnly) content()
            }
        }
    }
}

/**
 * Minimal label for [KuiButton], aligned with the button's content color and typography.
 * A label that wraps is centered.
 */
@Composable
fun KuiButtonText(
    text: String,
    modifier: Modifier = Modifier,
) {
    val style = LocalKuiButtonTextStyle.current
    var wrapped by remember { mutableStateOf(false) }
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(
            color = LocalKuiButtonContentColor.current,
            // Centering one line would move it by a fraction of a pixel and change how it renders.
            textAlign = if (wrapped) TextAlign.Center else style.textAlign,
        ),
        onTextLayout = { wrapped = it.lineCount > 1 },
    )
}

private data class ButtonMetrics(
    val sizeModifier: Modifier,
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
    val fontSize: TextUnit,
)

private data class ButtonStyle(
    val background: Color,
    val content: Color,
    val border: Color,
    val borderWidth: Dp,
)

private fun sizeMetrics(
    size: KuiButtonSize,
    variant: KuiButtonVariant,
    controlSizes: KuiControlSizes,
): ButtonMetrics {
    val fontSize = if (size == KuiButtonSize.Small) 12.sp else 14.sp
    val metrics = when (size) {
        KuiButtonSize.Small -> ButtonMetrics(
            sizeModifier = Modifier.heightIn(min = controlSizes.small),
            horizontalPadding = 12.dp,
            verticalPadding = 4.dp,
            fontSize = fontSize,
        )
        KuiButtonSize.Medium -> ButtonMetrics(
            sizeModifier = Modifier.heightIn(min = controlSizes.medium),
            horizontalPadding = 16.dp,
            verticalPadding = 4.dp,
            fontSize = fontSize,
        )
        KuiButtonSize.Large -> ButtonMetrics(
            sizeModifier = Modifier.heightIn(min = controlSizes.large),
            horizontalPadding = 24.dp,
            verticalPadding = 4.dp,
            fontSize = fontSize,
        )
        KuiButtonSize.Icon -> ButtonMetrics(
            sizeModifier = Modifier.size(controlSizes.medium),
            horizontalPadding = 0.dp,
            verticalPadding = 0.dp,
            fontSize = fontSize,
        )
    }
    // A link has no fill, so its text lines up with what is above and below it.
    return if (variant == KuiButtonVariant.Link) metrics.copy(horizontalPadding = 0.dp) else metrics
}

private fun buttonStyle(
    variant: KuiButtonVariant,
    colors: dev.kui.ui.theme.KuiColors,
    hovered: Boolean,
    pressed: Boolean,
): ButtonStyle {
    val transparent = Color.Transparent
    val base = when (variant) {
        KuiButtonVariant.Default -> ButtonStyle(
            background = colors.primary,
            content = colors.primaryForeground,
            border = transparent,
            borderWidth = 0.dp,
        )
        KuiButtonVariant.Secondary -> ButtonStyle(
            background = colors.secondary,
            content = colors.secondaryForeground,
            border = transparent,
            borderWidth = 0.dp,
        )
        KuiButtonVariant.Outline -> ButtonStyle(
            background = colors.background,
            content = colors.foreground,
            border = colors.border,
            borderWidth = 1.dp,
        )
        KuiButtonVariant.Ghost -> ButtonStyle(
            // Not Color.Transparent, which is black: the button would darken on its way to the accent.
            background = colors.accent.copy(alpha = 0f),
            content = colors.foreground,
            border = transparent,
            borderWidth = 0.dp,
        )
        KuiButtonVariant.Destructive -> ButtonStyle(
            background = colors.destructiveFill,
            content = colors.destructiveForeground,
            border = transparent,
            borderWidth = 0.dp,
        )
        KuiButtonVariant.Link -> ButtonStyle(
            background = transparent,
            content = colors.primary,
            border = transparent,
            borderWidth = 0.dp,
        )
    }

    return when (variant) {
        KuiButtonVariant.Default -> when {
            pressed -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.2f))
            hovered -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.1f))
            else -> base
        }
        KuiButtonVariant.Destructive -> when {
            // At 80% the label falls just below 4.5:1 on a white background.
            pressed -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.18f))
            hovered -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.1f))
            else -> base
        }
        KuiButtonVariant.Secondary -> when {
            pressed -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.3f))
            hovered -> base.copy(background = colors.stateFill(base.background, base.content, fade = 0.2f))
            else -> base
        }
        KuiButtonVariant.Outline,
        KuiButtonVariant.Ghost,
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
        KuiButtonVariant.Link -> base
    }
}
