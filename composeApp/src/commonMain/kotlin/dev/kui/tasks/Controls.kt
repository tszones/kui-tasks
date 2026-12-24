package dev.kui.tasks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.alertdialog.KuiAlertDialog
import dev.kui.ui.components.icon.*
import dev.kui.ui.components.iconbutton.KuiIconButton
import dev.kui.ui.components.iconbutton.KuiIconButtonVariant
import dev.kui.ui.components.input.KuiInput
import dev.kui.ui.components.scrollarea.KuiScrollArea
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.components.textarea.KuiTextarea
import dev.kui.ui.theme.LocalKuiColors

@Composable
internal fun Action(label: String, icon: ImageVector, onClick: () -> Unit) {
    KuiIconButton(label, onClick, variant = KuiIconButtonVariant.Ghost) { KuiIcon(icon, null) }
}

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier) {
    KuiText(text, modifier, KuiTextVariant.Caption, LocalKuiColors.current.mutedForeground)
}

@Composable
internal fun ScrollingList(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    val scroll = rememberLazyListState()
    KuiScrollArea(vertical = scroll, modifier = modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(bottom = 16.dp), content = content)
    }
}

@Composable
internal fun AddInput(
    placeholder: String,
    primary: Boolean = false,
    multiline: Boolean = false,
    focusTick: Int = 0,
    add: (String) -> Boolean,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    fun submit() {
        if (draft.isBlank()) return
        invalid = !add(draft.trim())
        if (!invalid) draft = ""
    }
    LaunchedEffect(focusTick) {
        if (focusTick > 0) runCatching { focusRequester.requestFocus() }
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (multiline) {
                KuiTextarea(
                    draft, { draft = it; invalid = false },
                    Modifier.weight(1f).trackTextFocus().focusRequester(focusRequester).onPreviewKeyEvent { event ->
                        val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
                        if (!enter) return@onPreviewKeyEvent false
                        if (event.isShiftPressed) {
                            if (event.type == KeyEventType.KeyDown) {
                                draft += "\n"
                                invalid = false
                            }
                            true
                        } else {
                            if (event.type == KeyEventType.KeyDown) submit()
                            true
                        }
                    },
                    placeholder = placeholder, isError = invalid, errorDescription = "请输入标题",
                    minLines = 1, maxLines = 4,
                )
            } else {
                KuiInput(
                    draft, { draft = it; invalid = false },
                    Modifier.weight(1f).trackTextFocus().focusRequester(focusRequester), placeholder = placeholder,
                    isError = invalid, errorDescription = "请输入标题",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), onKeyboardAction = { submit() },
                )
            }
            KuiIconButton(
                "添加", ::submit, enabled = draft.isNotBlank(),
                variant = if (primary) KuiIconButtonVariant.Default else KuiIconButtonVariant.Outline,
            ) { KuiIcon(KuiIcons.Plus, null) }
        }
        if (invalid) KuiText("请输入任务标题", color = LocalKuiColors.current.destructive)
    }
}

@Composable
internal fun DeleteConfirmation(title: String, description: String, cancel: () -> Unit, confirm: () -> Unit) {
    KuiAlertDialog(
        open = true, title = title, description = description, cancelLabel = "取消", confirmLabel = "删除",
        destructive = true, onCancel = cancel, onConfirm = confirm, alertDescription = "确认删除",
    )
}
