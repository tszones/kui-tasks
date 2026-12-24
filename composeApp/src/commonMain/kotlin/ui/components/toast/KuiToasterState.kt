package dev.kui.ui.components.toast

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import dev.kui.ui.theme.KuiMotion
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Starts fast and comes to rest slowly. */
private val SlideEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** What a [KuiToast] is about. Decides its icon, and whether screen readers interrupt for it. */
enum class KuiToastVariant {
    /** No icon. */
    Default,
    Success,

    /** Read at once by accessibility services. The others wait until the current speech ends. */
    Error,

    /** Stays until it is replaced or dismissed. */
    Loading,
}

/**
 * Button in a toast, such as "Undo".
 *
 * @property label its text.
 * @property onClick called when it is pressed. The toast goes away by itself.
 */
@Immutable
class KuiToastAction(val label: String, val onClick: () -> Unit)

/** One message in a [KuiToaster]. Keep it to replace or dismiss it later. */
@Stable
class KuiToast internal constructor(content: ToastContent) {
    internal var content by mutableStateOf(content)

    /** How much of it is there, from 0 to 1. It enters and leaves with this, and the others make room. */
    internal var presence by mutableFloatStateOf(0f)
    internal var leaving by mutableStateOf(false)
    internal var focused = false

    /** Where a finger moved it. */
    internal var swipe by mutableStateOf(Offset.Zero)
    internal var swipedAway by mutableStateOf(false)
    internal var swipeJob: Job? = null

    /** Height of its content in pixels, once it was measured. */
    internal var height by mutableIntStateOf(0)
}

@Immutable
internal class ToastContent(
    val title: String,
    val description: String?,
    val variant: KuiToastVariant,
    val action: KuiToastAction?,
    val durationMillis: Int?,
) {
    /** Four seconds, longer for a long text, and ten when there is a button to reach. */
    val duration: Int
        get() = durationMillis ?: when {
            variant == KuiToastVariant.Loading -> Int.MAX_VALUE
            else -> maxOf(if (action != null) 10_000 else 4_000, 60 * (title.length + (description?.length ?: 0)))
        }
}

/**
 * Shows toasts in a [KuiToaster].
 *
 * Inside the app it is [LocalKuiToaster]. To show toasts from other code, such as a view model,
 * create one instance there or in your dependency injection and pass it to [KuiToaster]. It can be
 * called from any thread, also before there is a [KuiToaster]; the toasts then wait for it.
 */
@Stable
class KuiToasterState {
    /** The newest one is first. */
    internal val toasts = mutableStateListOf<KuiToast>()

    /**
     * Shows a message.
     *
     * @param title the message, a few words.
     * @param description a second line with more detail.
     * @param variant its icon and urgency.
     * @param action a button in the toast, such as "Undo".
     * @param durationMillis how long it stays. By default 4 seconds, 10 with an [action], and longer
     *   for a long text. `Int.MAX_VALUE` keeps it until it is dismissed. The time stands still while
     *   a pointer, a finger, or the focus is on the toasts, and while the app is in the background.
     * @param replace a toast that becomes this one, where it is. If it is gone, this is a new one.
     * @return the toast, to replace or [dismiss] it later.
     */
    fun show(
        title: String,
        description: String? = null,
        variant: KuiToastVariant = KuiToastVariant.Default,
        action: KuiToastAction? = null,
        durationMillis: Int? = null,
        replace: KuiToast? = null,
    ): KuiToast {
        val content = ToastContent(title, description, variant, action, durationMillis)
        if (replace != null && !replace.leaving && replace in toasts) {
            replace.content = content
            return replace
        }
        return KuiToast(content).also { toasts.add(0, it) }
    }

    /** [show] with a check mark. */
    fun success(
        title: String,
        description: String? = null,
        action: KuiToastAction? = null,
        durationMillis: Int? = null,
        replace: KuiToast? = null,
    ): KuiToast = show(title, description, KuiToastVariant.Success, action, durationMillis, replace)

    /** [show] for something that went wrong. Say in [description] or [action] what to do about it. */
    fun error(
        title: String,
        description: String? = null,
        action: KuiToastAction? = null,
        durationMillis: Int? = null,
        replace: KuiToast? = null,
    ): KuiToast = show(title, description, KuiToastVariant.Error, action, durationMillis, replace)

    /** [show] with a spinner. It stays until you replace or [dismiss] it. */
    fun loading(
        title: String,
        description: String? = null,
        action: KuiToastAction? = null,
        replace: KuiToast? = null,
    ): KuiToast = show(title, description, KuiToastVariant.Loading, action, replace = replace)

