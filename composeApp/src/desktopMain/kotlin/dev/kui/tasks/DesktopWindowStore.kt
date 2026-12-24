package dev.kui.tasks

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

internal const val DEFAULT_WINDOW_WIDTH = 1100
internal const val DEFAULT_WINDOW_HEIGHT = 760
internal const val MIN_WINDOW_WIDTH = 420
internal const val MIN_WINDOW_HEIGHT = 600

/**
 * Last desktop window geometry and maximized state, stored beside the task store in
 * `~/.kui-tasks/window.json`. All values are in dp so they survive display scale changes.
 */
@Serializable
internal data class WindowSettings(
    val x: Int? = null,
    val y: Int? = null,
    val width: Int = DEFAULT_WINDOW_WIDTH,
    val height: Int = DEFAULT_WINDOW_HEIGHT,
    val maximized: Boolean = false,
)

internal fun WindowSettings.sanitized(): WindowSettings = copy(
    width = width.coerceAtLeast(MIN_WINDOW_WIDTH),
    height = height.coerceAtLeast(MIN_WINDOW_HEIGHT),
)

internal class DesktopWindowStore(
    private val directory: Path = Path.of(System.getProperty("user.home"), ".kui-tasks"),
) {
    private val file = directory.resolve("window.json")
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun load(): WindowSettings = try {
        if (Files.notExists(file)) {
            WindowSettings()
        } else {
            json.decodeFromString<WindowSettings>(Files.readString(file)).sanitized()
        }
    } catch (_: Exception) {
        WindowSettings()
    }

    fun save(settings: WindowSettings) {
        Files.createDirectories(directory)
        val temporary = Files.createTempFile(directory, "window", ".tmp")
        try {
            Files.writeString(temporary, json.encodeToString(settings.sanitized()))
            Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
