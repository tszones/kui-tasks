package dev.kui.ui.components.toast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.button.KuiButton
import dev.kui.ui.components.button.KuiButtonSize
import dev.kui.ui.components.button.KuiButtonText
import dev.kui.ui.components.modal.LocalKuiModalOverlay
import dev.kui.ui.components.modal.kuiModalInsets
import dev.kui.ui.components.spinner.KuiSpinner
import dev.kui.ui.components.surface.KuiSurface
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** From this window width on, [KuiToastPosition.Auto] is [KuiToastPosition.BottomEnd]. */
private val WideWindow = 600.dp

private val MaxWidth = 356.dp

/** How far a toast in the pile looks out behind the one in front of it. */
private val Peek = 14.dp

/** Space between toasts in the list. */
private val Gap = 12.dp

/** So many toasts are seen at once. Older ones wait behind them. */
private const val VisibleToasts = 3

/** A toast that was moved this far goes away. */
private val SwipeDistance = 48.dp

/** So does one that is let go at this speed, per second. */
private val SwipeSpeed = 400.dp

/** How long the time stands still after a finger let go. */
private const val TouchRest = 3_000L

/** Around each toast. A layer that is not opaque is cut off at its bounds, so the shadow has to be inside. */
private val ShadowSpace = 16.dp

/** The [KuiToasterState] of the [KuiToaster] around this content. */
val LocalKuiToaster = staticCompositionLocalOf<KuiToasterState> {
    error("There is no KuiToaster. Put one around the content of the app, inside KuiTheme.")
}

private val LocalToasterOrNull = staticCompositionLocalOf<KuiToasterState?> { null }

/**
 * Place for toasts: short messages that go away by themselves.
 *
 * Put it once around the whole app, inside the theme. Then show a toast from anywhere below it:
 *
 * ```
 * KuiTheme {
 *     KuiToaster {
 *         App()
 *     }
 * }
 *
 * val toaster = LocalKuiToaster.current
 * KuiButton(onClick = { toaster.success("Link copied") }) { KuiButtonText("Copy link") }
 * ```
 *
 * Several toasts are a pile with the newest in front. It opens to a list under a pointer, a finger,
 * or the keyboard focus, and until those leave no toast goes away. Up to three are seen; older ones
 * wait behind them. A toast can be swiped or dragged away to either side, and towards the edge.
 *
 * Toasts are drawn over dialogs, sheets, and drawers of Kui. They keep clear of the system bars and
 * the software keyboard. Mark a bottom bar with [kuiToastsAbove] to keep it clear, too.
 *
 * Accessibility services read a toast when it appears, and focus stays where it is. On a keyboard,
 * F8 goes to the button in the newest toast. Do not put
 * something in a toast that people have to see or answer: use a dialog or an alert for that.
 *
 * @param modifier applied to the box around [content] and the toasts.
 * @param state shows the toasts. Pass your own to show them from outside the composition.
 * @param position the corner or edge they are at. By default the bottom end, or the bottom center in
 *   a narrow window.
 * @param content the app.
 */
@Composable
fun KuiToaster(
    modifier: Modifier = Modifier,
    state: KuiToasterState = rememberKuiToasterState(),
    position: KuiToastPosition = KuiToastPosition.Auto,
    content: @Composable () -> Unit,
) {
    val stack: @Composable () -> Unit = remember(state, position) { { ToastStack(state, position) } }
    val app = remember { FocusRequester() }
    Box(
        modifier = modifier.onPreviewKeyEvent {
            val goes = it.key == Key.F8 && state.toasts.isNotEmpty()
            if (goes && it.type == KeyEventType.KeyDown) {
                app.saveFocusedChild()
                state.focus.requestFocus()
            }
            goes
        },
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(
            LocalKuiToaster provides state,
            LocalToasterOrNull provides state,
            // A dialog is a window of its own on Android and would cover the toasts.
            LocalKuiModalOverlay provides stack,
        ) {
            Box(Modifier.focusRequester(app).focusGroup(), propagateMinConstraints = true) { content() }
        }
        stack()
    }
    ToastDriver(state, onFocusLost = { app.restoreFocusedChild() })
}

/**
 * Keeps toasts above this element, such as a tab bar at the bottom of the window. Does nothing
 * without a [KuiToaster], or when the toasts are at the top.
 */
