package dev.kui.ui.components.sheet

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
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
import dev.kui.ui.components.modal.kuiModalResize
import dev.kui.ui.components.modal.rememberKuiModalTransition
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiMotion

/** From this window width on, [KuiSheetSide.Auto] is [KuiSheetSide.End]. */
private val WideWindow = 600.dp

private val MaxWidth = 384.dp

/** How much of the page stays visible beside a sheet, to click on and to see where one is. */
private val PageSpace = 56.dp

/** Starts fast and comes to rest slowly, so that a long way does not feel slow. */
private val SlideEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/**
 * Panel that slides in from an edge of the window, over a scrim.
 *
 * For something that belongs to the page but would not fit in a
 * [dev.kui.ui.components.dialog.KuiDialog], such as filters, details, or a longer form. To let people
 * pull it up and down on a phone, use a drawer instead.
 *
 * The caller owns [open]. Escape, the system back action, and a click on the scrim only call
 * [onDismissRequest]; set [open] to `false` there to close the sheet. Keep calling [KuiSheet] with
 * `open = false` instead of leaving it out, otherwise it disappears without its animation. The
 * content is still shown while the sheet slides out, so do not clear the data it reads in the same
 * step.
 *
 * ```
 * var open by remember { mutableStateOf(false) }
 * KuiSheet(open = open, onDismissRequest = { open = false }) {
 *     KuiSheetHeader {
 *         KuiSheetTitle("Filters")
 *         KuiSheetDescription("48 projects match.")
 *     }
 *     KuiSheetContent { ... }
 *     KuiSheetFooter { ... }
 * }
 * ```
 *
 * Focus works as in a dialog: it moves to the sheet itself, Tab stays inside, and closing returns
 * it to the control that had it.
 *
 * At the start or end the sheet is as high as the window, at most 384dp wide, and leaves at least
 * 56dp of the page visible; the footer is at the bottom. At the top or bottom it is as wide as the
 * window and as high as its content. It reaches under the system bars, and its content keeps clear
 * of them and of the software keyboard. When the content is too tall, [KuiSheetContent] scrolls
 * between the header and the footer.
 *
 * It counts as one empty child of the layout it is called in. In a `Row` or `Column` with spacing,
 * put it in a `Box` with its button.
 *
 * @param open whether the sheet is shown.
 * @param onDismissRequest called when the user asks to close the sheet.
 * @param modifier applied to the panel. `Modifier.width` replaces the default width at the start or
 *   end, `Modifier.height` the height at the top or bottom.
 * @param side the edge it comes from. By default the end, or the bottom in a narrow window.
 * @param dismissOnBackPress whether Escape and the system back action call [onDismissRequest].
 *   When `false` they do nothing.
 * @param dismissOnClickOutside whether a click on the scrim calls [onDismissRequest].
 * @param content header, content, and footer, stacked.
 */
@Composable
fun KuiSheet(
    open: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    side: KuiSheetSide = KuiSheetSide.Auto,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable () -> Unit,
) = KuiSheetFrame(
    open = open,
    onDismissRequest = onDismissRequest,
    modifier = modifier,
    side = side,
    dismissOnBackPress = dismissOnBackPress,
    dismissOnClickOutside = dismissOnClickOutside,
) {
    KuiModalStack(
        viewportHeight = constraints.maxHeight,
        fill = constraints.hasFixedHeight,
        content = content,
    )
}

/**
 * A [KuiSheet] whose [content] reaches to the edges of the panel, for components that bring their
 * own padding. The content gives the panel its name through [LocalKuiModalLabels].
 *
 * @param fill color of the panel, also behind the system bars.
 * @param fillWidth whether a panel at the start or end takes the width it can have. When `false` it
 *   is as wide as [content].
 */
@Composable
internal fun KuiSheetFrame(
    open: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    side: KuiSheetSide = KuiSheetSide.Auto,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    fill: Color = LocalKuiColors.current.card,
    fillWidth: Boolean = true,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val transition = rememberKuiModalTransition()
    KuiModalLayer(
        open = open,
        present = transition.present,
        scrim = { transition.progress },
        onBack = { if (dismissOnBackPress) onDismissRequest() },
        onClickOutside = if (dismissOnClickOutside) onDismissRequest else null,
        coversBottom = side != KuiSheetSide.Top,
    ) {
        val motion = LocalKuiMotion.current
        // It moves by its whole size, much further than anything the tokens are made for.
        transition.Run(
            open = open,
            openMillis = 2 * motion.baseMillis,
            closeMillis = 2 * motion.fastMillis,
            easing = SlideEasing,
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val edge = when {
                side != KuiSheetSide.Auto -> side
                maxWidth >= WideWindow -> KuiSheetSide.End
                else -> KuiSheetSide.Bottom
            }
            SheetPanel(
                side = edge,
                hidden = { 1f - transition.progress },
                modifier = if (edge == KuiSheetSide.Start || edge == KuiSheetSide.End) {
                    modifier
                        .widthIn(max = minOf(MaxWidth, maxWidth - PageSpace))
                        .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                        .fillMaxHeight()
                } else {
                    modifier.heightIn(max = maxHeight - PageSpace).fillMaxWidth()
                },
                align = when (edge) {
                    KuiSheetSide.Start -> Modifier.align(Alignment.CenterStart)
                    KuiSheetSide.End -> Modifier.align(Alignment.CenterEnd)
                    KuiSheetSide.Top -> Modifier.align(Alignment.TopCenter)
                    else -> Modifier.align(Alignment.BottomCenter)
                },
                fill = fill,
                content = content,
            )
        }
    }
}

