package dev.kui.tasks

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.AtomicFile
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.FileNotFoundException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val store = rememberTaskStore()
            val state by store.state.collectAsState()
            val dark = when (state.themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                val bars = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            App(store)
        }
        ReminderScheduler.createChannel(this)
        requestNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        TasksWidgetProvider.updateAll(this)
        ReminderScheduler.reschedule(this)
    }

    override fun onPause() {
        super.onPause()
        TasksWidgetProvider.updateAll(this)
        ReminderScheduler.reschedule(this)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val preferences = getSharedPreferences("notification_permission", Context.MODE_PRIVATE)
        if (!preferences.getBoolean("requested", false)) {
            preferences.edit().putBoolean("requested", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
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
