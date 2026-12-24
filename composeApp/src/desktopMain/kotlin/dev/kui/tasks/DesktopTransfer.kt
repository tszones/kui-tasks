package dev.kui.tasks

import dev.kui.ui.components.toast.KuiToasterState
import java.awt.FileDialog
import java.awt.Frame
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max

private const val EXPORT_PATH_ENV = "KUI_TASKS_EXPORT_PATH"
private const val IMPORT_PATH_ENV = "KUI_TASKS_IMPORT_PATH"

internal object DesktopTransfer {
    fun exportBackup(store: TaskStore, toaster: KuiToasterState, window: Frame?) {
        val defaultName = "kui-tasks-backup-${today()}.json"
        val path = choosePath(window, "导出 JSON 备份", FileDialog.SAVE, defaultName, EXPORT_PATH_ENV) ?: return
        try {
            val text = TaskTransfer.encodeBackup(store.state.value, nowMillis())
            write(path, text)
            toaster.success("已导出 JSON 备份", path.fileName?.toString() ?: path.toString())
        } catch (_: Exception) {
            toaster.error("导出失败", "无法写入备份文件，请检查路径和权限。")
        }
    }

    fun exportMarkdown(store: TaskStore, toaster: KuiToasterState, window: Frame?) {
        val defaultName = "kui-tasks-${today()}.md"
        val path = choosePath(window, "导出 Markdown 清单", FileDialog.SAVE, defaultName, EXPORT_PATH_ENV) ?: return
        try {
            write(path, TaskTransfer.exportMarkdown(store.state.value))
            toaster.success("已导出 Markdown", path.fileName?.toString() ?: path.toString())
        } catch (_: Exception) {
            toaster.error("导出失败", "无法写入 Markdown 文件，请检查路径和权限。")
        }
    }

    fun importBackup(store: TaskStore, toaster: KuiToasterState, window: Frame?) {
        val path = choosePath(window, "选择 JSON 备份", FileDialog.LOAD, null, IMPORT_PATH_ENV) ?: return
        val text = try {
            Files.readString(path)
        } catch (_: Exception) {
            toaster.error("导入失败", "无法读取文件，本地数据未改动。")
            return
        }
        importJsonText(store, toaster, text)
    }

    fun isAcceptedTransferable(transferable: Transferable): Boolean = try {
        transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor) ||
            transferable.isDataFlavorSupported(DataFlavor.stringFlavor)
    } catch (_: Exception) {
        false
    }

    /** Handles files or plain text dropped onto the window. Returns true when something was handled. */
    fun handleDrop(
        store: TaskStore,
        toaster: KuiToasterState,
        transferable: Transferable,
        now: Long = nowMillis(),
    ): Boolean {
        var handled = false
        var addedTasks = 0
        var skippedLines = 0
        var truncatedLines = 0
        val importParts = mutableListOf<String>()
        var failures = 0
        var remaining = MAX_DROP_TASKS
        var lastError: String? = null

        fun addText(text: String) {
            val result = store.importQuickText(text, now = now, max = remaining)
            addedTasks += result.parsed.size
            skippedLines += result.skipped
            truncatedLines += result.truncated
            remaining = max(0, remaining - result.parsed.size)
        }

        fun addJson(text: String) {
            try {
                val incoming = TaskTransfer.decodeBackup(text)
                val summary = store.importBackup(incoming)
                importParts.add(summary.description())
            } catch (error: Exception) {
                failures += 1
                lastError = error.message
            }
        }

        try {
            if (transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                val items = transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*> ?: emptyList<Any>()
                for (item in items) {
                    val file = item as? File ?: continue
                    if (!file.isFile) continue
                    handled = true
                    when (file.extension.lowercase()) {
                        "json" -> addJson(Files.readString(file.toPath()))
                        "md", "txt" -> addText(Files.readString(file.toPath()))
                        else -> {
                            failures += 1
                            lastError = "不支持的文件类型：${file.name}"
                        }
                    }
                }
            } else if (transferable.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                val text = transferable.getTransferData(DataFlavor.stringFlavor) as? String
                if (text != null) {
                    handled = true
                    addText(text)
                }
            }
        } catch (error: Exception) {
            handled = true
            failures += 1
            lastError = error.message
        }

        if (!handled) return false
        when {
            addedTasks > 0 || importParts.isNotEmpty() -> {
                val parts = buildList {
                    if (addedTasks > 0) {
                        val extras = buildList {
                            if (skippedLines > 0) add("跳过 $skippedLines 条")
                            if (truncatedLines > 0) add("超出上限 $truncatedLines 条")
                        }
                        add("已添加 $addedTasks 个任务" + if (extras.isEmpty()) "" else "（${extras.joinToString("，")}）")
                    }
                    addAll(importParts)
                    if (failures > 0) add("$failures 个文件无法导入")
                }
                toaster.success("拖放导入完成", parts.joinToString("；"))
            }
            else -> toaster.error("拖放导入失败", lastError ?: "仅支持 Kui Tasks JSON 备份、Markdown / 文本文件或纯文本任务。")
        }
        return true
    }

    private fun importJsonText(store: TaskStore, toaster: KuiToasterState, text: String) {
        try {
            val incoming = TaskTransfer.decodeBackup(text)
            val summary = store.importBackup(incoming)
            toaster.success("导入完成", summary.description())
        } catch (_: Exception) {
            toaster.error("导入失败", "文件格式无效或已损坏，本地数据未改动。")
        }
    }

    private fun choosePath(
        window: Frame?, title: String, mode: Int, defaultName: String?, env: String,
    ): Path? {
        val override = System.getenv(env)?.trim()
        if (!override.isNullOrEmpty()) return Path.of(override)
        val dialog = try {
            FileDialog(window, title, mode)
        } catch (_: Exception) {
            return null
        }
        if (defaultName != null) dialog.file = defaultName
        dialog.isVisible = true
        val file = dialog.file ?: return null
        val directory = dialog.directory
        return if (directory.isNullOrEmpty()) Path.of(file) else Path.of(directory, file)
    }

    private fun write(path: Path, text: String) {
        path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        Files.writeString(path, text)
    }

    private fun today(): String = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
}
