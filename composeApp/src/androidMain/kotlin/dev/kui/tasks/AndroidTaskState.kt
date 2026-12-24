package dev.kui.tasks

import android.content.Context
import android.util.Log

/** Read through AtomicFile so widgets and receivers see the same snapshot as the app. */
internal fun readAndroidTaskState(context: Context): AppState = try {
    AndroidLocalStore(context).load()?.let { stateJson.decodeFromString<AppState>(it) } ?: AppState()
} catch (error: Exception) {
    // Never log the snapshot: it can contain the user's sync key and private tasks.
    Log.w("KuiTasks", "Unable to read local task state: ${error.javaClass.simpleName}")
    AppState()
}
