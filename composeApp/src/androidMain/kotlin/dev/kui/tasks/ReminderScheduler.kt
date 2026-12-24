package dev.kui.tasks

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri

object ReminderScheduler {
    internal const val CHANNEL_ID = "reminders"
    internal const val ACTION_REMIND = "dev.kui.tasks.action.REMIND"
    internal const val EXTRA_TASK_ID = "task_id"
    internal const val EXTRA_REMIND_AT = "remind_at"
    private const val WINDOW_MILLIS = 30L * 24 * 60 * 60 * 1000
    private const val SCHEDULED_IDS = "scheduled_ids"

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    fun reschedule(context: Context) {
        createChannel(context)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val preferences = context.getSharedPreferences("task_reminders", Context.MODE_PRIVATE)
        val previous = preferences.getStringSet(SCHEDULED_IDS, emptySet()).orEmpty().toSet()
        val now = System.currentTimeMillis()
        val tasks = readAndroidTaskState(context).tasks.asSequence()
            .filter { !it.completed && !it.deleted && it.remindAt != null && it.remindAt > now && it.remindAt <= now + WINDOW_MILLIS }
            .sortedBy { it.remindAt }
            .distinctBy { it.id }
            .take(30)
            .toList()
        val next = tasks.map { it.id }.toSet()
        (previous - next).forEach { id ->
            pendingIntent(context, id, null, PendingIntent.FLAG_NO_CREATE)?.let {
                alarms.cancel(it)
                it.cancel()
            }
        }
        tasks.forEach { task ->
            val reminder = requireNotNull(task.remindAt)
            val pending = requireNotNull(pendingIntent(context, task.id, reminder, PendingIntent.FLAG_UPDATE_CURRENT))
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder, pending)
        }
        preferences.edit().putStringSet(SCHEDULED_IDS, next).apply()
    }

    private fun pendingIntent(context: Context, id: String, remindAt: Long?, flags: Int): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            // URI identity also distinguishes task IDs whose Java hash codes collide.
            data = Uri.Builder().scheme("kuitasks").authority("reminder").appendPath(id).build()
            putExtra(EXTRA_TASK_ID, id)
            if (remindAt != null) putExtra(EXTRA_REMIND_AT, remindAt)
        }
        return PendingIntent.getBroadcast(context, id.hashCode(), intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }
}
