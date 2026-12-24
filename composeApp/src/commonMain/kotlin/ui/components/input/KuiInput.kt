package dev.kui.ui.components.input

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.ui.graphics.SolidColor
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.kuiKeepsLongPress

/**
 * Single-line text input, controlled through [value] and [onValueChange].
 *
 * ```
 * var email by remember { mutableStateOf("") }
 * KuiInput(value = email, onValueChange = { email = it }, placeholder = "you@example.com")
 * ```
 *
 * [value] is always what the field shows. Update it directly inside [onValueChange]: a change
 * that is not adopted by the next frame is reverted, which is how a caller filters or rejects
 * input. When [value] is replaced from outside, the cursor keeps its place in the unchanged
 * text. If the text lives in an asynchronous store, use the [TextFieldState] overload instead.
 *
 * All other parameters behave as in the [TextFieldState] overload.
 *
 * @param value text to show.
 * @param onValueChange called with the full new text after each user edit, never for changes
 *   made through [value].
 */
@Composable
fun KuiInput(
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
    interactionSource: MutableInteractionSource? = null,
) {
    val controlled = rememberKuiControlledText(value, onValueChange)
    KuiInput(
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
        interactionSource = interactionSource,
    )
}

/**
 * Single-line text input that edits a [TextFieldState].
 *
 * Use this overload to control the cursor and selection, or to keep the text outside
 * composition. Create the state with `rememberTextFieldState()`.
 *
 * Fills the available width and is at least as tall as a Medium button. Colors, radius,
 * spacing, typography, and motion come from [dev.kui.ui.theme.KuiTheme]. A focused field shows
 * [dev.kui.ui.theme.kuiFocusRing]. For passwords use [KuiPasswordInput].
 *
 * A separate label is not linked to the field for accessibility services, so name the field:
 * `Modifier.semantics { contentDescription = "Email" }`. [modifier] is applied to the text
 * field itself, so focus requesters, semantics, and test tags work as expected.
 *
 * @param state text, selection, and undo history.
 * @param modifier applied to the text field.
 * @param enabled when false, the field is dimmed and cannot be focused or edited.
 * @param readOnly when true, the text can be focused, selected, and copied but not edited.
 * @param isError draws the border in [dev.kui.ui.theme.KuiColors.destructive] and marks the field
 *   as invalid for accessibility services.
 * @param errorDescription what accessibility services announce while [isError] is true. It is
 *   not drawn; pass the same localized message you show below the field.
 * @param placeholder shown while the text is empty.
 * @param leadingIcon content before the text.
 * @param trailingIcon content after the text.
 * @param inputTransformation filters or changes user edits before they reach the text, for
 *   example `InputTransformation.maxLengthReject(20)`.
 * @param outputTransformation changes only how the text is displayed.
 * @param keyboardOptions keyboard type, IME action, capitalization, and auto-correct.
 * @param onKeyboardAction runs for the IME action and for Enter on a hardware keyboard. It
 *   replaces the default behavior; call the function it receives to run that as well. The IME
 *   action is `Done` unless [keyboardOptions] sets another one.
 * @param interactionSource pass your own to observe focus and hover.
 */
@Composable
fun KuiInput(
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
    interactionSource: MutableInteractionSource? = null,
) {
    val fallbackSource = remember { MutableInteractionSource() }
    val resolvedSource = interactionSource ?: fallbackSource
    val focused by resolvedSource.collectIsFocusedAsState()

    KuiTextFieldSelectionTheme {
        BasicTextField(
            state = state,
            modifier = modifier
                .then(LocalKuiTextFieldPlace.current)
                .kuiTextFieldIntoView()
                .kuiKeepsLongPress(rightButton = true)
                .kuiTextFieldError(isError, errorDescription),
            enabled = enabled,
            readOnly = readOnly,
            inputTransformation = inputTransformation,
            textStyle = kuiTextFieldTextStyle(),
            keyboardOptions = keyboardOptions.withActionFor(onKeyboardAction),
            onKeyboardAction = onKeyboardAction,
            lineLimits = TextFieldLineLimits.SingleLine,
            interactionSource = resolvedSource,
            cursorBrush = SolidColor(LocalKuiColors.current.foreground),
            outputTransformation = outputTransformation,
            decorator = { innerTextField ->
                KuiTextFieldFrame(
                    isEmpty = state.text.isEmpty(),
                    singleLine = true,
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