    /**
     * Shows [loading] while [block] runs, and then the same toast with [success] or [error].
     *
     * What [block] throws is thrown again. When the coroutine is cancelled, the toast goes away.
     *
     * ```
     * val file = toaster.track("Uploading", success = { "Uploaded ${it.name}" }, error = { "Could not upload" }) {
     *     upload()
     * }
     * ```
     */
    suspend fun <T> track(
        loading: String,
        success: (T) -> String,
        error: (Throwable) -> String,
        block: suspend () -> T,
    ): T {
        val toast = loading(loading)
        val result = try {
            block()
        } catch (cancelled: CancellationException) {
            dismiss(toast)
            throw cancelled
        } catch (failure: Throwable) {
            error(error(failure), replace = toast)
            throw failure
        }
        success(success(result), replace = toast)
        return result
    }

    /** Takes a toast away. Does nothing when it is already gone. */
    fun dismiss(toast: KuiToast) {
        toast.leaving = true
    }

    /** Takes all toasts away. */
    fun dismissAll() = toasts.toList().forEach(::dismiss)

    // What the stack looks like. It is here and not in the composition, because a dialog draws a
    // second copy of the stack over its scrim, which has to look the same.

    /** From 0, a pile, to 1, a list. */
    internal var expansion by mutableFloatStateOf(0f)
    internal var hovered by mutableStateOf(false)
    internal var focused by mutableStateOf(false)
    internal var touched by mutableStateOf(false)
    internal val expanded: Boolean get() = hovered || focused || touched

    /** Goes to the first button in the stack. */
    internal val focus = FocusRequester()

    /** The places the stack is drawn in, the topmost last. Only that one can be used and is read. */
    internal val layers = mutableStateListOf<Any>()

    /** Height in pixels, from the bottom of the window, of things that toasts should not cover. */
    internal val covered = mutableStateMapOf<Any, Int>()

    private var scope: CoroutineScope? = null
    internal var motion = KuiMotion.Default

    internal fun attach(scope: CoroutineScope, motion: KuiMotion) {
        this.scope = scope
        this.motion = motion
    }

    internal suspend fun enter(toast: KuiToast) = change(toast.presence, 1f, 2 * motion.baseMillis) { toast.presence = it }

    internal suspend fun leave(toast: KuiToast) {
        change(toast.presence, 0f, 2 * motion.fastMillis) { toast.presence = it }
        toasts.remove(toast)
        if (toasts.isEmpty()) {
            // Nothing is left that could report that the pointer went away.
            hovered = false
            focused = false
            touched = false
        }
    }

    internal suspend fun expand(expanded: Boolean) =
        change(expansion, if (expanded) 1f else 0f, 2 * motion.fastMillis) { expansion = it }

    /** Lets go of a swiped toast: back to its place, or on in the direction of [target]. */
    internal fun release(toast: KuiToast, target: Offset, away: Boolean) {
        toast.swipedAway = away
        if (away) dismiss(toast)
        val from = toast.swipe
        val millis = if (away) 2 * motion.fastMillis else 2 * motion.baseMillis
        toast.swipeJob = scope?.launch {
            if (millis > 0) {
                animate(
                    typeConverter = Offset.VectorConverter,
                    initialValue = from,
                    targetValue = target,
                    animationSpec = tween(millis, easing = SlideEasing),
                ) { value, _ -> toast.swipe = value }
            }
            toast.swipe = target
        }
    }

    private suspend fun change(from: Float, to: Float, millis: Int, set: (Float) -> Unit) {
        if (millis > 0 && from != to) {
            animate(from, to, animationSpec = tween(millis, easing = SlideEasing)) { value, _ -> set(value) }
        }
        set(to)
    }
}

/** The toasts of one composition, the front one first. A thread may add others before they are laid out. */
@Immutable
internal class ToastPile(private val state: KuiToasterState, val toasts: List<KuiToast>) {

    /** Position from the front: 0 is the front, and it changes smoothly while others enter and leave. */
    fun order(index: Int): Float {
        var order = 0f
        for (i in 0 until index) order += toasts[i].presence
        return order
    }

    /** In a pile, a toast is as high as the front one, so that a high one does not stick out behind it. */
    fun shownHeight(index: Int): Int {
        val own = toasts[index].height.toFloat()
        var front = own
        for (i in index - 1 downTo 0) front += (toasts[i].height - front) * toasts[i].presence
        return (front + (own - front) * state.expansion).toInt()
    }
}

/** Remembers a [KuiToasterState] for one [KuiToaster]. */
@Composable
fun rememberKuiToasterState(): KuiToasterState = remember { KuiToasterState() }
