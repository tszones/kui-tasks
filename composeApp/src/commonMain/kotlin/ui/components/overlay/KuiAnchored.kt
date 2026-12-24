package dev.kui.ui.components.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import dev.kui.ui.components.modal.KuiModalLayer
import dev.kui.ui.components.modal.kuiModalInsets
import dev.kui.ui.components.modal.rememberKuiModalTransition
import dev.kui.ui.components.surface.KuiSurface
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing

// Shared by Popover, the menus, Select, and Tooltip. Everything that is internal is not part of the public API.

/** Space between a control and what floats next to it. */
internal val KuiAnchorGap: Dp = 4.dp

/** With less room than this on both sides of the control, a card covers the control instead. */
private val MinHeight = 160.dp

/** How far a card travels while it opens. */
private val Travel = 8.dp

/**
 * Tells screen readers that a control opens something, and whether it is open. Put it on the button
 * in a popover or a menu; a click does the same as without it.
 *
 * ```
 * KuiButton(onClick = { open = true }, modifier = Modifier.kuiOpens(open) { open = it }) { ... }
 * ```
 */
fun Modifier.kuiOpens(open: Boolean, onOpenChange: (Boolean) -> Unit): Modifier = semantics {
    if (open) {
        collapse { onOpenChange(false); true }
    } else {
        expand { onOpenChange(true); true }
    }
}

/** Where something is in the window, kept up to date while it scrolls. */
internal class KuiAnchor {
    /**
     * Changes when the element moves or gets another size, and only then. Every layout reports the
     * coordinates again, and a card that is placed with them would never come to rest.
     */
    private var place: Pair<Offset, IntSize>? by mutableStateOf(null)

    /** Whoever reads this runs again when the element moves. */
    var coordinates: LayoutCoordinates? = null
        get() = field.takeIf { place != null }
        private set

    fun update(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        place = coordinates.positionOnScreen() to coordinates.size
    }

    /** Only this point of it, as for a menu that opens where the mouse is. */
    var point: Offset? by mutableStateOf(null)

    /**
     * The bounds relative to [layer]. They can be in two windows, as popups on Android are. Until
     * [layer] has its place, it is assumed to start in the corner of the window.
     */
    fun boundsIn(layer: KuiAnchor): IntRect? {
        val anchor = coordinates?.takeIf { it.isAttached } ?: return null
        val corner = cornerIn(layer) ?: return null
        val at = point ?: return IntRect(corner.round(), anchor.size)
        return IntRect((corner + at).round(), IntSize.Zero)
    }

    /** The top left corner relative to [layer], also when [point] is set. */
    fun cornerIn(layer: KuiAnchor): Offset? {
        val anchor = coordinates?.takeIf { it.isAttached } ?: return null
        val root = layer.coordinates?.takeIf { it.isAttached } ?: return anchor.positionInWindow()
        return anchor.positionOnScreen() - root.positionOnScreen()
    }
}

internal fun Modifier.kuiAnchor(anchor: KuiAnchor): Modifier =
    onGloballyPositioned(anchor::update)

/**
 * Fills the window and places [content] next to [anchor], where [KuiAnchoredPlacement] says. It
 * follows the anchor, and keeps away from the edges of the window, system bars, and the keyboard.
 *
 * The content must be one element. It is as large as it wants, up to the room there is.
 *
 * @param progress how far the opening is, from 0 to 1. Only read while drawing.
 * @param outset how far the edges of the anchor are moved out before anything is measured from them.
 */