fun Modifier.kuiToastsAbove(): Modifier = composed {
    val state = LocalToasterOrNull.current ?: return@composed this
    val key = remember { Any() }
    DisposableEffect(state) { onDispose { state.covered.remove(key) } }
    onGloballyPositioned {
        val covered = it.findRootCoordinates().size.height - it.positionInRoot().y.roundToInt()
        if (state.covered[key] != covered) state.covered[key] = covered
    }
}

/** Lets toasts enter, wait, and leave. There is one of it, however many copies of the stack there are. */
@Composable
private fun ToastDriver(state: KuiToasterState, onFocusLost: () -> Unit) {
    val scope = rememberCoroutineScope()
    val motion = LocalKuiMotion.current
    val accessibility = LocalAccessibilityManager.current
    SideEffect { state.attach(scope, motion) }
    val expanded = state.expanded
    LaunchedEffect(state, expanded) { state.expand(expanded) }
    for (toast in state.toasts) key(toast) {
        LaunchedEffect(toast.leaving) {
            if (!toast.leaving) {
                state.enter(toast)
            } else {
                // The keyboard goes on where it was before, not at the top of the page.
                if (toast.focused) onFocusLost()
                state.leave(toast)
            }
        }
        LaunchedEffect(toast.content) {
            val content = toast.content
            if (content.duration == Int.MAX_VALUE) return@LaunchedEffect
            var left = accessibility?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = content.duration.toLong(),
                containsIcons = content.variant != KuiToastVariant.Default,
                containsText = true,
                containsControls = content.action != null,
            ) ?: content.duration.toLong()
            while (left > 0) {
                delay(100)
                // There are no frames while the app is in the background, so the time stands still.
                withFrameNanos {}
                if (!state.expanded) left -= 100
            }
            state.dismiss(toast)
        }
    }
}

@Composable
private fun ToastStack(state: KuiToasterState, position: KuiToastPosition) {
    val layer = remember { Any() }
    DisposableEffect(state) {
        state.layers.add(layer)
        onDispose {
            state.layers.remove(layer)
            // It can no longer report that they went away.
            state.hovered = false
            state.focused = false
            state.touched = false
        }
    }
    val onTop = state.layers.lastOrNull() === layer
    val spacing = LocalKuiSpacing.current

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(if (onTop) Modifier else Modifier.clearAndSetSemantics {}),
    ) {
        val place = if (position != KuiToastPosition.Auto) {
            position
        } else if (maxWidth >= WideWindow) {
            KuiToastPosition.BottomEnd
        } else {
            KuiToastPosition.BottomCenter
        }
        val top = place in listOf(KuiToastPosition.TopStart, KuiToastPosition.TopCenter, KuiToastPosition.TopEnd)
        val alignment = when (place) {
            KuiToastPosition.TopStart -> Alignment.TopStart
            KuiToastPosition.TopCenter -> Alignment.TopCenter
            KuiToastPosition.TopEnd -> Alignment.TopEnd
            KuiToastPosition.BottomStart -> Alignment.BottomStart
            KuiToastPosition.BottomEnd, KuiToastPosition.Auto -> Alignment.BottomEnd
            KuiToastPosition.BottomCenter -> Alignment.BottomCenter
        }
        val covered = remember(state) {
            object : WindowInsets {
                override fun getLeft(density: Density, layoutDirection: LayoutDirection) = 0
                override fun getRight(density: Density, layoutDirection: LayoutDirection) = 0
                override fun getTop(density: Density) = 0
                override fun getBottom(density: Density) = state.covered.values.maxOrNull() ?: 0
            }
        }
        Stack(
            state = state,
            top = top,
            usable = onTop,
            modifier = Modifier
                .align(alignment)
                .windowInsetsPadding(kuiModalInsets().union(covered))
                .padding(spacing.lg),
        )
    }
}

/**
 * Places the toasts from how much of each is there, and how far the stack is open. Nothing else is
 * animated, so whatever happens at the same time cannot get out of step.
 */
