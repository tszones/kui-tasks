package dev.kui.ui.components.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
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
import dev.kui.ui.components.modal.awaitFirstFrames
import dev.kui.ui.components.modal.kuiModalInsets
import dev.kui.ui.components.modal.kuiModalPane
import dev.kui.ui.components.modal.kuiModalResize
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.collectIsFocusVisibleAsState
import dev.kui.ui.theme.kuiFocusRing
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val MaxWidth = 640.dp

/** How much of the page stays visible above a drawer, below the status bar. */
private val PageSpace = 24.dp

/**
 * Panel at the bottom of the window that follows the finger. Made for phones; a mouse can drag it
 * too.
 *
 * Pulling it down far enough, or with a flick, closes it. A list inside scrolls first: only when it
 * is at its start does pulling further move the drawer. With a [state] that has several heights,
 * the drawer also stops at those.
 *
 * The caller owns [open]. Dragging it away, Escape, the system back action, and a click on the
 * scrim only call [onDismissRequest]; set [open] to `false` there to close the drawer. If you do
 * not, it returns to where it was. Keep calling [KuiDrawer] with `open = false` instead of leaving
 * it out, otherwise it disappears without its animation. The content is still shown while the
 * drawer slides out, so do not clear the data it reads in the same step.
 *
 * ```
 * var open by remember { mutableStateOf(false) }
 * KuiDrawer(open = open, onDismissRequest = { open = false }) {
 *     KuiDrawerHeader {
 *         KuiDrawerTitle("Share")
 *     }
 *     KuiDrawerContent { ... }
 *     KuiDrawerFooter { ... }
 * }
 * ```
 *
 * Focus works as in a dialog: it moves to the drawer itself, Tab stays inside, and closing returns
 * it to the control that had it. Accessibility services can close the drawer with the dismiss
 * action. With several heights the handle is a button that goes to the next one; the up and down
 * arrow keys work on it too.
 *
 * The drawer stays above the software keyboard, and its content keeps clear of the system bars.
 *
 * It counts as one empty child of the layout it is called in. In a `Row` or `Column` with spacing,
 * put it in a `Box` with its button.
 *
 * @param open whether the drawer is shown.
 * @param onDismissRequest called when the user asks to close the drawer.
 * @param modifier applied to the panel. `Modifier.width` replaces the default width, which is that
 *   of the window up to 640dp.
 * @param state the heights it rests at. By default it is as high as its content.
 * @param dismissOnBackPress whether Escape and the system back action call [onDismissRequest].
 * @param dismissOnClickOutside whether a click on the scrim calls [onDismissRequest].
 * @param dismissOnDrag whether pulling the drawer down calls [onDismissRequest]. When `false` it
 *   gives way only a little.
 * @param handleDescription what accessibility services call the handle of a drawer with several
 *   heights. Pass a localized text.
 * @param content header, content, and footer, stacked.
 */
@Composable
fun KuiDrawer(
    open: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    state: KuiDrawerState = rememberKuiDrawerState(),
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    dismissOnDrag: Boolean = true,
    handleDescription: String = "Resize",
    content: @Composable () -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismissRequest)
    KuiModalLayer(
        open = open,
        present = state.present,
        scrim = { state.scrim },
        onBack = { if (dismissOnBackPress) dismiss() },
        onClickOutside = if (dismissOnClickOutside) onDismissRequest else null,
        coversBottom = true,
    ) {
        val scope = rememberCoroutineScope()
        val motion = LocalKuiMotion.current
        DisposableEffect(state, scope, motion) {
            state.attach(scope, motion)
            onDispose {}
        }
        DisposableEffect(state, dismissOnDrag) {
            state.canDragAway = dismissOnDrag
            state.onDragAway = { dismiss() }
            onDispose {}
        }
        LaunchedEffect(state, open) { if (open) state.open() else state.close() }
        DisposableEffect(state) { onDispose { state.detach() } }

        val density = LocalDensity.current
        val keyboard = WindowInsets.ime
        val top = kuiModalInsets()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val margin = ((maxWidth - MaxWidth) / 2).coerceAtLeast(0.dp)
            Layout(
                content = {
                    DrawerPanel(
                        state = state,
                        dismiss = if (dismissOnDrag || dismissOnBackPress || dismissOnClickOutside) dismiss else null,
                        handleDescription = handleDescription,
                        modifier = modifier,
                        margin = margin,
                        content = content,
                    )
                },
                modifier = Modifier.fillMaxSize(),
            ) { measurables, constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val highest = (height - top.getTop(density) - PageSpace.roundToPx()).coerceAtLeast(0)
                val panel = measurables.single()
                val placeable = if (state.heights.isEmpty()) {
                    panel.measure(Constraints(maxWidth = width, maxHeight = highest)).also {
                        state.updateStops(floatArrayOf(it.height.toFloat()))
                    }
                } else {
                    // The keyboard lifts the drawer by its height, so what was visible still is.
                    val stops = state.heights.map {
                        (it * height).roundToInt().coerceAtLeast(MinHeight.roundToPx())
                            .plus(keyboard.getBottom(density)).coerceAtMost(highest)
                    }
                    state.updateStops(FloatArray(stops.size) { stops[it].toFloat() })
                    // Between its heights the drawer is laid out again and not cut off, so the footer stays in view.
                    val now = state.visible.roundToInt().coerceIn(stops.first(), stops.last())
                    panel.measure(Constraints(maxWidth = width, minHeight = now, maxHeight = now))
                }
                layout(width, height) {
                    placeable.place((width - placeable.width) / 2, height - state.visible.roundToInt())
                }
            }
        }
    }
}

