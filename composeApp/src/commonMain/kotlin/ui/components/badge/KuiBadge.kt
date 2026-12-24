package dev.kui.ui.components.badge

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.destructiveFill

/** Content color supplied to [content] inside [KuiBadge]. */
val LocalKuiBadgeContentColor = compositionLocalOf { Color.Unspecified }

/**
 * Non-interactive status or label badge.
 *
 * Supports [KuiBadgeVariant] (Default, Secondary, Outline, Destructive). It draws its own
 * background, optional border, radius, and content color from the active theme; there is
 * no click handler. Read [LocalKuiBadgeContentColor] inside the content slot so text
 * follows the variant foreground. The content is laid out in a row.
 *
 * Only Compose Runtime, Foundation, and UI are used. No Material dependency.
 */
@Composable
fun KuiBadge(
    modifier: Modifier = Modifier,
    variant: KuiBadgeVariant = KuiBadgeVariant.Default,
    content: @Composable () -> Unit,
) {
    val colors = LocalKuiColors.current
    val radius = LocalKuiRadius.current
    val spacing = LocalKuiSpacing.current
    val shape = RoundedCornerShape(radius.sm)
    val transparent = Color.Transparent

    val background: Color
    val contentColor: Color
    val borderColor: Color
    when (variant) {
        KuiBadgeVariant.Default -> {
            background = colors.primary
            contentColor = colors.primaryForeground
            borderColor = transparent
        }
        KuiBadgeVariant.Secondary -> {
            background = colors.secondary
            contentColor = colors.secondaryForeground
            borderColor = transparent
        }
        KuiBadgeVariant.Outline -> {
            background = transparent
            contentColor = colors.foreground
            borderColor = colors.border
        }
        KuiBadgeVariant.Destructive -> {
            background = colors.destructiveFill
            contentColor = colors.destructiveForeground
            borderColor = transparent
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(background)
            .then(
                if (variant == KuiBadgeVariant.Outline) {
                    Modifier.border(1.dp, borderColor, shape)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = spacing.sm, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalKuiBadgeContentColor provides contentColor,
            LocalKuiContentColor provides contentColor,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                content()
            }
        }
    }
}
