package dev.kui.ui.components.scrollarea

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.kui.ui.theme.KuiControlSizes
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiControlSizes
import dev.kui.ui.theme.LocalKuiMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** How much of the edge a scrollbar takes: the thumb and the space around it that can be clicked. */
val KuiScrollbarThickness = 12.dp

private val ThumbMinLength = 32.dp
private val ThumbInset = 2.dp

/**
 * One scrollbar, for a place that [KuiScrollArea] does not cover, such as beside the rows of a table
 * but not its header. It fills the length it is given.
 *
 * With a mouse, the thumb is thin, gets thicker under the pointer, and can be dragged. A click beside
 * it scrolls by a page, and holding the button goes on until the thumb is under the pointer. With a
 * finger, the bar only shows while something scrolls and takes no touches. It is gone when everything
 * fits.
 *
 * The keyboard and screen readers pass it by: they scroll the content itself.
 *
 * @param state state of what scrolls: a `ScrollState`, `LazyListState`, or `LazyGridState`.
 * @param orientation the direction it scrolls in.
 * @param modifier applied to the bar.
 * @param touch whether the bar is for a finger. [KuiScrollArea] finds out by itself.
 */
@Composable
fun KuiScrollbar(
    state: ScrollableState,
    orientation: Orientation,
    modifier: Modifier = Modifier,
    touch: Boolean = LocalKuiControlSizes.current == KuiControlSizes.Touch,
) {
    val colors = LocalKuiColors.current
    val motion = LocalKuiMotion.current
    val mirrored = orientation == Orientation.Horizontal && LocalLayoutDirection.current == LayoutDirection.Rtl
    val bar = remember(state, orientation) { KuiScrollbarState(state, orientation) }
    bar.mirrored = mirrored

    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val active = !touch && (hovered || bar.isDragged)
    val scrollable by remember(state) { derivedStateOf { state.canScrollForward || state.canScrollBackward } }

    val thickness = animateDpAsState(
        targetValue = if (touch) 3.dp else if (active) 8.dp else 4.dp,
        animationSpec = tween(motion.fastMillis),
        label = "kui-scrollbar-thickness",
    )
    val color = animateColorAsState(
        targetValue = if (active) colors.mutedForeground else colors.input,
        animationSpec = tween(motion.fastMillis),
        label = "kui-scrollbar-color",
    )
    val shown = remember { Animatable(if (touch) 0f else 1f) }
    val fadeMillis by rememberUpdatedState(motion.baseMillis)
    LaunchedEffect(state, touch) {
        if (!touch) {
            shown.snapTo(1f)
        } else {
            snapshotFlow { state.isScrollInProgress }.collectLatest { scrolling ->
                if (scrolling) {
                    shown.snapTo(1f)
                } else if (shown.value > 0f) {
                    delay(600)
                    shown.animateTo(0f, tween(fadeMillis))
                }
            }
        }
    }

    val scope = rememberCoroutineScope()
    val pageMillis by rememberUpdatedState(motion.baseMillis)
    Spacer(
        modifier
            .then(if (orientation == Orientation.Vertical) Modifier.width(KuiScrollbarThickness) else Modifier.height(KuiScrollbarThickness))
            // Without input there is nothing in the way of the content below.
            .then(
                if (scrollable && !touch) {
                    Modifier
                        .hoverable(source)
                        .pointerInput(bar, scope) { moveContent(bar, scope) { pageMillis } }
                } else {
                    Modifier
                },
            )
            // Reads the position here, so scrolling draws the bar again and composes nothing.
            .drawBehind {
                if (!scrollable || shown.value == 0f) return@drawBehind
                val thumb = bar.thumb(IntSize(size.width.toInt(), size.height.toInt()), this)
                val width = thickness.value.toPx()
                val inset = ThumbInset.toPx()
                val vertical = orientation == Orientation.Vertical
                val x = if (layoutDirection == LayoutDirection.Rtl) inset else size.width - inset - width
                drawRoundRect(
                    color = color.value,
                    topLeft = if (vertical) Offset(x, thumb.start) else Offset(thumb.start, size.height - inset - width),
                    size = if (vertical) Size(width, thumb.length) else Size(thumb.length, width),
                    cornerRadius = CornerRadius(width / 2),
                    alpha = shown.value,
                )
            },
    )
}

internal class KuiThumb(val start: Float, val length: Float)

/** Turns the position of the content into that of the thumb, and back. */
@Stable
internal class KuiScrollbarState(val scrollable: ScrollableState, private val orientation: Orientation) {
    val content = kuiScrollPosition(scrollable)
    var mirrored = false

