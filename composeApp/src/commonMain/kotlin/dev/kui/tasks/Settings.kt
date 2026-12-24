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
import dev.kui.ui.theme.LocalKuiColors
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
    ScrollingList {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                KuiText("主题模式", Modifier.weight(1f), KuiTextVariant.Label)
                KuiSelect(state.themeMode, { store.setTheme(it, state.themeAccent) }, Modifier.width(160.dp)) {
                    item("system", "跟随系统")
                    item("light", "浅色")
                    item("dark", "深色")
                }
            }
            KuiSeparator(Modifier.padding(vertical = 16.dp))
        }
        if (desktop != null) {
            item {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    KuiText("桌面", variant = KuiTextVariant.Title)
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
                KuiSeparator(Modifier.padding(vertical = 16.dp))
            }
        }
        item {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KuiText("同步", variant = KuiTextVariant.Title)
                Hint("另一台设备输入同一同步码即可同步。请妥善保管同步码。")
                KuiText("当前同步码", variant = KuiTextVariant.Label)
                SelectionContainer { KuiText(state.syncKey ?: "未绑定") }
                if (state.syncKey == null) {
                    KuiButton({ sync.sync(create = true) }, loading = sync.busy, loadingDescription = "创建中") {
                        KuiButtonText("创建同步码")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KuiButton({ sync.sync() }, loading = sync.busy, loadingDescription = "同步中") { KuiButtonText("立即同步") }
                        if (state.lastSyncAt > 0) Hint("已同步 ${state.lastSyncAt.hhmm()}")
                    }
                    Hint("更换同步码会将本地任务与新账号合并。")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    KuiInput(key, { key = it }, Modifier.weight(1f).trackTextFocus(), placeholder = "输入同步码绑定")
                    KuiButton({ store.setSyncKey(key); key = "" }, enabled = !sync.busy && key.isNotBlank() && key.trim() != state.syncKey,
                        variant = KuiButtonVariant.Outline) { KuiButtonText("绑定") }
                }
                sync.error?.let { KuiText(it, color = LocalKuiColors.current.destructive) }
            }
        }
        item {
            KuiSeparator(Modifier.padding(vertical = 24.dp))
            KuiText("关于", variant = KuiTextVariant.Title)
            KuiText("Kui Tasks 0.1.1", Modifier.padding(top = 12.dp))
            KuiButton({ uri.openUri("https://kui.tszones.com") }, variant = KuiButtonVariant.Link) {
                KuiButtonText("Kui · kui.tszones.com")
                KuiIcon(KuiIcons.ExternalLink, null, size = 14.dp)
            }
            Hint("MIT 许可证")
        }
    }
}