@Composable
private fun Stack(state: KuiToasterState, top: Boolean, usable: Boolean, modifier: Modifier) {
    val margin = LocalKuiSpacing.current.lg
    val toasts = state.toasts.toList()
    val pile = remember(toasts) { ToastPile(state, toasts) }
    Layout(
        content = {
            toasts.forEachIndexed { index, toast -> key(toast) { ToastCard(state, pile, index, top) } }
        },
        modifier = modifier
            .then(if (usable) Modifier.focusRequester(state.focus) else Modifier)
            .onFocusChanged { if (usable) state.focused = it.hasFocus }
            .focusGroup()
            .then(if (usable) Modifier.pointerInput(state) { watchPointer(state) } else Modifier),
    ) { measurables, constraints ->
        val width = minOf(MaxWidth.roundToPx(), constraints.maxWidth)
        // The front one first: the height of the others depends on it.
        val space = ShadowSpace.roundToPx()
        val cards = measurables.map { it.measure(Constraints.fixedWidth(width + 2 * space)) }
        val offsets = FloatArray(cards.size)
        var listed = 0f
        var height = 0f
        cards.forEachIndexed { index, card ->
            val presence = toasts[index].presence
            val order = pile.order(index)
            val piled = Peek.toPx() * minOf(order, VisibleToasts - 1f)
            offsets[index] = piled + (listed - piled) * state.expansion
            val seen = presence * (VisibleToasts - order).coerceIn(0f, 1f)
            listed += (toasts[index].height + Gap.toPx()) * seen
            height = maxOf(height, (offsets[index] + card.height - 2 * space) * seen)
        }
        layout(width, height.roundToInt()) {
            for (index in cards.indices.reversed()) {
                val toast = toasts[index]
                val order = pile.order(index)
                val opacity = toast.presence * (VisibleToasts - order).coerceIn(0f, 1f)
                if (opacity == 0f) continue
                val card = cards[index]
                val cardHeight = card.height - 2 * space
                val front = (1f - order).coerceIn(0f, 1f)
                // The front one comes from outside of the window and leaves the same way.
                val outside = if (toast.swipedAway) 0f else (1f - toast.presence) * front * (cardHeight + margin.toPx())
                val offset = offsets[index] - outside
                val y = if (top) offset else height.roundToInt() - cardHeight - offset
                val piled = 1f - state.expansion
                card.placeWithLayer(-space, -space, zIndex = -index.toFloat()) {
                    alpha = opacity
                    translationX = toast.swipe.x
                    translationY = y + toast.swipe.y
                    val scale = 1f - 0.05f * minOf(order, VisibleToasts.toFloat()) * piled
                    scaleX = scale
                    scaleY = scale
                    // It shrinks towards the side that looks out.
                    transformOrigin = TransformOrigin(0.5f, (if (top) space + cardHeight else space) / card.height.toFloat())
                }
            }
        }
    }
}

/** Opens the stack while a mouse is over it or a finger on it, and for a moment after. */
private suspend fun PointerInputScope.watchPointer(state: KuiToasterState) = awaitPointerEventScope {
    var fingers = false
    try {
        while (true) {
            val event = if (fingers || !state.touched) {
                awaitPointerEvent(PointerEventPass.Initial)
            } else {
                // Long enough to read on after a tap.
                withTimeoutOrNull(TouchRest) { awaitPointerEvent(PointerEventPass.Initial) }
            }
            if (event == null) {
                state.touched = false
                continue
            }
            val mouse = event.changes.any { it.type == PointerType.Mouse }
            when {
                // A pressed mouse still reports here when it is somewhere else, and nothing says
                // that it left when it is let go there.
                mouse -> state.hovered = event.type != PointerEventType.Exit && event.changes.any {
                    it.pressed || !it.isOutOfBounds(size, Size.Zero)
                }
                else -> {
                    fingers = event.changes.any { it.pressed }
                    state.touched = true
                }
            }
        }
    } catch (cancelled: CancellationException) {
        state.touched = false
        state.hovered = false
        throw cancelled
    }
}

