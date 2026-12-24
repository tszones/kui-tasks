package dev.kui.tasks

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_REMIND) return
        val id = intent.getStringExtra(ReminderScheduler.EXTRA_TASK_ID) ?: return
        val scheduledAt = intent.getLongExtra(ReminderScheduler.EXTRA_REMIND_AT, -1)
        val task = readAndroidTaskState(context).tasks.firstOrNull { it.id == id }
        if (task != null && !task.completed && !task.deleted && task.remindAt == scheduledAt && scheduledAt <= System.currentTimeMillis()) {
            ReminderScheduler.createChannel(context)
            val permitted = Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (permitted) {
                val content = PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notification = Notification.Builder(context, ReminderScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(task.title)
                    .setContentText(context.getString(R.string.reminder_text))
                    .setContentIntent(content)
                    .setAutoCancel(true)
                    .build()
                context.getSystemService(NotificationManager::class.java).notify(task.id, 0, notification)
            }
        }
        // Fill the next available slot when more than thirty reminders exist.
        ReminderScheduler.reschedule(context)
    }
}
