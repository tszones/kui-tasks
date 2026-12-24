package dev.kui.tasks

import dev.kui.ui.components.toast.KuiToastAction
import dev.kui.ui.components.toast.KuiToasterState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlin.coroutines.coroutineContext

internal class DesktopReminderStore(
    private val directory: Path = Path.of(System.getProperty("user.home"), ".kui-tasks"),
) {
    private val file = directory.resolve("reminders.json")
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun load(): List<ReminderFiredKey> = try {
        if (Files.notExists(file)) emptyList()
        else json.decodeFromString<List<ReminderFiredKey>>(Files.readString(file))
    } catch (_: Exception) {
        emptyList()
    }

    fun save(keys: List<ReminderFiredKey>) {
        runCatching {
            Files.createDirectories(directory)
            val temporary = Files.createTempFile(directory, "reminders", ".tmp")
            try {
                Files.writeString(temporary, json.encodeToString(keys))
                Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temporary)
            }
        }
    }
}

internal class DesktopReminderService(
    private val store: TaskStore,
    private val toaster: KuiToasterState,
    private val host: DesktopHost,
    private val tray: () -> DesktopTray?,
    private val showWindow: () -> Unit,
    directory: Path = Path.of(System.getProperty("user.home"), ".kui-tasks"),
) {
    private val persistence = DesktopReminderStore(directory)

    suspend fun run() {
        val planner = ReminderPlanner(persistence.load())
        while (coroutineContext.isActive) {
            val now = nowMillis()
            val due = planner.due(store.state.value, now)
            if (due.isNotEmpty()) {
                persistence.save(planner.snapshot())
                for (task in due) deliver(task)
            }
            delay(500)
        }
    }

    private suspend fun deliver(task: Task) {
        println("Kui Tasks reminder fired: ${task.id}")
        val trayIcon = tray()
        if (trayIcon != null && trayIcon.displayReminder(task)) {
            println("Kui Tasks reminder delivered via tray: ${task.id}")
            return
        }
        if (notifySend(task)) {
            println("Kui Tasks reminder delivered via notify-send: ${task.id}")
            return
        }
        println("Kui Tasks reminder delivered in app: ${task.id}")
        showWindow()
        toaster.show(
            title = "提醒：${task.title}",
            description = task.remindAt?.let { formatDueAt(it) },
            action = KuiToastAction("查看") { host.locateTask(task.id) },
            durationMillis = 12_000,
        )
    }

    private suspend fun notifySend(task: Task): Boolean {
        if (!System.getProperty("os.name").orEmpty().lowercase().contains("linux")) return false
        if (System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrBlank()) return false
        return withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder(
                    "notify-send", "--app-name=Kui Tasks", "Kui Tasks 提醒", task.title.ifBlank { "任务提醒" },
                ).redirectErrorStream(true).start()
                val exit = withTimeoutOrNull(2500) { process.waitFor() } ?: run {
                    process.destroyForcibly()
                    null
                }
                exit == 0
            } catch (_: Exception) {
                false
            }
        }
    }
}