/** @param margin the space on each side of a drawer that is narrower than the window. A camera cutout may be there. */
@Composable
private fun DrawerPanel(
    state: KuiDrawerState,
    dismiss: (() -> Unit)?,
    handleDescription: String,
    modifier: Modifier,
    margin: Dp,
    content: @Composable () -> Unit,
) {
    val colors = LocalKuiColors.current
    val radius = LocalKuiRadius.current.lg
    val labels = remember { KuiModalLabels() }
    val flick = with(LocalDensity.current) { FlickSpeed.dp.toPx() }
    val speed = remember { FingerSpeed() }
    val nested = remember(state, flick) { DrawerNestedScroll(state, speed, flick) }

    BoxWithConstraints(
        modifier
            .widthIn(max = MaxWidth)
            .fillMaxWidth()
            .kuiModalPane(labels)
            .semantics { if (dismiss != null) dismiss { dismiss(); true } }
            .pointerInput(nested) {
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        nested.press()
                        speed.start(down)
                        // A finger on a moving drawer stops it and does not click. What it drags is decided
                        // as always, so that a second flick scrolls the list.
                        if (state.catch()) down.consume()
                        try {
                            do {
                                // Before anything that lets go of the drawer asks for the speed.
                                speed.add(awaitPointerEvent(PointerEventPass.Initial))
                                val event = awaitPointerEvent(PointerEventPass.Final)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            launch { nested.lift() }
                            state.letGo(flick)
                        }
                    }
                }
            }
            .draggable(
                state = rememberDraggableState { state.drag(it) },
                orientation = Orientation.Vertical,
                onDragStarted = { state.startDrag() },
                onDragStopped = { state.release(speed.current(), flick) },
            )
            .nestedScroll(nested)
            .drawBehind { drawPanel(colors.card, colors.border, radius) }
            .windowInsetsPadding(
                kuiModalInsets()
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    .exclude(WindowInsets(left = margin, right = margin)),
            )
            .then(if (state.heights.isEmpty()) Modifier.kuiModalResize() else Modifier),
    ) {
        val room = constraints
        val stackHeight = room.maxHeight - with(LocalDensity.current) { HandleSpace.roundToPx() }
        CompositionLocalProvider(LocalKuiModalLabels provides labels) {
            Column {
                Handle(state, handleDescription, Modifier.align(Alignment.CenterHorizontally))
                KuiModalStack(
                    viewportHeight = stackHeight,
                    fill = room.hasFixedHeight,
                    belowHandle = true,
                    content = content,
                )
            }
        }
    }
}

/** The lowest of several heights, so that the footer is in view on a phone on its side, too. */
private val MinHeight = 280.dp

/** From the top edge to the title: the handle and the space around it. */
private val HandleSpace = 24.dp