@Composable
private fun ToastCard(state: KuiToasterState, pile: ToastPile, index: Int, top: Boolean) {
    val toast = pile.toasts[index]
    val colors = LocalKuiColors.current
    val spacing = LocalKuiSpacing.current
    val shape = RoundedCornerShape(LocalKuiRadius.current.lg)
    val content = toast.content
    KuiSurface(
        modifier = Modifier
            .padding(ShadowSpace)
            .onFocusChanged { toast.focused = it.hasFocus }
            .semantics {
                // Without this a screen reader reads the toast again while it leaves.
                if (!toast.leaving) {
                    liveRegion = if (content.variant == KuiToastVariant.Error) LiveRegionMode.Assertive else LiveRegionMode.Polite
                }
                dismiss {
                    state.dismiss(toast)
                    true
                }
            }
            .pointerInput(state, toast, top) { detectSwipe(state, toast, top) }
            .dropShadow(shape, Shadow(radius = 12.dp, offset = DpOffset(0.dp, 4.dp), alpha = 0.1f)),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        shape = shape,
    ) {
        Row(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                    if (toast.height != placeable.height) toast.height = placeable.height
                    layout(placeable.width, pile.shownHeight(index)) {
                        placeable.placeWithLayer(0, 0) {
                            // In the pile only the front one can be read.
                            val order = if (index < 0) 0f else pile.order(index)
                            val hidden = order.coerceIn(0f, 1f) * (1f - state.expansion)
                            alpha = 1f - hidden
                        }
                    }
                }
                .padding(spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToastIcon(content.variant)
            Column(
                modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                KuiText(content.title, variant = KuiTextVariant.Label, color = colors.cardForeground)
                if (content.description != null) KuiText(content.description, color = colors.mutedForeground)
            }
            if (content.action != null) {
                KuiButton(
                    onClick = {
                        if (!toast.leaving) {
                            state.dismiss(toast)
                            content.action.onClick()
                        }
                    },
                    size = KuiButtonSize.Small,
                ) {
                    KuiButtonText(content.action.label)
                }
            }
        }
    }
}

@Composable
private fun ToastIcon(variant: KuiToastVariant) {
    val colors = LocalKuiColors.current
    when (variant) {
        KuiToastVariant.Default -> {}
        KuiToastVariant.Loading -> KuiSpinner(size = 16.dp, color = colors.mutedForeground, contentDescription = null)
        KuiToastVariant.Success -> Mark(colors.cardForeground) { side ->
            moveTo(side * 0.31f, side * 0.52f)
            lineTo(side * 0.44f, side * 0.65f)
            lineTo(side * 0.69f, side * 0.38f)
        }
        KuiToastVariant.Error -> Mark(colors.destructive) { side ->
            moveTo(side * 0.5f, side * 0.29f)
            lineTo(side * 0.5f, side * 0.53f)
            moveTo(side * 0.5f, side * 0.70f)
            lineTo(side * 0.5f, side * 0.71f)
        }
    }
}

/** A circle with a sign in it. */
@Composable
private fun Mark(color: Color, sign: Path.(side: Float) -> Unit) {
    Canvas(Modifier.size(16.dp)) {
        val line = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color, radius = (size.minDimension - line.width) / 2, style = line)
        drawPath(Path().apply { sign(size.minDimension) }, color, style = line)
    }
}

/** Sideways, and up or down to the edge the toasts are at. The other way it hardly moves. */
private suspend fun PointerInputScope.detectSwipe(state: KuiToasterState, toast: KuiToast, top: Boolean) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    var moved = Offset.Zero
    awaitTouchSlopOrCancellation(down.id) { change, over ->
        change.consume()
        moved = over
    } ?: return@awaitEachGesture
    // The card moves with the finger, so positions in it say nothing about the speed. The way does.
    val tracker = VelocityTracker()
    var way = Offset.Zero
    toast.swipeJob?.cancel()
    val sideways = abs(moved.x) > abs(moved.y)
    val outward = if (top) -1f else 1f
    var distance = if (sideways) toast.swipe.x + moved.x else toast.swipe.y + moved.y

    fun follow() {
        toast.swipe = when {
            sideways -> Offset(distance, 0f)
            distance * outward > 0 -> Offset(0f, distance)
            else -> Offset(0f, distance / 8)
        }
    }
    follow()
    var ended = false
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        way += change.positionChange()
        tracker.addPosition(change.uptimeMillis, way)
        if (change.changedToUp()) {
            ended = true
            break
        }
        if (!change.pressed || change.isConsumed) break
        val step = change.positionChange()
        distance += if (sideways) step.x else step.y
        change.consume()
        follow()
    }
    val velocity = tracker.calculateVelocity().let { if (sideways) it.x else it.y }
    val towards = if (abs(velocity) > SwipeSpeed.toPx()) velocity else distance
    val far = abs(distance) > SwipeDistance.toPx() || abs(velocity) > SwipeSpeed.toPx()
    val away = ended && far && towards * distance > 0 && (sideways || distance * outward > 0)
    val target = when {
        !away -> Offset.Zero
        sideways -> Offset(if (distance > 0) size.width * 1.2f else -size.width * 1.2f, 0f)
        else -> Offset(0f, outward * size.height * 1.5f)
    }
    state.release(toast, target, away)
}
