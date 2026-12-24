package dev.kui.ui.components.pickerfield

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.drawer.KuiDrawer
import dev.kui.ui.components.drawer.KuiDrawerContent
import dev.kui.ui.components.drawer.KuiDrawerHeader
import dev.kui.ui.components.drawer.KuiDrawerTitle
import dev.kui.ui.components.input.KuiInput
import dev.kui.ui.components.input.LocalKuiTextFieldGroup
import dev.kui.ui.components.input.LocalKuiTextFieldPlace
import dev.kui.ui.components.modal.KuiModalLabels
import dev.kui.ui.components.modal.kuiModalPane
import dev.kui.ui.components.overlay.KuiAlign
import dev.kui.ui.components.overlay.KuiAnchor
import dev.kui.ui.components.overlay.KuiAnchored
import dev.kui.ui.components.overlay.KuiFloatingCard
import dev.kui.ui.components.overlay.KuiFloatingLayer
import dev.kui.ui.components.overlay.KuiSide
import dev.kui.ui.components.overlay.kuiAnchor
import dev.kui.ui.components.overlay.kuiOpens
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiControlSizes
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.collectIsFocusVisibleAsState
import dev.kui.ui.theme.kuiFocusRing

/** Below this width of the window, a drawer opens at the bottom, where a thumb reaches it. */
internal val KuiPickerWideWindow = 600.dp

/**
 * How a value is written and read, and the words around it.
 *
 * @param hint how to write a value, for example MM/DD/YYYY.
 * @param title the name of what opens.
 * @param open what the button in the field does.
 * @param invalid the error for a text that is no value, [unavailable] for a value that cannot be chosen.
 * @param read the value of a text, or `null`. While someone is still typing it is not finished, and
 *   must not guess what is missing.
 */
internal class KuiPickerFormat<T>(
    val hint: String,
    val title: String,
    val open: String,
    val invalid: String,
    val unavailable: String,
    val write: (T) -> String,
    val read: (text: String, finished: Boolean) -> T?,
    val isEnabled: (T) -> Boolean,
    val keyboard: KeyboardType = KeyboardType.Number,
)

/**
 * What date and time pickers share: a text field to type in, with a button that opens something to
 * choose from. That is a card next to the field, or a drawer in a narrow window.
 *
 * A finger opens it from anywhere in the field, because the keyboard would cover most of a phone.
 * There, what opens has a field to type in as well.
 *
 * The value is `null` while the text cannot be read. The text stays, with an error once the focus
 * leaves, unless the caller keeps another value: then the field shows that one again.
 *
 * @param panelWidth the width of [panel] in a card. In a drawer it has the whole width.
 * @param panel what to choose from.
 */
@Composable
internal fun <T : Any> KuiPickerField(
    value: T?,
    onValueChange: (T?) -> Unit,
    format: KuiPickerFormat<T>,
    modifier: Modifier,
    enabled: Boolean,
    isError: Boolean,
    errorDescription: String,
    onErrorChange: (String?) -> Unit,
    panelWidth: Dp,
    icon: @Composable () -> Unit,
    panel: @Composable (KuiPickerPanel<T>) -> Unit,
) {
    val text = rememberTextFieldState(value?.let(format.write).orEmpty())
    val typed = remember(text) { TypedValue(text, value) }
    val currentValue by rememberUpdatedState(value)
    val currentOnErrorChange by rememberUpdatedState(onErrorChange)
    SideEffect {
        typed.format = format
        typed.onValueChange = onValueChange
        typed.accept(value)
    }
    LaunchedEffect(typed) { snapshotFlow { text.text.toString() }.collect(typed::onText) }
    LaunchedEffect(typed, typed.focused, typed.shared, value) {
        // The caller has had a frame to take the value over.
        withFrameNanos { }
        if (!typed.focused && currentValue != typed.shared) typed.write(currentValue)
    }

    // An error is for someone who is done, not for the first digit.
    val problem = if (typed.focused || value != null || text.text.isBlank()) {
        null
    } else if (format.read(text.text.toString(), true) == null) {
        format.invalid
    } else {
        format.unavailable
    }
    LaunchedEffect(problem) { currentOnErrorChange(problem) }

    var open by rememberSaveable { mutableStateOf(false) }
    var byTouch by rememberSaveable { mutableStateOf(false) }
    var byKeyboard by remember { mutableStateOf(false) }
    fun openBy(touch: Boolean = false, keyboard: Boolean = false) {
        byTouch = touch
        byKeyboard = keyboard
        open = true
    }

    @Composable
    fun Field(modifier: Modifier, trailing: (@Composable () -> Unit)?) {
        KuiInput(
            state = text,
            modifier = modifier.onFocusChanged {
                if (typed.focused && !it.isFocused) typed.finish()
                typed.focused = it.isFocused
            },
            enabled = enabled,
            isError = isError || problem != null,
            errorDescription = if (isError || problem == null) errorDescription else problem,
            placeholder = format.hint,
            trailingIcon = trailing,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = format.keyboard),
            onKeyboardAction = {
                typed.finish()
                if (typed.shared != null) open = false
            },
        )
    }

    val anchor = remember { KuiAnchor() }
    val pick = { picked: T, closes: Boolean ->
        typed.share(picked)
        typed.write(picked)
        if (closes) open = false
    }
    Field(
        modifier = modifier
            .kuiAnchor(anchor)
            .onPreviewKeyEvent {
                val opens = enabled && it.key == Key.DirectionDown && it.isAltPressed
                if (opens && it.type == KeyEventType.KeyDown) openBy(keyboard = true)
                opens
            }
            .opensByTouch(enabled) { openBy(touch = true) },
    ) {
        PickerButton(format.open, enabled, open, onOpen = { openBy(keyboard = it) }, onClose = { open = false }, icon)

        // Layers count as children of the layout they are called in, so they are here, not next to the field.
        val spacing = LocalKuiSpacing.current
        val isWide = kuiWindowWidth() >= KuiPickerWideWindow
        val isOpen = open && enabled

        @Composable
        fun Body() {
            if (byTouch) {
                // Out here it is a field of its own, also when the picker is in an input group.
                CompositionLocalProvider(
                    LocalKuiTextFieldGroup provides null,
                    LocalKuiTextFieldPlace provides Modifier.fillMaxWidth(),
                ) { Field(Modifier.semantics { contentDescription = format.title }, trailing = null) }
            }
            panel(KuiPickerPanel(byKeyboard, isWide, pick) { open = false })
        }
        KuiFloatingLayer(open = isOpen && isWide, onClose = { open = false }) { progress ->
            KuiAnchored(anchor, KuiSide.Bottom, KuiAlign.Start, progress) {
                val labels = remember { KuiModalLabels() }
                labels.title = format.title
                KuiFloatingCard(
                    onDismiss = { open = false },
                    modifier = Modifier.width(panelWidth + spacing.md * 2).kuiModalPane(labels),
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.md),
                    ) { Body() }
                }
            }
        }
        KuiDrawer(open = isOpen && !isWide, onDismissRequest = { open = false }) {
            KuiDrawerHeader { KuiDrawerTitle(format.title) }
            KuiDrawerContent {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(spacing.lg)) { Body() }
            }
        }
    }
}

