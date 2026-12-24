package dev.kui.ui.components.spinner

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiMotion

/**
 * Loading indicator for work of unknown length. When the progress is known, use a progress bar.
 *
 * Turns once every 800ms. With `KuiMotion(baseMillis = 0)` it is drawn standing still.
 *
 * @param modifier applied to the spinner.
 * @param size width and height. The stroke is always 2dp.
 * @param color arc color. The ring behind it is the same color at 35%.
 * @param contentDescription what accessibility services announce; pass a localized text. With
 *   null the spinner is decorative and has no semantics, for use next to a text that already
 *   says what is loading.
 */
@Composable
fun KuiSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    color: Color = LocalKuiColors.current.foreground,
    contentDescription: String? = "Loading",
) {
    val animated = LocalKuiMotion.current.baseMillis > 0
    val angle by if (animated) {
        rememberInfiniteTransition(label = "kui-spinner").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "kui-spinner-angle",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val semantics = if (contentDescription != null) {
        Modifier
            .semantics { this.contentDescription = contentDescription }
            .progressSemantics()
    } else {
        Modifier
    }
    Canvas(modifier = modifier.then(semantics).size(size)) {
        val strokeWidth = 2.dp.toPx()
        val radius = (this.size.minDimension - strokeWidth) / 2f
        val topLeft = Offset(
            (this.size.width - radius * 2f) / 2f,
            (this.size.height - radius * 2f) / 2f,
        )
        val arcSize = Size(radius * 2f, radius * 2f)
        drawArc(
            color = color.copy(alpha = color.alpha * 0.35f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth),
        )
        drawArc(
            color = color,
            startAngle = angle - 90f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
    }
}
