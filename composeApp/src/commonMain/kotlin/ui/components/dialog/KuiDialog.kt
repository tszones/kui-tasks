package dev.kui.ui.components.dialog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.modal.KuiModalContent
import dev.kui.ui.components.modal.KuiModalDescription
import dev.kui.ui.components.modal.KuiModalFooter
import dev.kui.ui.components.modal.KuiModalHeader
import dev.kui.ui.components.modal.KuiModalLabels
import dev.kui.ui.components.modal.KuiModalLayer
import dev.kui.ui.components.modal.KuiModalStack
import dev.kui.ui.components.modal.KuiModalTitle
import dev.kui.ui.components.modal.LocalKuiModalLabels
import dev.kui.ui.components.modal.kuiModalInsets
import dev.kui.ui.components.modal.kuiModalPane
import dev.kui.ui.components.modal.rememberKuiModalTransition
import dev.kui.ui.components.surface.KuiSurface
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing

private val MaxWidth = 512.dp

/**
 * Modal dialog in the middle of the window, over a scrim.
 *
 * The caller owns [open]. Escape, the system back action, and a click on the scrim only call
 * [onDismissRequest]; set [open] to `false` there to close the dialog. Keep calling [KuiDialog]
 * with `open = false` instead of leaving it out, otherwise it disappears without its animation.
 * The content is still shown while the dialog fades out, so do not clear the data it reads in the
 * same step.
 *
 * ```
 * var open by remember { mutableStateOf(false) }
 * KuiDialog(open = open, onDismissRequest = { open = false }) {
 *     KuiDialogHeader {
 *         KuiDialogTitle("Rename project")
 *         KuiDialogDescription("Links to the old name keep working.")
 *     }
 *     KuiDialogContent { ... }
 *     KuiDialogFooter { ... }
 * }
 * ```
 *
 * Focus moves to the dialog itself, so the keyboard of a phone stays closed and the first Tab goes
 * to the first control. To start in a field, request focus for it in a `LaunchedEffect` inside
 * [content]. Tab stays inside, and closing returns focus to the control that had it.
 *
 * The dialog is at most 512dp wide and keeps a margin to the edges of the window, the system bars,
 * and the software keyboard. When it is too tall, [KuiDialogContent] scrolls between the header and
 * the footer.
 *
 * It counts as one empty child of the layout it is called in. In a `Row` or `Column` with spacing,
 * put it in a `Box` with its button.
 *
 * @param open whether the dialog is shown.
 * @param onDismissRequest called when the user asks to close the dialog.
 * @param modifier applied to the dialog box. `Modifier.width` replaces the default width.
 * @param dismissOnBackPress whether Escape and the system back action call [onDismissRequest].
 *   When `false` they do nothing.
 * @param dismissOnClickOutside whether a click on the scrim calls [onDismissRequest].
 * @param content header, content, and footer, stacked.
 */
@Composable
fun KuiDialog(
    open: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable () -> Unit,
) {
    KuiDialogFrame(
        open = open,
        onBack = { if (dismissOnBackPress) onDismissRequest() },
        onClickOutside = if (dismissOnClickOutside) onDismissRequest else null,
        modifier = modifier,
        content = content,
    )
}

/**
 * The layer, animation, and box of [KuiDialog], for components that look the same.
 *
 * @param prefix read before the title by accessibility services.
 */
@Composable
internal fun KuiDialogFrame(
    open: Boolean,
    onBack: () -> Unit,
    onClickOutside: (() -> Unit)?,
    modifier: Modifier = Modifier,
    prefix: String? = null,
    content: @Composable () -> Unit,
) {
    val transition = rememberKuiModalTransition()
    KuiModalLayer(
        open = open,
        present = transition.present,
        scrim = { transition.progress },
        onBack = onBack,
        onClickOutside = onClickOutside,
        coversBottom = true,
    ) {
        val motion = LocalKuiMotion.current
        transition.Run(open, openMillis = motion.baseMillis, closeMillis = motion.fastMillis)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = transition.progress
                    scaleX = 0.95f + 0.05f * transition.progress
                    scaleY = scaleX
                }
                .windowInsetsPadding(kuiModalInsets())
                .padding(LocalKuiSpacing.current.lg),
            contentAlignment = Alignment.Center,
        ) {
            DialogBox(modifier, prefix, content)
        }
    }
}

@Composable
private fun DialogBox(modifier: Modifier, prefix: String?, content: @Composable () -> Unit) {
    val colors = LocalKuiColors.current
    val shape = RoundedCornerShape(LocalKuiRadius.current.lg)
    val labels = remember { KuiModalLabels() }
    KuiSurface(
        modifier = modifier
            .widthIn(max = MaxWidth)
            .fillMaxWidth()
            .dropShadow(shape, Shadow(radius = 15.dp, spread = (-3).dp, offset = DpOffset(0.dp, 10.dp), alpha = 0.1f))
            .dropShadow(shape, Shadow(radius = 6.dp, spread = (-4).dp, offset = DpOffset(0.dp, 4.dp), alpha = 0.1f))
            .kuiModalPane(labels, prefix),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        shape = shape,
    ) {
        CompositionLocalProvider(
            LocalKuiModalLabels provides labels,
            LocalKuiContentColor provides colors.cardForeground,
        ) {
            BoxWithConstraints {
                KuiModalStack(viewportHeight = constraints.maxHeight, content = content)
            }
        }
    }
}

/** Groups the title and description at the top of a [KuiDialog]. */
@Composable
fun KuiDialogHeader(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = KuiModalHeader(modifier, content)

/** Dialog heading using the title typography token. Also the accessible name of the [KuiDialog]. */
@Composable
fun KuiDialogTitle(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalKuiColors.current.cardForeground,
) = KuiModalTitle(text, modifier, color)

/** Supporting text for a dialog heading, using muted foreground. Read together with the title. */
@Composable
fun KuiDialogDescription(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalKuiColors.current.mutedForeground,
) = KuiModalDescription(text, modifier, color)

/**
 * Main body of a [KuiDialog]. Scrolls when the dialog is taller than the window; call it directly
 * in the dialog, not inside another layout, so that the header and footer stay in place.
 */
@Composable
fun KuiDialogContent(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = KuiModalContent(modifier, content = content)

/**
 * Action row at the bottom of a [KuiDialog]. Actions that do not fit next to each other, for
 * example at a large system font size, continue on the next line.
 */
@Composable
fun KuiDialogFooter(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = KuiModalFooter(modifier, content)
