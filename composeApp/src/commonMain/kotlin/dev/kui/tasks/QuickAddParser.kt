package dev.kui.tasks

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

data class Parsed(
    val title: String,
    val dueAt: Long? = null,
    val priority: Int? = null,
    val tags: List<String> = emptyList(),
    val listNameHint: String? = null,
)

object QuickAddParser {
    private val spaces = Regex("""\s+""")
    private val priorityToken = Regex("""![高低中123]""")
    private val dateToken = Regex(
        """大后天|后天|明天|今天|(?:星期|礼拜|周)[一二三四五六日天]|(?<!\d)(?:\d{4}-\d{2}-\d{2}(?!\d)|\d{1,2}月\d{1,2}日)""",
    )
    private val timeToken = Regex("""(?<![\d:：])(?:(上午|下午|晚上)\s*)?(\d{1,2})(?:[:：](\d{2})|点(半)?)(?![\d:：])""")

    fun parse(text: String, now: Long = nowMillis(), zone: TimeZone = TimeZone.currentSystemDefault()): Parsed {
        val today = now.localDate(zone)
        var priority: Int? = null
        var list: String? = null
        val tags = linkedSetOf<String>()
        val title = mutableListOf<String>()
        for (token in text.trim().split(spaces)) {
            when {
                token.startsWith('#') && token.length > 1 -> tags += token.drop(1)
                token.startsWith('@') && token.length > 1 && list == null -> list = token.drop(1)
                priorityToken.matches(token) -> priority = when (token.last()) {
                    '3', '高' -> 3
                    '2', '中' -> 2
                    else -> 1
                }
                else -> title += token
            }
        }
        var rest = title.joinToString(" ")
        val dateMatch = dateToken.find(rest)
        val date = dateMatch?.let { date(it.value, today) }
        if (date != null) rest = rest.removeRange(dateMatch.range)
        val timeMatch = timeToken.find(rest)
        val time = timeMatch?.let { time(it.groupValues) }
        if (time != null) rest = rest.removeRange(timeMatch.range)
        val due = if (date == null && time == null) null else
            (date ?: today).atTime(time ?: LocalTime(0, 0)).toInstant(zone).toEpochMilliseconds()
        return Parsed(rest.trim().replace(spaces, " "), due, priority, tags.toList(), list)
    }

    private fun date(token: String, today: LocalDate): LocalDate? {
        if ('-' in token) return runCatching { LocalDate.parse(token) }.getOrNull()
        if ('月' in token) {
            val month = token.substringBefore('月').toInt()
            val day = token.substringAfter('月').dropLast(1).toInt()
            // Find the next valid occurrence, including leap days across a century boundary.
            return (today.year..today.year + 8).firstNotNullOfOrNull { year ->
                runCatching { LocalDate(year, month, day) }.getOrNull()?.takeIf { it >= today }
            }
        }
        val days = when (token) {
            "今天" -> 0
            "明天" -> 1
            "后天" -> 2
            "大后天" -> 3
            else -> {
                val weekday = "一二三四五六日".indexOf(token.last()).let { if (it == -1) 6 else it }
                (weekday - today.dayOfWeek.ordinal + 7) % 7
            }
        }
        return today.plus(days, DateTimeUnit.DAY)
    }

    private fun time(groups: List<String>): LocalTime? {
        val period = groups[1]
        var hour = groups[2].toInt()
        val minute = groups[3].toIntOrNull() ?: if (groups[4] == "半") 30 else 0
        if (hour > 23 || minute > 59) return null
        if (period.isNotEmpty() && hour in 1..12) {
            hour = hour % 12 + if (period == "上午" || (period == "晚上" && hour == 12)) 0 else 12
        }
        return LocalTime(hour, minute)
    }
}
