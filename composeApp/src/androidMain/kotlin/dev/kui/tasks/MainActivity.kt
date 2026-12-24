package dev.kui.tasks

import android.content.Context
import android.os.Bundle
import android.util.AtomicFile
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.FileNotFoundException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { App() }
    }
}

@Composable
internal actual fun rememberTaskStore(): TaskStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { TaskStore(AndroidLocalStore(context)) }
}

class AndroidLocalStore(context: Context) : LocalStore {
    private val file = AtomicFile(File(context.filesDir, "state.json"))

    override fun load(): String? = try {
        file.readFully().decodeToString()
    } catch (error: FileNotFoundException) {
        if (file.baseFile.exists()) throw error else null
    }

    override fun save(json: String) {
        val stream = file.startWrite()
        try {
            stream.write(json.encodeToByteArray())
            file.finishWrite(stream)
        } catch (error: Throwable) {
            file.failWrite(stream)
            throw error
        }
    }
}
