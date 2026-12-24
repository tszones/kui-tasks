package dev.kui.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEvent
import dev.kui.ui.components.toast.KuiToasterState

val LocalDesktopHost = staticCompositionLocalOf<DesktopHost?> { null }

/**
 * Bridge between the shared Compose UI and desktop-only capabilities.
 * Android passes `null` and keeps its existing behavior.
 */
class DesktopHost(
    val exportBackup: (TaskStore, KuiToasterState) -> Unit = { _, _ -> },
    val exportMarkdown: (TaskStore, KuiToasterState) -> Unit = { _, _ -> },
    val importBackup: (TaskStore, KuiToasterState) -> Unit = { _, _ -> },
) {
    var trayAvailable by mutableStateOf(false)
    var dragging by mutableStateOf(false)
    var quickAddRequest by mutableIntStateOf(0)
    var locateTaskId by mutableStateOf<String?>(null)
    var reminderLoop: (suspend (TaskStore, KuiToasterState) -> Unit)? = null
    var shortcutHandler: ((KeyEvent) -> Boolean)? = null

    private val focusedTextFields = mutableSetOf<Any>()
    val hasTextFocus: Boolean get() = focusedTextFields.isNotEmpty()

    fun updateTextFocus(key: Any, focused: Boolean) {
        if (focused) focusedTextFields += key else focusedTextFields -= key
    }

    fun clearTextFocus(key: Any) {
        focusedTextFields -= key
    }

    fun requestQuickAdd() {
        quickAddRequest += 1
    }

    fun locateTask(id: String) {
        locateTaskId = id
    }
}

/** Tracks focus in app text fields so desktop shortcuts can avoid stealing text editing keys. */
@Composable
internal fun Modifier.trackTextFocus(): Modifier {
    val host = LocalDesktopHost.current ?: return this
    val key = remember(host) { Any() }
    DisposableEffect(host, key) {
        onDispose { host.clearTextFocus(key) }
    }
    return onFocusChanged { host.updateTextFocus(key, it.isFocused) }
}
