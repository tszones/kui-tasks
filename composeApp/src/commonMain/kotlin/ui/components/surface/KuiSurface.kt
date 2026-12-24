package dev.kui.ui.components.surface

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiRadius

/**
 * Basic themed container: background, optional border, corner shape, and a content slot.
 *
 * Defaults come from [LocalKuiColors] and [LocalKuiRadius] (card surface, 1dp border,
 * large radius). Pass explicit values to use it as the base for cards, panels, or callouts.
 * No Material dependency.
 */
@Composable
fun KuiSurface(
    modifier: Modifier = Modifier,
    color: Color = LocalKuiColors.current.card,
    border: BorderStroke? = BorderStroke(1.dp, LocalKuiColors.current.border),
    shape: Shape = RoundedCornerShape(LocalKuiRadius.current.lg),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(color)
            .then(
                if (border != null) Modifier.border(border, shape) else Modifier,
            ),
    ) {
        content()
    }
}
