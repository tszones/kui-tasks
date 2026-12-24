package dev.kui.tasks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.button.*
import dev.kui.ui.components.icon.*
import dev.kui.ui.components.input.KuiInput
import dev.kui.ui.components.select.KuiSelect
import dev.kui.ui.components.separator.KuiSeparator
import dev.kui.ui.components.switch.KuiSwitch
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.toast.LocalKuiToaster
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.theme.*
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.*

/** All store access, including the merge after a suspended HTTP call, stays on the UI dispatcher. */
internal class SyncController(private val store: TaskStore, private val client: SyncClient, private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var pending: Job? = null
    private var active: Job? = null
    private var observed: AppState? = null

    fun changed(state: AppState) {
        val previous = observed
        observed = state
        if (state.syncKey == null) return
        if (state.syncKey != previous?.syncKey) {
            sync()
        } else if (state.lists != previous.lists || state.tasks != previous.tasks) {
            schedule()
        }
    }

    private fun schedule() {
        pending?.cancel()
        pending = scope.launch {
            delay(2500)
            active?.join()
            pending = null
            sync()
        }
    }

    fun sync(create: Boolean = false) {
        if (busy) return
        pending?.cancel()
        busy = true
        error = null
        active = scope.launch {
            try {
                if (create) store.setSyncKey(client.createAccount().syncKey)
                val sent = store.state.value
                if (sent.syncKey == null) return@launch
                observed = sent
                store.sync(client)
                val merged = store.state.value
                // Ignore the server echo. SyncMerge marks local edits made in flight after the cursor.
                observed = merged
                if (merged.lists.any { it.updatedAt > merged.lastSyncAt && it !in sent.lists } ||
                    merged.tasks.any { it.updatedAt > merged.lastSyncAt && it !in sent.tasks }) {
                    schedule()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = when ((failure as? ResponseException)?.response?.status?.value) {
                    401, 403 -> "同步码无效，请核对后重新绑定。"
                    else -> "同步失败，请检查网络或同步码后重试。本地数据已保留。"
                }
            } finally {
                busy = false
            }
        }
    }
}

@Composable
internal fun rememberSync(store: TaskStore, state: AppState): SyncController {
    val client = remember { KtorSyncClient() }
    DisposableEffect(client) { onDispose { client.close() } }
    val scope = rememberCoroutineScope()
    val sync = remember(store) { SyncController(store, client, scope) }
    LaunchedEffect(sync, state.syncKey, state.lists, state.tasks) { sync.changed(state) }
    return sync
}

@Composable
internal fun Settings(
    state: AppState, store: TaskStore, sync: SyncController,
    desktop: DesktopHost? = null, onShowShortcuts: (() -> Unit)? = null,
) {
    val uri = LocalUriHandler.current
    val toaster = LocalKuiToaster.current
    var key by remember { mutableStateOf("") }
    val spacing = LocalKuiSpacing.current
    ScrollingList {
        item {
            FormSection("外观", "选择适合此刻的明暗。") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    for ((value, label) in listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色")) {
                        KuiButton({ store.setTheme(value, state.themeAccent) }, Modifier.weight(1f),
                            variant = if (state.themeMode == value) KuiButtonVariant.Default else KuiButtonVariant.Outline) {
                            KuiButtonText(label)
                        }
                    }
                }
            }
            Spacer(Modifier.height(spacing.xl))
        }
        if (desktop != null) {
            item {
                FormSection("桌面", "快捷操作、提醒与本地备份。") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            KuiText("关闭窗口时最小化到托盘", variant = KuiTextVariant.Label)
                            Hint(
                                if (desktop.trayAvailable) "点击关闭按钮会隐藏到系统托盘；Ctrl+Q 或托盘菜单可退出。"
                                else "当前环境没有可用的系统托盘，关闭窗口会直接退出。",
                            )
                        }
                        KuiSwitch(
                            checked = state.closeToTray,
                            onCheckedChange = { store.setCloseToTray(it) },
                            enabled = desktop.trayAvailable,
                        )
                    }
                    Hint("桌面提醒已启用 · 到点发送系统通知，完成后不再提醒")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        KuiButton({ desktop.exportBackup(store, toaster) }, variant = KuiButtonVariant.Outline) {
                            KuiButtonText("导出 JSON 备份")
                        }
                        KuiButton({ desktop.exportMarkdown(store, toaster) }, variant = KuiButtonVariant.Outline) {
                            KuiButtonText("导出 Markdown")
                        }
                        KuiButton({ desktop.importBackup(store, toaster) }, variant = KuiButtonVariant.Outline) {
                            KuiButtonText("导入 JSON")
                        }
                    }
                    Hint("JSON 备份包含全部任务、清单和同步设置，请妥善保管。导入按更新时间合并，不覆盖本地较新的任务。也可以把 .json、.md、.txt 文件或文本拖到窗口导入。")
                    KuiSeparator(Modifier.padding(vertical = 4.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            KuiText("快捷键", variant = KuiTextVariant.Label)
                            Hint("按 F1 可随时打开快捷键列表")
                        }
                        KuiButton(
                            { onShowShortcuts?.invoke() },
                            enabled = onShowShortcuts != null,
                            variant = KuiButtonVariant.Ghost,
                        ) {
                            KuiButtonText("查看快捷键")
                        }
                    }
                }
                Spacer(Modifier.height(spacing.xl))
            }
        }
        item {
            FormSection("多设备同步", "任务始终保存在本机，离线也能使用。") {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    KuiText(if (state.syncKey == null) "尚未连接其他设备" else "当前同步码", variant = KuiTextVariant.Label)
                    if (state.syncKey != null) SelectionContainer { KuiText(state.syncKey) }
                    Hint("在另一台设备输入相同的同步码，即可合并任务。请妥善保管同步码。")
                }
                if (state.syncKey == null) {
                    KuiButton({ sync.sync(create = true) }, loading = sync.busy, loadingDescription = "创建中") {
                        KuiButtonText("为这台设备创建同步码")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KuiButton({ sync.sync() }, loading = sync.busy, loadingDescription = "同步中") { KuiButtonText("立即同步") }
                        if (state.lastSyncAt > 0) Hint("已同步 ${state.lastSyncAt.hhmm()}")
                    }
                    Hint("更换同步码会将本地任务与新账号合并。")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    KuiInput(key, { key = it }, Modifier.weight(1f).trackTextFocus(), placeholder = "已有同步码？在此输入")
                    KuiButton({ store.setSyncKey(key); key = "" }, enabled = !sync.busy && key.isNotBlank() && key.trim() != state.syncKey,
                        variant = KuiButtonVariant.Outline) { KuiButtonText("连接") }
                }
                sync.error?.let { KuiText(it, color = LocalKuiColors.current.destructive) }
            }
        }
        item {
            Spacer(Modifier.height(spacing.xl))
            KuiText("关于", variant = KuiTextVariant.Title)
            KuiText("Kui Tasks 0.2.0", Modifier.padding(top = spacing.md))
            KuiButton({ uri.openUri("https://kui.tszones.com") }, variant = KuiButtonVariant.Link) {
                KuiButtonText("Kui · kui.tszones.com")
                KuiIcon(KuiIcons.ExternalLink, null, size = 14.dp)
            }
            Hint("MIT 许可证")
        }
    }
}
