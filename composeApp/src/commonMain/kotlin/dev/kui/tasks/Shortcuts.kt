package dev.kui.tasks

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.dialog.*
import dev.kui.ui.components.separator.KuiSeparator
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.theme.LocalKuiColors

internal enum class ShortcutAction {
    QuickAdd,
    Search,
    Today,
    Upcoming,
    Calendar,
    Lists,
    SearchPage,
    Close,
    CompleteDetail,
    Undo,
    Help,
    Maximize,
    Quit,
}

internal data class ShortcutEntry(val keys: String, val description: String)

internal val desktopShortcutHelp = listOf(
    ShortcutEntry("Ctrl+N", "快速添加任务"),
    ShortcutEntry("Ctrl+F", "搜索任务"),
    ShortcutEntry("Ctrl+1", "切换到今天"),
    ShortcutEntry("Ctrl+2", "切换到最近 7 天"),
    ShortcutEntry("Ctrl+3", "切换到日历"),
    ShortcutEntry("Ctrl+4", "切换到清单"),
    ShortcutEntry("Ctrl+5", "切换到搜索"),
    ShortcutEntry("Esc", "关闭弹层或清空搜索"),
    ShortcutEntry("Enter", "快速添加时添加任务"),
    ShortcutEntry("Shift+Enter", "快速添加时换行"),
    ShortcutEntry("Ctrl+Enter", "任务详情中完成或取消完成"),
    ShortcutEntry("Ctrl+Z", "撤销上一步完成或删除"),
    ShortcutEntry("F1", "打开快捷键列表"),
    ShortcutEntry("F11", "最大化或还原窗口"),
    ShortcutEntry("Ctrl+Q", "退出应用"),
)

internal fun shortcutAction(
    key: Key,
    ctrl: Boolean,
    meta: Boolean,
    shift: Boolean,
    alt: Boolean,
): ShortcutAction? {
    if (key == Key.Escape) return ShortcutAction.Close
    if (key == Key.F11) return ShortcutAction.Maximize
    if (key == Key.F1) return ShortcutAction.Help
    if (alt) return null
    if (!(ctrl || meta)) return null
    return when (key) {
        Key.N -> ShortcutAction.QuickAdd
        Key.F -> ShortcutAction.Search
        Key.One, Key.NumPad1 -> ShortcutAction.Today
        Key.Two, Key.NumPad2 -> ShortcutAction.Upcoming
        Key.Three, Key.NumPad3 -> ShortcutAction.Calendar
        Key.Four, Key.NumPad4 -> ShortcutAction.Lists
        Key.Five, Key.NumPad5 -> ShortcutAction.SearchPage
        Key.Enter, Key.NumPadEnter -> ShortcutAction.CompleteDetail
        Key.Z -> if (shift) null else ShortcutAction.Undo
        Key.Q -> ShortcutAction.Quit
        else -> null
    }
}

@Composable
internal fun ShortcutsDialog(close: () -> Unit) {
    KuiDialog(true, close) {
        KuiDialogHeader {
            KuiDialogTitle("快捷键")
            KuiDialogDescription("桌面窗口获得焦点时生效；在输入框中 Ctrl+F、Ctrl+N 仍可使用，文字编辑快捷键不会被抢占。")
        }
        KuiDialogContent {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((index, entry) in desktopShortcutHelp.withIndex()) {
                    if (index > 0) KuiSeparator()
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KuiText(entry.keys, Modifier.widthIn(min = 96.dp), variant = KuiTextVariant.Label)
                        KuiText(entry.description, Modifier.weight(1f), color = LocalKuiColors.current.mutedForeground)
                    }
                }
            }
        }
        KuiDialogFooter {
            dev.kui.ui.components.button.KuiButton(close) { dev.kui.ui.components.button.KuiButtonText("关闭") }
        }
    }
}
