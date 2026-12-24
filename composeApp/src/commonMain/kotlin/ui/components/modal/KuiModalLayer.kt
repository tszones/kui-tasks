package dev.kui.ui.components.modal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.abs

/** Dims the page in both appearances. A palette color would lighten a dark page or tint a light one. */
private val ScrimColor = Color.Black.copy(alpha = 0.5f)

/**
 * Drawn on top of every modal layer. A toaster puts its toasts here: on Android a modal is a window
 * of its own, which would cover them.
 */
internal val LocalKuiModalOverlay = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

/**
 * What every modal component stands on: a layer as large as the window with a scrim, which takes
 * all input until it is closed.
 *
 * It is built on [Popup], not on `Dialog`: from common code, `Dialog` cannot change the color of
 * its scrim or turn off its own animation. Like any [Popup] it counts as one empty child of the
 * layout it is called in, whether it is open or not.
 *
 * @param open whether the layer takes input. When it is `false` but [present], as in a closing
 *   animation, all input is swallowed, so that a double click cannot submit twice.
 * @param present whether anything is still to be seen. [open] or [present] keeps the layer.
 * @param scrim opacity of the scrim from 0 to 1, read while drawing.
 * @param onBack called for Escape and the system back action. Not called for a back that closes
 *   the software keyboard.
 * @param onClickOutside called for a click on the scrim, or `null` to ignore it.
 * @param takesFocus while `false`, the layer has no keyboard focus, and a mouse button that was
 *   pressed before it opened keeps reporting to where it was pressed. For menus that open on a press.
 * @param coversBottom whether the layer has to reach the bottom of the window. If it cannot be high
 *   enough, it then leaves out the status bar. See [missingHeight].
 * @param content drawn over the scrim, and also the place for the effect that runs the animation.
 */
@Composable
internal fun KuiModalLayer(
    open: Boolean,
    present: Boolean,
    scrim: () -> Float,
    onBack: () -> Unit,
    onClickOutside: (() -> Unit)?,
    takesFocus: Boolean = true,
    coversBottom: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    var hideKeyboard by remember { mutableStateOf<(() -> Unit)?>(null) }
    val clickOutside by rememberUpdatedState(onClickOutside)

    val back = {
        val hide = hideKeyboard
        if (hide != null) hide() else if (open) onBack()
    }

    // On Android a popup takes both from the system. An app may have set its own for the page.
    val direction = LocalLayoutDirection.current
    val density = LocalDensity.current

    val outerBars = LocalKuiModalBars.current
    val pageInsets = WindowInsets.safeDrawing
    val systemBars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val bars = outerBars ?: remember(pageInsets, systemBars) { KuiModalBars(pageInsets, systemBars) }
    val down = if (coversBottom) bars.missing else 0
    val position = remember(down) { WindowOrigin(down) }

    // Always emitted, so that opening does not add a child to the caller's layout.
    Box(if (outerBars == null) Modifier.onGloballyPositioned(bars::placePage) else Modifier) {
        if (open || present) {
            Popup(
                popupPositionProvider = position,
                onDismissRequest = back,
                // Back always goes to the popup, which ignores it when it should. Without this,
                // Android could pass it on and leave the screen. The scrim handles clicks outside.
                properties = PopupProperties(
                    focusable = takesFocus,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = false,
                    clippingEnabled = false,
                ),
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides direction,
                    LocalDensity provides density,
                    LocalKuiModalBars provides bars,
                ) {
                    // On Android a popup gets back before the keyboard does. Back closes the keyboard first.
                    val keyboard = LocalSoftwareKeyboardController.current
                    val keyboardVisible = WindowInsets.ime.getBottom(density) > 0
                    SideEffect { hideKeyboard = if (keyboardVisible && keyboard != null) keyboard::hide else null }

                    val currentBack by rememberUpdatedState(back)
                    val gestures = WindowInsets.systemGestures
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(
                                if (outerBars != null) {
                                    Modifier
                                } else {
                                    Modifier.onGloballyPositioned { bars.placeLayer(it, density, coversBottom) }
                                },
                            )
                            .pointerInput(gestures, direction) {
                                detectEdgeSwipe(
                                    left = { gestures.getLeft(this, direction) },
                                    right = { gestures.getRight(this, direction) },
                                    onSwipe = { currentBack() },
                                )
                            }
                            // A closing layer takes no more input, so a double click cannot submit twice.
                            .onPreviewKeyEvent { !open }
                            .pointerInput(open) {
                                if (open) return@pointerInput
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                    }
                                }
                            },
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) { detectClick { clickOutside?.invoke() } }
                                .drawBehind {
                                    // On iOS the popup ends at the safe area; the scrim does not.
                                    drawRect(
                                        color = ScrimColor,
                                        topLeft = Offset(-size.width, -size.height),
                                        size = size * 3f,
                                        alpha = scrim().coerceIn(0f, 1f),
                                    )
                                },
                        )
                        content()
                        LocalKuiModalOverlay.current?.invoke()
                    }
                }
            }
        }
    }
}

/** How far a modal is open, from 0 to 1. [Run] moves it. */
internal class KuiModalTransition {
    private val animation = Animatable(0f)

    val progress: Float get() = animation.value

    /** Whether anything is to be seen. Changes only at the ends, so reading it is cheap. */
    val present: Boolean by derivedStateOf { animation.value > 0f }

    /** Call it in the content of the [KuiModalLayer]. A duration of 0 goes to the end at once. */
    @Composable
    fun Run(open: Boolean, openMillis: Int, closeMillis: Int, easing: Easing = FastOutSlowInEasing) {
        LaunchedEffect(open, openMillis, closeMillis) {
            val target = if (open) 1f else 0f
            val millis = if (open) openMillis else closeMillis
            if (millis == 0) {
                animation.snapTo(target)
            } else {
                if (open && !present) awaitFirstFrames()
                animation.animateTo(target, tween(millis, easing = easing))
            }
        }
    }
}

@Composable
internal fun rememberKuiModalTransition(): KuiModalTransition = remember { KuiModalTransition() }

/** Setting up a window can hold up its first frames. An animation that counted them would skip its start. */
internal suspend fun awaitFirstFrames() = repeat(2) { withFrameNanos {} }

/** Unlike `detectTapGestures`, ignores a press that moves: a swipe over the scrim is not a click. */
private suspend fun PointerInputScope.detectClick(onClick: () -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        if (change.isConsumed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
        if (change.changedToUp()) {
            change.consume()
            onClick()
            break
        }
    }
}

/**
 * Compose asks Android to keep the back gesture away from popups, and Android grants that for the
 * lowest 200dp of each edge. A swipe there arrives as touch input instead, and is back all the same.
 */
private suspend fun PointerInputScope.detectEdgeSwipe(left: () -> Int, right: () -> Int, onSwipe: () -> Unit) =
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val inward = when {
            down.type != PointerType.Touch -> 0
            down.position.x < left() -> 1
            down.position.x > size.width - right() -> -1
            else -> 0
        }
        while (inward != 0) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (change.isConsumed) break
            if (change.changedToUp()) {
                val moved = change.position - down.position
                if (moved.x * inward > 3 * viewConfiguration.touchSlop && abs(moved.y) < abs(moved.x)) onSwipe()
                break
            }
        }
    }

/** The popup is as large as the window and starts in its corner, wherever it is called, or [down] below it. */
private class WindowOrigin(private val down: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset(0, down)
}
