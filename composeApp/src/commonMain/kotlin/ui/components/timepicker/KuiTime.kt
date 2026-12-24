package dev.kui.ui.components.timepicker

import androidx.compose.runtime.Immutable
import dev.kui.ui.components.calendar.KuiDateLocale
import dev.kui.ui.components.calendar.partsOf

/**
 * A time of the day in hours and minutes, without a date and a time zone.
 *
 * ```
 * // java.time
 * fun LocalTime.toKui() = KuiTime(hour, minute)
 * fun KuiTime.toJava(): LocalTime = LocalTime.of(hour, minute)
 * ```
 *
 * @property hour from 0 to 23.
 * @property minute from 0 to 59.
 */
@Immutable
data class KuiTime(val hour: Int, val minute: Int) : Comparable<KuiTime> {
    init {
        require(hour in 0..23 && minute in 0..59) { "There is no time $hour:$minute" }
    }

    /** The minutes since midnight, from 0 to 1439. */
    val minuteOfDay: Int get() = hour * 60 + minute

    override fun compareTo(other: KuiTime): Int = minuteOfDay.compareTo(other.minuteOfDay)

    /** The time as in ISO 8601, for example 09:05. */
    override fun toString(): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

    companion object {
        val Min: KuiTime = KuiTime(0, 0)
        val Max: KuiTime = KuiTime(23, 59)

        /** The opposite of [minuteOfDay]. */
        fun ofMinute(minuteOfDay: Int): KuiTime = KuiTime(minuteOfDay.floorDiv(60), minuteOfDay.mod(60))
    }
}

/** Writes [time] with a pattern, for example `HH:mm`. */
fun KuiDateLocale.format(time: KuiTime, pattern: String = timePattern): String = partsOf(pattern).joinToString("") { (letter, text) ->
    fun number(value: Int, length: Int = text.length) = value.toString().padStart(maxOf(length, text.length), '0').map { digits[it - '0'] }.joinToString("")
    when (letter) {
        null -> text
        'H' -> number(time.hour)
        'h' -> number((time.hour + 11) % 12 + 1)
        'K' -> number(time.hour % 12)
        'k' -> number(if (time.hour == 0) 24 else time.hour)
        // 0:5 would be hard to read, although a few languages ask for it.
        'm' -> number(time.minute, 2)
        'a', 'b', 'B' -> amPm[time.hour / 12]
        else -> throw IllegalArgumentException("Unknown letters $text in the pattern $pattern. Put text in single quotes")
    }
}

/** Whether a pattern counts the hours twice from 1 to 12. */
internal fun hasHalves(pattern: String): Boolean = partsOf(pattern).any { (letter, _) -> letter == 'h' || letter == 'K' }

/**
 * Reads a time, such as 9:30, 9.30 pm, 9h30, 0930, or 9p.
 *
 * @param pattern how the language writes a time. The words in it may be in [text] too.
 * @param finished `false` while someone is still typing. Then nothing is guessed: both digits of the
 *   minute have to be there, and the half of the day when [pattern] has one.
 */
internal fun readTime(text: String, amPm: List<String>, pattern: String, finished: Boolean): KuiTime? {
    // Bulgarian writes a word for "hour" behind the time.
    val words = partsOf(pattern).filter { it.first == null }.flatMap { it.second.split(' ') }.map { it.trim('.', ',', ':') }
    val rest = words.filter { it.any(Char::isLetter) }.fold(text) { left, word -> left.replace(word, " ", ignoreCase = true) }
    val half = when {
        text.contains(amPm[1], ignoreCase = true) -> 1
        text.contains(amPm[0], ignoreCase = true) -> 0
        else -> when (rest.firstOrNull { it.isLetter() }?.lowercaseChar()) {
            null, 'h' -> null
            'p' -> 1
            'a' -> 0
            else -> return null
        }
    }
    if (!finished && half == null && hasHalves(pattern)) return null
    // Whatever the names of the halves contain, only digits count.
    val numbers = text.map { it.digitToIntOrNull()?.digitToChar() ?: ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }
    val (hour, minute) = when {
        numbers.size == 2 -> numbers[0] to numbers[1]
        numbers.size != 1 -> return null
        numbers[0].length == 4 || finished && numbers[0].length == 3 -> numbers[0].dropLast(2) to numbers[0].takeLast(2)
        finished -> numbers[0] to "00"
        else -> return null
    }
    if (hour.length > 2 || minute.length != 2) return null
    val hours = hour.toInt()
    val hourOfDay = if (half != null && hours in 1..12) hours % 12 + half * 12 else hours
    // 15 am is a mistake. 15 pm is what some people write.
    if (half != null && hourOfDay / 12 != half) return null
    return if (hourOfDay in 0..23 && minute.toInt() in 0..59) KuiTime(hourOfDay, minute.toInt()) else null
}