/**
 * What a panel knows about the field.
 *
 * @param byKeyboard whether it was opened with the keyboard, so that the focus should be seen.
 * @param isWide whether it is a card, not a drawer.
 * @param pick takes a value over, and closes the panel when nothing else is left to choose.
 */
internal class KuiPickerPanel<T>(
    val byKeyboard: Boolean,
    val isWide: Boolean,
    val pick: (value: T, closes: Boolean) -> Unit,
    val close: () -> Unit,
)

/** The width of the window, or of the part that the app has of the screen. */
@Composable
internal fun kuiWindowWidth(): Dp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }

/** What has been typed, and the value that the caller knows. */
private class TypedValue<T : Any>(private val text: TextFieldState, value: T?) {
    lateinit var format: KuiPickerFormat<T>
    var onValueChange: (T?) -> Unit = {}
    var focused by mutableStateOf(false)

    /** The last value both sides know about: reported to the caller, or received from it. */
    var shared: T? by mutableStateOf(value)
        private set

    /** The value the caller passed last, which can be another one when it did not take over the shared one. */
    private var received = value

    /** The text that was read or written last, so that only what someone typed is read. */
    private var known = text.text.toString()

    /** The text that the field has written itself. */
    private var written = known

    fun write(value: T?) {
        shared = value
        written = value?.let(format.write).orEmpty()
        known = written
        if (text.text.toString() != written) text.setTextAndPlaceCursorAtEnd(written)
    }

    /** A value from outside replaces what is being typed, but only when it is another one. */
    fun accept(value: T?) {
        if (value == received) return
        received = value
        if (value != shared) write(value)
    }

    fun share(value: T?) {
        if (value == shared) return
        shared = value
        onValueChange(value)
    }

    fun onText(typed: String) {
        if (typed == known) return
        known = typed
        val value = format.read(typed, false)?.takeIf(format.isEnabled)
        share(value)
        // The keyboard for numbers of some phones has nothing to put between them.
        if (value != null && typed.all(Char::isDigit)) write(value)
    }

    fun finish() {
        val typed = text.text.toString()
        // Read again, a year with two digits could become another one.
        if (typed == written) return
        val value = format.read(typed, true)?.takeIf(format.isEnabled)
        share(value)
        if (value != null) write(value)
    }
}

@Composable
private fun PickerButton(
    name: String,
    enabled: Boolean,
    open: Boolean,
    onOpen: (keyboard: Boolean) -> Unit,
    onClose: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val colors = LocalKuiColors.current
    val radius = LocalKuiRadius.current.sm
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focusVisible by source.collectIsFocusVisibleAsState()
    Box(
        modifier = Modifier
            // The icon stays as far from the edge as in other fields.
            .offset(x = (ButtonSize - LocalKuiControlSizes.current.icon) / 2)
            .size(ButtonSize)
            .kuiFocusRing(visible = focusVisible, color = colors.ring, cornerRadius = radius)
            .background(if (hovered && enabled) colors.accent else Color.Transparent, RoundedCornerShape(radius))
            .kuiOpens(open) { if (it) onOpen(false) else onClose() }
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) { onOpen(focusVisible) }
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { icon() }
}

/** A tap anywhere opens the picker and does not reach the field, which would show the keyboard. */
private fun Modifier.opensByTouch(enabled: Boolean, onOpen: () -> Unit): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.type != PointerType.Touch) return@awaitEachGesture
        down.consume()
        // Becomes null when a list begins to scroll.
        val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
        up.consume()
        onOpen()
    }
}

private val ButtonSize = 28.dp
