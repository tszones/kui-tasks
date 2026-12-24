package dev.kui.ui.components.drawer

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.kui.ui.components.modal.awaitFirstFrames
import dev.kui.ui.theme.KuiMotion
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Starts fast and comes to rest slowly, so that a long way does not feel slow. */
private val SlideEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** A release moves on for this long at its speed, in seconds. Where that ends decides where the drawer goes. */
private const val Projection = 0.2f

/** From this speed on, in dp per second, a release is a flick: it always leaves in its direction. */
internal const val FlickSpeed = 500f

/**
 * The heights a [KuiDrawer] rests at, and the one it is at.
 *
 * Create it with [rememberKuiDrawerState].
 */
@Stable
class KuiDrawerState internal constructor(
    /** Heights as parts of the window, from low to high. Empty when the drawer is as high as its content. */
    val heights: List<Float>,
) {
    private var index by mutableIntStateOf(0)

    /** The height it rests at or is moving to. `null` when the drawer is as high as its content. */
    val height: Float? get() = heights.getOrNull(index)

    /** Moves an open drawer to the closest of its [heights]. It opens at the lowest one. */
    fun moveTo(height: Float) {
        if (heights.isEmpty() || openness == 0f) return
        select(heights.indices.minBy { abs(heights[it] - height) })
        settle(velocity = 0f)
    }

    internal fun moveBy(steps: Int): Boolean {
        val next = (index + steps).coerceIn(0, (heights.size - 1).coerceAtLeast(0))
        if (next == index) return false
        moveTo(heights[next])
        return true
    }

    internal val isHighest: Boolean get() = index >= heights.size - 1

    /** How far the opening animation is, from 0 to 1. */
    private var openness by mutableFloatStateOf(0f)

    /** Pixels above the height it belongs to; negative below. This is what a finger moves. */
    private var displacement by mutableFloatStateOf(0f)

    /** The [heights] in pixels, or that of the content. Set by the layout, which every reader follows. */
    private var stops = floatArrayOf()

    private var job: Job? = null
    private var runs = 0
    private var scope: CoroutineScope? = null
    private var motion = KuiMotion.Default

    /** Speed of the release that asked to close, in pixels per second downwards. */
    private var closingVelocity = 0f
    internal var canDragAway = true

    /** Whether a finger pulls at a drawer that cannot be dragged away. */
    private var resists = false
    internal var onDragAway: () -> Unit = {}

    internal val present: Boolean by derivedStateOf { openness > 0f }

    /** Whether it is where it belongs, or as high as it goes. */
    internal val rests: Boolean get() = openness == 1f && !isMoving && displacement == 0f
    internal var isMoving by mutableStateOf(false)
        private set
    private var caught = false
    private val stop: Float get() = stops.getOrElse(index) { 0f }
    private val position: Float get() = (stop + displacement) * openness

    /**
     * Pixels of the drawer above the bottom of the window. Where it cannot go, it follows a finger
     * only a little.
     */
    internal val visible: Float
        get() {
            val position = position
            if (stops.isEmpty()) return 0f
            return when {
                position > stops.last() -> stops.last() + resist(position - stops.last())
                resists && position < stops.first() -> stops.first() - resist(stops.first() - position)
                else -> position
            }
        }

    /** Opacity of the scrim: it goes as the drawer is pulled down. */
    internal val scrim: Float get() = if (stops.isEmpty()) 0f else (visible / stops.first().coerceAtLeast(1f)).coerceIn(0f, 1f)

    internal val atTop: Boolean get() = position >= stops.lastOrNull() ?: 0f

    /** The keyboard, a rotated phone, and new content change the stops. The drawer stays on its own. */
    internal fun updateStops(stops: FloatArray) {
        this.stops = stops
    }

    internal fun attach(scope: CoroutineScope, motion: KuiMotion) {
        this.scope = scope
        this.motion = motion
    }

    /** Forgets everything, for a drawer that left the composition while it was open. */
    internal fun detach() {
        stopMoving()
        scope = null
        openness = 0f
        displacement = 0f
        index = 0
    }

    internal fun open() {
        val first = openness == 0f
        if (first) {
            index = 0
            displacement = 0f
        }
        resists = false
        run {
            if (motion.baseMillis == 0) {
                openness = 1f
                displacement = 0f
                return@run
            }
            if (first) awaitFirstFrames()
            // Opened again while it was closing. It goes on from where it is.
            grab()
            val from = if (first) -stop else displacement
            openness = 1f
            slide(from, tween(2 * motion.baseMillis, easing = SlideEasing))
        }
    }

    internal fun close() = run {
        if (resists) displacement = visible - stop
        resists = false
        val velocity = closingVelocity
        closingVelocity = 0f
        if (openness > 0f && motion.fastMillis > 0) {
            val spec = if (velocity > 0f) settling() else tween<Float>(2 * motion.fastMillis, easing = SlideEasing)
            animate(openness, 0f, -velocity * openness / position.coerceAtLeast(1f), spec) { value, _ ->
                openness = value.coerceAtLeast(0f)
            }
        }
        openness = 0f
    }

    /** Stops an animation, so that the drawer can be moved from where it is. */
    internal fun grab() {
        val position = position
        openness = if (openness == 0f) 0f else 1f
        displacement = position - stop
    }

    internal fun startDrag() {
        caught = false
        stopMoving()
        grab()
    }

    /** Stops a moving drawer under a finger. Returns whether it was moving. */
    internal fun catch(): Boolean {
        if (!isMoving) return false
        startDrag()
        caught = true
        return true
    }

    /** For a finger that caught the drawer and did not drag it. */
    internal fun letGo(flick: Float) {
        if (caught) release(velocity = 0f, flick)
    }

    /** Moves the drawer down by [delta] pixels, but not above [limit]. Returns how far it went. */
    internal fun drag(delta: Float, toTop: Boolean = false): Float {
        if (isMoving) startDrag()
        caught = false
        resists = !canDragAway
        val before = displacement
        displacement -= delta
        if (toTop) displacement = displacement.coerceAtMost(stops.last() - stop)
        return before - displacement
    }

    /** For a drawer that was pulled up all the way by a list, which now scrolls on by itself. */
    internal fun restAtTop() {
        index = (stops.size - 1).coerceAtLeast(0)
        displacement = 0f
    }

    /** @param velocity pixels per second, downwards. */
    internal fun release(velocity: Float, flick: Float) {
        caught = false
        if (stops.isEmpty()) return
        val from = position
        val targets = List(stops.size) { it } + if (canDragAway) listOf(-1) else emptyList()
        fun place(target: Int) = if (target < 0) 0f else stops[target]
        val inDirection = when {
            velocity > flick -> targets.filter { place(it) < from }
            velocity < -flick -> targets.filter { place(it) > from }
            else -> targets
        }.ifEmpty { targets }
        val end = from - velocity * Projection
        val target = inDirection.minBy { abs(place(it) - end) }
        if (target >= 0) {
            select(target)
            settle(velocity)
        } else {
            closingVelocity = velocity.coerceAtLeast(0f)
            onDragAway()
            // Back to where it was, unless the caller closes it, which ends this.
            run {
                awaitFirstFrames()
                closingVelocity = 0f
                slide(displacement, settling())
            }
        }
    }

    private fun select(target: Int) {
        displacement += stop - stops.getOrElse(target) { stop }
        index = target
    }

    private fun settle(velocity: Float) = run {
        grab()
        slide(displacement, settling(), -velocity)
    }

    private suspend fun slide(from: Float, spec: FiniteAnimationSpec<Float>, velocity: Float = 0f) {
        displacement = from
        // A fast flick from just below would carry it past the highest place there is.
        val limit = if (index >= stops.size - 1 && from <= 0f) 0f else Float.POSITIVE_INFINITY
        if (motion.baseMillis > 0) {
            animate(from, 0f, velocity, spec) { value, _ -> displacement = value.coerceAtMost(limit) }
        }
        displacement = 0f
    }

    /** Takes about twice the base duration, and goes on at the speed of the finger. */
    private fun settling(): FiniteAnimationSpec<Float> {
        val frequency = 8000f / (2 * motion.baseMillis).coerceAtLeast(1)
        return spring(Spring.DampingRatioNoBouncy, frequency * frequency, visibilityThreshold = null)
    }

    private fun stopMoving() {
        job?.cancel()
        runs += 1
        isMoving = false
    }

    private fun run(block: suspend () -> Unit) {
        stopMoving()
        val run = runs
        job = scope?.launch {
            isMoving = true
            try {
                block()
            } finally {
                // Not when another animation took over.
                if (run == runs) isMoving = false
            }
        }
    }
}

/** Follows less the further it goes, and never further than 120 pixels. */
private fun resist(distance: Float): Float = distance / (2.5f + distance / 120f)

/**
 * State of a [KuiDrawer].
 *
 * Without [heights] the drawer is as high as its content. With several, it opens at the lowest one,
 * and people pull it to the others:
 *
 * ```
 * val state = rememberKuiDrawerState(0.5f, 0.9f)
 * ```
 *
 * @param heights parts of the window height, above 0 and up to 1. The drawer always leaves some of
 *   the page visible above it, so 1 means as high as it can be.
 */
@Composable
fun rememberKuiDrawerState(vararg heights: Float): KuiDrawerState {
    val sorted = heights.toList()
    return remember(sorted) {
        require(sorted.all { it > 0f && it <= 1f }) { "Heights are parts of the window, above 0 and up to 1: $sorted" }
        KuiDrawerState(sorted.distinct().sorted())
    }
}
