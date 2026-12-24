package dev.kui.ui.components.alertdialog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import dev.kui.ui.components.button.KuiButton
import dev.kui.ui.components.button.KuiButtonText
import dev.kui.ui.components.button.KuiButtonVariant
import dev.kui.ui.components.dialog.KuiDialogContent
import dev.kui.ui.components.dialog.KuiDialogDescription
import dev.kui.ui.components.dialog.KuiDialogFooter
import dev.kui.ui.components.dialog.KuiDialogFrame
import dev.kui.ui.components.dialog.KuiDialogHeader
import dev.kui.ui.components.dialog.KuiDialogTitle

/**
 * Asks before something happens that is hard to undo. The page waits until one of the two buttons
 * is pressed.
 *
 * Unlike [dev.kui.ui.components.dialog.KuiDialog], a click beside it does nothing, both buttons are
 * always there, and focus starts on cancel, so that pressing Enter twice does no harm. Escape and
 * the system back action count as cancel.
 *
 * The caller owns [open]: set it to `false` in [onConfirm] and in [onCancel]. Keep calling
 * [KuiAlertDialog] with `open = false` instead of leaving it out, otherwise it disappears without
 * its animation.
 *
 * ```
 * var open by remember { mutableStateOf(false) }
 * KuiAlertDialog(
 *     open = open,
 *     title = "Delete Aurora?",
 *     description = "The project and its 48 files are removed for everyone.",
 *     confirmLabel = "Delete",
 *     onConfirm = { delete(); open = false },
 *     onCancel = { open = false },
 *     destructive = true,
 * )
 * ```
 *
 * Name the action in [confirmLabel], such as "Delete". "OK" and "Yes" only make sense to someone
 * who has read the question.
 *
 * Compose has no role for an alert dialog. Accessibility services read [alertDescription], the
 * title, and the description.
 *
 * @param open whether the dialog is shown.
 * @param title the question.
 * @param confirmLabel label of the button that does it.
 * @param onConfirm called when the user presses it.
 * @param onCancel called for the cancel button, Escape, and back.
 * @param modifier applied to the dialog box. `Modifier.width` replaces the default width.
 * @param description what happens if the user confirms.
 * @param cancelLabel label of the button that leaves everything as it is.
 * @param destructive whether to draw the confirm button as destructive.
 * @param confirmEnabled whether the user can confirm yet, for example after typing a name in
 *   [content].
 * @param loading shows a spinner on the confirm button, which then ignores clicks. Cancel, Escape,
 *   and back still call [onCancel].
 * @param alertDescription read before the title by accessibility services. Pass a localized text.
 * @param loadingDescription read for the confirm button while [loading]. Pass a localized text.
 * @param content shown between the description and the buttons, and scrolls when it is too tall.
 */
@Composable
fun KuiAlertDialog(
    open: Boolean,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    cancelLabel: String = "Cancel",
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    loading: Boolean = false,
    alertDescription: String = "Alert",
    loadingDescription: String = "Loading",
    content: (@Composable () -> Unit)? = null,
) {
    KuiDialogFrame(
        open = open,
        onBack = onCancel,
        onClickOutside = null,
        modifier = modifier,
        prefix = alertDescription,
    ) {
        var contentHasFocus by remember { mutableStateOf(false) }
        KuiDialogHeader {
            KuiDialogTitle(title)
            if (description != null) KuiDialogDescription(description)
        }
        if (content != null) {
            KuiDialogContent(Modifier.onFocusChanged { contentHasFocus = it.hasFocus }) { content() }
        }
        KuiDialogFooter {
            val cancel = remember { FocusRequester() }
            // A field in the content that asked for focus keeps it.
            LaunchedEffect(Unit) { if (!contentHasFocus) cancel.requestFocus() }
            KuiButton(
                onClick = onCancel,
                modifier = Modifier.focusRequester(cancel),
                variant = KuiButtonVariant.Outline,
            ) {
                KuiButtonText(cancelLabel)
            }
            KuiButton(
                onClick = onConfirm,
                variant = if (destructive) KuiButtonVariant.Destructive else KuiButtonVariant.Default,
                enabled = confirmEnabled,
                loading = loading,
                loadingDescription = loadingDescription,
            ) {
                KuiButtonText(confirmLabel)
            }
        }
    }
}
