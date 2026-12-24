package dev.kui.ui.components.textarea

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import dev.kui.ui.components.input.KuiTextFieldFrame
import dev.kui.ui.components.input.KuiTextFieldSelectionTheme
import dev.kui.ui.components.input.kuiTextFieldError
import dev.kui.ui.components.input.kuiTextFieldIntoView
import dev.kui.ui.components.input.kuiTextFieldTextStyle
import dev.kui.ui.components.input.rememberKuiControlledText
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.kuiKeepsLongPress

/**
 * Multi-line text input, controlled through [value] and [onValueChange].
 *
 * ```
 * var notes by remember { mutableStateOf("") }
 * KuiTextarea(value = notes, onValueChange = { notes = it }, placeholder = "Notes")
 * ```
 *
 * [value] follows the same rules as in [dev.kui.ui.components.input.KuiInput]: update it directly
 * inside [onValueChange]; a change that is not adopted by the next frame is reverted. All other
 * parameters behave as in the [TextFieldState] overload.
 *
 * @param value text to show.
 * @param onValueChange called with the full new text after each user edit, never for changes
 *   made through [value].
 */
@Composable
fun KuiTextarea(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    errorDescription: String = "Invalid input",
    placeholder: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    minLines: Int = 3,
    maxLines: Int = Int.MAX_VALUE,
    interactionSource: MutableInteractionSource? = null,
) {
    val controlled = rememberKuiControlledText(value, onValueChange)
    KuiTextarea(
        state = controlled.state,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        isError = isError,
        errorDescription = errorDescription,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        inputTransformation = inputTransformation,
        outputTransformation = outputTransformation,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = controlled.reportingBefore(onKeyboardAction),
        minLines = minLines,
        maxLines = maxLines,
        interactionSource = interactionSource,
    )
}

/**
 * Multi-line text input that edits a [TextFieldState].
 *
 * Shares its look, states, and parameters with [dev.kui.ui.components.input.KuiInput]. The height
 * starts at [minLines], grows with the text up to [maxLines], then scrolls.
 *
 * Tab and Shift+Tab move focus instead of inserting a tab character, so keyboard users are
 * never trapped in the field. Enter inserts a line break.
 *
 * Parameters not listed here behave as in [dev.kui.ui.components.input.KuiInput].
 *
 * @param state text, selection, and undo history.
 * @param onKeyboardAction runs for an IME action set through [keyboardOptions], such as Send.
 * @param minLines smallest visible height, in lines.
 * @param maxLines largest visible height, in lines.
 */
@Composable
fun KuiTextarea(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    errorDescription: String = "Invalid input",
    placeholder: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    minLines: Int = 3,
    maxLines: Int = Int.MAX_VALUE,
    interactionSource: MutableInteractionSource? = null,
) {
    val fallbackSource = remember { MutableInteractionSource() }
    val resolvedSource = interactionSource ?: fallbackSource
    val focused by resolvedSource.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current

    KuiTextFieldSelectionTheme {
        BasicTextField(
            state = state,
            modifier = modifier
                .fillMaxWidth()
                .kuiTextFieldIntoView()
                .kuiKeepsLongPress(rightButton = true)
                .kuiTextFieldError(isError, errorDescription)
                .onPreviewKeyEvent { event ->
                    val plainTab = event.key == Key.Tab &&
                        !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
                    if (plainTab && event.type == KeyEventType.KeyDown) {
                        focusManager.moveFocus(
                            if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next,
                        )
                    }
                    plainTab
                },
            enabled = enabled,
            readOnly = readOnly,
            inputTransformation = inputTransformation,
            textStyle = kuiTextFieldTextStyle(),
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = TextFieldLineLimits.MultiLine(
                minHeightInLines = minLines,
                maxHeightInLines = maxLines,
            ),
            interactionSource = resolvedSource,
            cursorBrush = SolidColor(LocalKuiColors.current.foreground),
            outputTransformation = outputTransformation,
            decorator = { innerTextField ->
                KuiTextFieldFrame(
                    isEmpty = state.text.isEmpty(),
                    singleLine = false,
                    enabled = enabled,
                    isError = isError,
                    focused = focused,
                    placeholder = placeholder,
                    leadingIcon = leadingIcon,
                    trailingIcon = trailingIcon,
                    innerTextField = innerTextField,
                )
            },
        )
    }
}
