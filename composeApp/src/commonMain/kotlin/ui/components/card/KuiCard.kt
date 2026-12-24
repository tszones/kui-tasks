package dev.kui.ui.components.card

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.surface.KuiSurface
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing

/**
 * Card container built on [KuiSurface].
 *
 * Draws the card background, border, and large radius from the active theme, and applies
 * consistent inner padding and vertical spacing to its children. Compose it with
 * [KuiCardHeader], [KuiCardTitle], [KuiCardDescription], [KuiCardContent], and
 * [KuiCardFooter].
 */
@Composable
fun KuiCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalKuiColors.current
    val radius = LocalKuiRadius.current
    val spacing = LocalKuiSpacing.current

    KuiSurface(
        modifier = modifier,
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        shape = RoundedCornerShape(radius.lg),
    ) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            CompositionLocalProvider(LocalKuiContentColor provides colors.cardForeground, content = content)
        }
    }
}

/** Groups the title and description at the top of a [KuiCard]. */
@Composable
fun KuiCardHeader(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val spacing = LocalKuiSpacing.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        content()
    }
}

/** Card heading using the title typography token and card foreground color. */
@Composable
fun KuiCardTitle(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalKuiColors.current.cardForeground,
) {
    KuiText(
        text = text,
        modifier = modifier,
        variant = KuiTextVariant.Title,
        color = color,
    )
}

/** Supporting text for a card heading, using muted foreground. */
@Composable
fun KuiCardDescription(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalKuiColors.current.mutedForeground,
) {
    KuiText(
        text = text,
        modifier = modifier,
        variant = KuiTextVariant.Body,
        color = color,
    )
}

/** Main body slot of a [KuiCard]. */
@Composable
fun KuiCardContent(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val spacing = LocalKuiSpacing.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        content()
    }
}

/**
 * Actions at the bottom of a [KuiCard], at the end of the row. Actions that do not fit next to
 * each other, for example at a large system font size, continue on the next line.
 */
@Composable
fun KuiCardFooter(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val spacing = LocalKuiSpacing.current
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}