@Composable
private fun Handle(state: KuiDrawerState, description: String, modifier: Modifier) {
    val colors = LocalKuiColors.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusVisibleAsState()
    val resizes = state.heights.size > 1
    Box(
        modifier = modifier
            .size(64.dp, HandleSpace)
            .then(
                if (!resizes) {
                    Modifier
                } else {
                    Modifier
                        .semantics {
                            contentDescription = description
                            stateDescription = "${((state.height ?: 0f) * 100).roundToInt()}%"
                        }
                        .onKeyEvent {
                            val steps = when (it.key) {
                                Key.DirectionUp -> 1
                                Key.DirectionDown -> -1
                                else -> 0
                            }
                            if (steps != 0 && it.type == KeyEventType.KeyDown) state.moveBy(steps)
                            steps != 0
                        }
                        .clickable(source, indication = null, role = Role.Button) {
                            if (state.isHighest) state.moveTo(state.heights.first()) else state.moveBy(1)
                        }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .kuiFocusRing(focused, colors.ring, cornerRadius = 2.dp)
                .size(40.dp, 4.dp)
                .background(colors.mutedForeground.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
        )
    }
}

/**
 * How fast a finger moves down, from the way it went.
 *
 * On iOS, Compose takes the speed from where the finger is in the drawer. The drawer moves with the
 * finger, so there it would be 0.
 */
private class FingerSpeed {
    private var tracker = VelocityTracker()
    private var finger = PointerId(0)
    private var way = 0f

    fun start(down: PointerInputChange) {
        tracker = VelocityTracker()
        finger = down.id
        way = 0f
        tracker.addPosition(down.uptimeMillis, Offset.Zero)
    }

    fun add(event: PointerEvent) {
        val change = event.changes.firstOrNull { it.id == finger } ?: return
        way += change.positionChangeIgnoreConsumed().y
        tracker.addPosition(change.uptimeMillis, Offset(0f, way))
        // Another finger goes on with the drag.
        if (!change.pressed) event.changes.firstOrNull { it.pressed }?.let { finger = it.id }
    }

    /** In pixels per second. */
    fun current(): Float = tracker.calculateVelocity().y
}

/** Gives the drawer what a list inside cannot use, and takes back its height before the list scrolls. */
private class DrawerNestedScroll(
    private val state: KuiDrawerState,
    private val speed: FingerSpeed,
    private val flick: Float,
) : NestedScrollConnection {
    /** A mouse wheel reports the same kind of scrolling but never lets go, so it does not move the drawer. */
    private var touched = false
    private var presses = 0

    fun press() {
        touched = true
        presses += 1
    }

    /** A list reports the last part of a drag only after the finger is gone, so this waits for it. */
    suspend fun lift() {
        val press = presses
        awaitFirstFrames()
        if (press == presses) touched = false
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!touched || source != NestedScrollSource.UserInput || available.y >= 0 || state.atTop) return Offset.Zero
        return Offset(0f, state.drag(available.y, toTop = true))
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!touched || source != NestedScrollSource.UserInput || available.y <= 0) return Offset.Zero
        return Offset(0f, state.drag(available.y))
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (state.rests) return Velocity.Zero
        if (state.atTop) {
            state.restAtTop()
            return Velocity.Zero
        }
        state.release(speed.current(), flick)
        return available.copy(x = 0f)
    }
}

/** On iOS the popup ends at the safe area, so the panel is drawn on below its lower edge. */
private fun DrawScope.drawPanel(fill: Color, border: Color, radius: Dp) {
    val size = Size(size.width, size.height * 2)
    val corner = CornerRadius(radius.toPx())
    drawRoundRect(fill, size = size, cornerRadius = corner)
    val line = 1.dp.toPx()
    drawRoundRect(
        color = border,
        topLeft = Offset(line / 2, line / 2),
        size = Size(size.width - line, size.height),
        cornerRadius = CornerRadius(corner.x - line / 2),
        style = Stroke(line),
    )
}

/** Groups the title and description at the top of a [KuiDrawer]. */
@Composable
fun KuiDrawerHeader(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = KuiModalHeader(modifier, content)

/** Drawer heading using the title typography token. Also the accessible name of the [KuiDrawer]. */
@Composable
fun KuiDrawerTitle(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalKuiColors.current.cardForeground,
) = KuiModalTitle(text, modifier, color)

/** Supporting text for a drawer heading, using muted foreground. Read together with the title. */
@Composable
fun KuiDrawerDescription(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalKuiColors.current.mutedForeground,
) = KuiModalDescription(text, modifier, color)

/**
 * Main body of a [KuiDrawer]. Scrolls when it is too tall; call it directly in the drawer, not
 * inside another layout, so that the header and footer stay in place.
 *
 * @param scrollable pass `false` when [content] scrolls by itself, such as a `LazyColumn`.
 */
@Composable
fun KuiDrawerContent(
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    content: @Composable () -> Unit,
) = KuiModalContent(modifier, scrollable, content)

/**
 * Action row at the bottom of a [KuiDrawer]. Actions that do not fit next to each other, for
 * example at a large system font size, continue on the next line.
 */
@Composable
fun KuiDrawerFooter(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = KuiModalFooter(modifier, content)
