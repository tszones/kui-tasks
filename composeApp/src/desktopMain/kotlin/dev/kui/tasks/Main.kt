package dev.kui.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Kui Tasks") { App() }
}

@Composable
internal actual fun rememberTaskStore(): TaskStore = remember { TaskStore(DesktopLocalStore()) }

class DesktopLocalStore(
    private val directory: Path = Path.of(System.getProperty("user.home"), ".kui-tasks"),
) : LocalStore {
    private val file = directory.resolve("state.json")

    override fun load(): String? = if (Files.notExists(file)) null else Files.readString(file)

    override fun save(json: String) {
        Files.createDirectories(directory)
        val temporary = Files.createTempFile(directory, "state", ".tmp")
        try {
            Files.writeString(temporary, json)
            Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
