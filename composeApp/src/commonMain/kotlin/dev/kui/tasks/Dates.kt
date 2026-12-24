package dev.kui.tasks

import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

fun nowMillis() = Clock.System.now().toEpochMilliseconds()

internal fun Long.localDate(zone: TimeZone) = Instant.fromEpochMilliseconds(this).toLocalDateTime(zone).date

fun formatDueAt(dueAt: Long, now: Long = nowMillis(), zone: TimeZone = TimeZone.currentSystemDefault()): String {
    val local = Instant.fromEpochMilliseconds(dueAt).toLocalDateTime(zone)
    val today = now.localDate(zone)
    val day = when (today.daysUntil(local.date)) {
        0 -> "今天"
        1 -> "明天"
        in 2..6 -> "周" + "一二三四五六日"[local.dayOfWeek.ordinal]
        else -> (if (local.year == today.year) "" else "${local.year}年") + "${local.month.ordinal + 1}月${local.day}日"
    }
    return if (local.hour == 0 && local.minute == 0) day else
        "$day ${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}"
}