@Composable
internal fun KuiAnchored(
    anchor: KuiAnchor,
    side: KuiSide,
    align: KuiAlign,
    progress: () -> Float,
    gap: Dp = KuiAnchorGap,
    outset: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val insets = kuiModalInsets()
    val margin = LocalKuiSpacing.current.sm
    val layer = remember { KuiAnchor() }
    val currentProgress by rememberUpdatedState(progress)
    val visible by remember { derivedStateOf { currentProgress() > 0f } }
    var position by remember(side, align) { mutableStateOf<KuiAnchoredPosition?>(null) }

    Layout(
        content = content,
        // The layer is as large as the window: one around the card would cut off its shadow while it fades.
        modifier = Modifier
            .fillMaxSize()
            .kuiAnchor(layer)
            .graphicsLayer {
                val shown = currentProgress()
                val at = position
                if (shown >= 1f || at == null || size.width == 0f || size.height == 0f) {
                    alpha = if (at == null) 0f else 1f
                    return@graphicsLayer
                }
                alpha = shown
                scaleX = 0.95f + 0.05f * shown
                scaleY = scaleX
                val origin = at.offset + at.origin
                transformOrigin = TransformOrigin(origin.x / size.width, origin.y / size.height)
                val travel = (1f - shown) * Travel.toPx()
                val towardsAnchor = when {
                    at.side == KuiSide.Top -> Offset(0f, travel)
                    at.side == KuiSide.Bottom -> Offset(0f, -travel)
                    at.origin.x == 0 -> Offset(-travel, 0f)
                    else -> Offset(travel, 0f)
                }
                translationX = towardsAnchor.x
                translationY = towardsAnchor.y
            },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val space = margin.roundToPx()
        val left = insets.getLeft(this, layoutDirection) + space
        val top = insets.getTop(this) + space
        val area = IntRect(
            left = left,
            top = top,
            right = (width - insets.getRight(this, layoutDirection) - space).coerceAtLeast(left),
            bottom = (height - insets.getBottom(this) - space).coerceAtLeast(top),
        )
        val bounds = anchor.boundsIn(layer)
        if (bounds == null) return@Layout layout(width, height) {}

        val placement = KuiAnchoredPlacement(
            anchor = bounds.inflate(outset.roundToPx()),
            area = area,
            side = side,
            align = align,
            gap = gap.roundToPx(),
            layoutDirection = layoutDirection,
        )
        val max = placement.maxSize(MinHeight.roundToPx())
        val card = measurables.single().measure(Constraints(maxWidth = max.width, maxHeight = max.height))
        val size = IntSize(card.width, card.height)
        val place = placement.position(size, current = if (visible) position?.side else null)
        position = place
        layout(width, height) { card.place(place.offset) }
    }
}

/**
 * The layer that popovers and menus are drawn in: as large as the window, invisible, and the only
 * thing that takes input while [open]. A press outside of the card, Escape, and back call [onClose].
 *
 * @param modifier applied to the whole layer, for example to watch the mouse.
 * @param takesFocus see [KuiModalLayer].
 * @param content the cards, each in [KuiAnchored]. Gets the progress of the opening, from 0 to 1.
 */
@Composable
internal fun KuiFloatingLayer(
    open: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    takesFocus: Boolean = true,
    content: @Composable (progress: () -> Float) -> Unit,
) {
    val motion = LocalKuiMotion.current
    val transition = rememberKuiModalTransition()
    KuiModalLayer(
        open = open,
        present = transition.present,
        scrim = { 0f },
        onBack = onClose,
        onClickOutside = null,
        takesFocus = takesFocus,
    ) {
        transition.Run(open, openMillis = motion.baseMillis, closeMillis = motion.fastMillis)
        Box(modifier.fillMaxSize()) {
            DismissArea(onClose)
            content { transition.progress }
        }
    }
}

/**
 * Covers the window behind a card and asks to close it: a mouse as soon as it is pressed, a finger
 * when it is lifted in the same place, because it may have wanted to scroll.
 */
@Composable
private fun DismissArea(onDismiss: () -> Unit) {
    val dismiss by rememberUpdatedState(onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    if (down.type == PointerType.Mouse) {
                        dismiss()
                        return@awaitEachGesture
                    }
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        val moved = (change.position - down.position).getDistance()
                        if (change.isConsumed || moved > viewConfiguration.touchSlop) break
                        if (change.changedToUp()) {
                            change.consume()
                            dismiss()
                            break
                        }
                    }
                }
            },
    )
}

/** The box that floats: card surface, border, and a shadow. */
@Composable
internal fun KuiFloatingCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalKuiColors.current
    val shape = RoundedCornerShape(LocalKuiRadius.current.md)
    KuiSurface(
        modifier = modifier
            .dropShadow(shape, Shadow(radius = 6.dp, spread = (-1).dp, offset = DpOffset(0.dp, 4.dp), alpha = 0.1f))
            .dropShadow(shape, Shadow(radius = 4.dp, spread = (-2).dp, offset = DpOffset(0.dp, 2.dp), alpha = 0.1f))
            .semantics { dismiss { onDismiss(); true } }
            // Keeps clicks on the card from reaching the dismiss area behind it.
            .pointerInput(Unit) {},
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        shape = shape,
    ) {
        CompositionLocalProvider(LocalKuiContentColor provides colors.cardForeground, content = content)
    }
}