/** @param hidden how much of the panel is still outside of the window, from 0 to 1. */
@Composable
private fun SheetPanel(
    side: KuiSheetSide,
    hidden: () -> Float,
    modifier: Modifier,
    align: Modifier,
    fill: Color,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val colors = LocalKuiColors.current
    val labels = remember { KuiModalLabels() }
    val vertical = side == KuiSheetSide.Start || side == KuiSheetSide.End
    val leftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    // The direction in which the panel leaves: -1 is left or up.
    val outward = when (side) {
        KuiSheetSide.Start -> if (leftToRight) -1 else 1
        KuiSheetSide.End -> if (leftToRight) 1 else -1
        KuiSheetSide.Top -> -1
        else -> 1
    }
    BoxWithConstraints(
        align
            .graphicsLayer {
                translationX = if (vertical) outward * hidden() * size.width else 0f
                translationY = if (vertical) 0f else outward * hidden() * size.height
            }
            .then(modifier)
            .kuiModalPane(labels)
            .drawBehind { drawPanel(vertical, outward, fill, colors.border) }
            .windowInsetsPadding(
                kuiModalInsets().only(
                    when (side) {
                        KuiSheetSide.Start -> WindowInsetsSides.Start + WindowInsetsSides.Vertical
                        KuiSheetSide.End -> WindowInsetsSides.End + WindowInsetsSides.Vertical
                        KuiSheetSide.Top -> WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        else -> WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                    },
                ),
            )
            .then(if (vertical) Modifier else Modifier.kuiModalResize()),
    ) {
        CompositionLocalProvider(LocalKuiModalLabels provides labels) { content() }
    }
}

/**
 * The panel is larger than what is seen of it: on iOS the popup ends at the safe area, and the
 * panel would otherwise end there too, above the bottom edge of the screen.
 */
private fun DrawScope.drawPanel(vertical: Boolean, outward: Int, fill: Color, border: Color) {
    val line = 1.dp.toPx()
    if (vertical) {
        drawRect(fill, Offset(if (outward < 0) -size.width else 0f, -size.height), Size(size.width * 2, size.height * 3))
        val x = if (outward < 0) size.width - line else 0f
        drawRect(border, Offset(x, -size.height), Size(line, size.height * 3))
    } else {
        drawRect(fill, Offset(-size.width, if (outward < 0) -size.height else 0f), Size(size.width * 3, size.height * 2))
        val y = if (outward < 0) size.height - line else 0f
        drawRect(border, Offset(-size.width, y), Size(size.width * 3, line))
    }
}

/** Groups the title and description at the top of a [KuiSheet]. */
@Composable
fun KuiSheetHeader(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = KuiModalHeader(modifier, content)

/** Sheet heading using the title typography token. Also the accessible name of the [KuiSheet]. */
@Composable
fun KuiSheetTitle(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalKuiColors.current.cardForeground,
) = KuiModalTitle(text, modifier, color)

/** Supporting text for a sheet heading, using muted foreground. Read together with the title. */
@Composable
fun KuiSheetDescription(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalKuiColors.current.mutedForeground,
) = KuiModalDescription(text, modifier, color)

/**
 * Main body of a [KuiSheet]. Scrolls when it is too tall; call it directly in the sheet, not inside
 * another layout, so that the header and footer stay in place.
 *
 * @param scrollable pass `false` when [content] scrolls by itself, such as a `LazyColumn`.
 */
@Composable
fun KuiSheetContent(
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    content: @Composable () -> Unit,
) = KuiModalContent(modifier, scrollable, content)

/**
 * Action row at the bottom of a [KuiSheet]. Actions that do not fit next to each other, for example
 * at a large system font size, continue on the next line.
 */
@Composable
fun KuiSheetFooter(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = KuiModalFooter(modifier, content)