    /** While the thumb is dragged it is exactly where the pointer has put it, and the content follows. */
    private var dragged by mutableStateOf<Float?>(null)
    private var draggedLength = 0f

    val isDragged: Boolean by derivedStateOf { dragged != null }

    fun thumb(size: IntSize, density: Density): KuiThumb = with(density) {
        val inset = ThumbInset.toPx()
        val track = (length(size) - inset * 2).coerceAtLeast(0f)
        val fraction = dragged ?: content.fraction
        val length = if (dragged != null) draggedLength else (track * content.visible).coerceAtLeast(ThumbMinLength.toPx()).coerceAtMost(track)
        val start = (track - length) * if (content.reversed != mirrored) 1f - fraction else fraction
        KuiThumb(inset + start, length)
    }

    fun along(position: Offset): Float = if (orientation == Orientation.Vertical) position.y else position.x

    private fun length(size: IntSize) = if (orientation == Orientation.Vertical) size.height else size.width

    fun startDrag(thumb: KuiThumb) {
        draggedLength = thumb.length
        dragged = content.fraction
    }

    /** Returns where the content has to go when the thumb starts at [start]. */
    fun dragTo(start: Float, size: IntSize, density: Density): Float {
        val inset = with(density) { ThumbInset.toPx() }
        val room = length(size) - inset * 2 - draggedLength
        val fraction = if (room <= 0f) 0f else ((start - inset) / room).coerceIn(0f, 1f)
        return (if (content.reversed != mirrored) 1f - fraction else fraction).also { dragged = it }
    }

    fun endDrag() {
        dragged = null
    }

    /** Scrolls towards the pointer by a little less than what is visible, so that a line stays in view. */
    suspend fun page(towardsEnd: Boolean, millis: Int) {
        val forward = towardsEnd != (content.reversed != mirrored)
        val distance = content.viewport * 0.9f
        scrollable.animateScrollBy(if (forward) distance else -distance, tween(millis))
    }
}

private suspend fun PointerInputScope.moveContent(bar: KuiScrollbarState, scope: CoroutineScope, pageMillis: () -> Int) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    if (down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
    down.consume()

    val thumb = bar.thumb(size, this)
    val at = bar.along(down.position)
    if (at in thumb.start..thumb.start + thumb.length) {
        bar.startDrag(thumb)
        try {
            drag(down.id) { change ->
                change.consume()
                val target = bar.dragTo(bar.along(change.position) - (at - thumb.start), size, this)
                // Undispatched, so that the content is there in the same frame as the thumb.
                scope.launch(start = CoroutineStart.UNDISPATCHED) { bar.content.scrollTo(target) }
            }
        } finally {
            bar.endDrag()
        }
    } else {
        var pointer = at
        var held = true
        val towardsEnd = at > thumb.start
        scope.launch {
            var pause = 250L
            while (true) {
                bar.page(towardsEnd, pageMillis())
                delay(pause)
                pause = 50L
                val now = bar.thumb(size, this@moveContent)
                val passed = if (towardsEnd) now.start + now.length >= pointer else now.start <= pointer
                if (!held || passed) break
            }
        }
        try {
            drag(down.id) { change ->
                change.consume()
                pointer = bar.along(change.position)
            }
        } finally {
            held = false
        }
    }
}

/** A mouse has been used in this app, so a click does not mean that there is a touchscreen. */
private var mouseSeen = false

/**
 * Whether the last pointer in this area was a finger. Before there was one, the theme and the system
 * decide. Compose for Desktop also calls the input mode "touch" after a click with the mouse.
 */
@Composable
internal fun rememberKuiScrollPointer(): MutableState<Boolean> {
    val touchTheme = LocalKuiControlSizes.current == KuiControlSizes.Touch
    val inputMode = LocalInputModeManager.current
    return remember { mutableStateOf(touchTheme || inputMode.inputMode == InputMode.Touch && !mouseSeen) }
}

/** Watches the pointers in this area without using them. */
internal fun Modifier.kuiScrollPointer(touch: MutableState<Boolean>): Modifier = pointerInput(touch) {
    awaitPointerEventScope {
        while (true) {
            when (awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.type) {
                PointerType.Mouse -> {
                    mouseSeen = true
                    touch.value = false
                }
                PointerType.Touch, PointerType.Stylus -> touch.value = true
                else -> Unit
            }
        }
    }
}
