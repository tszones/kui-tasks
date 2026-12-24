package dev.kui.ui.components.input

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.kuiKeepsLongPress

/**
 * Password input, controlled through [value] and [onValueChange].
 *
 * ```
 * var password by remember { mutableStateOf("") }
 * KuiPasswordInput(value = password, onValueChange = { password = it })
 * ```
 *
 * [value] follows the same rules as in [KuiInput]; it holds the real text, not the mask. All
 * other parameters behave as in the [TextFieldState] overload.
 *
 * @param value real password text.
 * @param onValueChange called with the full new text after each user edit.
 */
@Composable
fun KuiPasswordInput(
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
    textObfuscationMode: TextObfuscationMode = TextObfuscationMode.System,
    keyboardOptions: KeyboardOptions = KuiPasswordKeyboardOptions,
    onKeyboardAction: KeyboardActionHandler? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val controlled = rememberKuiControlledText(value, onValueChange)
    KuiPasswordInput(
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
        textObfuscationMode = textObfuscationMode,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = controlled.reportingBefore(onKeyboardAction),
        interactionSource = interactionSource,
    )
}

/**
 * Password input that edits a [TextFieldState]. Looks like [KuiInput] and masks its text.
 *
 * Built on Foundation [BasicSecureTextField]: copy, cut, and drag are disabled, and
 * accessibility services and password managers see a password field.
 *
 * `rememberTextFieldState()` writes its text to saved instance state. To keep a password out of
 * it, use `remember { TextFieldState() }` or the `value` overload.
 *
 * Parameters not listed here behave as in [KuiInput].
 *
 * @param state real password text, selection, and undo history.
 * @param textObfuscationMode how the text is masked. `System` follows the platform setting for
 *   briefly showing the last typed character, `Hidden` never shows it, and `Visible` shows the
 *   whole text, for example behind a "show password" toggle in [trailingIcon].
 * @param keyboardOptions defaults to a password keyboard without auto-correct. When you replace
 *   it, start from [KuiPasswordKeyboardOptions] and use its `copy`.
 */
@Composable
fun KuiPasswordInput(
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
    textObfuscationMode: TextObfuscationMode = TextObfuscationMode.System,
    keyboardOptions: KeyboardOptions = KuiPasswordKeyboardOptions,
    onKeyboardAction: KeyboardActionHandler? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val fallbackSource = remember { MutableInteractionSource() }
    val resolvedSource = interactionSource ?: fallbackSource
    val focused by resolvedSource.collectIsFocusedAsState()

    KuiTextFieldSelectionTheme {
        BasicSecureTextField(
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
            interactionSource = resolvedSource,
            cursorBrush = SolidColor(LocalKuiColors.current.foreground),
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
            textObfuscationMode = textObfuscationMode,
        )
    }
}

/**
 * For Compose before 1.12, where this mode has another name. Newer versions have `System`
 * themselves, and then it is the one used.
 */
@Suppress("EXTENSION_SHADOWED_BY_MEMBER")
private val TextObfuscationMode.Companion.System: TextObfuscationMode
    get() = RevealLastTyped

/** Password keyboard without auto-correct. Default for [KuiPasswordInput]. */
val KuiPasswordKeyboardOptions: KeyboardOptions = KeyboardOptions(
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Password,
)
