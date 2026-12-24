package dev.kui.ui.components.calendar

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * How dates are written, and with which day a week starts. The default is English as in the United
 * States.
 *
 * Common code cannot ask the system for these, so an app in another language fills them once and
 * provides them to everything below:
 *
 * ```
 * CompositionLocalProvider(LocalKuiDateLocale provides german) { App() }
 * ```
 *
 * Only the first day is different: `KuiDateLocale(firstDayOfWeek = KuiWeekday.Monday)`.
 *
 * Patterns are those of `java.time`, `SimpleDateFormat`, and `NSDateFormatter`, so what these return
 * for a language can be used as it is: `y`, `yy`, and `yyyy` for the year, `M` to `MMMM` and `L` to
 * `LLLL` for the month, `d` and `dd` for the day, `EEEE` for the day of the week, and other text in
 * single quotes. An era, `G`, is left out.
 *
 * @property months full names from January to December, in the form that follows a day.
 * @property monthTitles full names without a day. Some languages, such as Polish and Russian, have
 *   another form for that.
 * @property shortMonths short names, for `MMM` and for choosing a month.
 * @property weekdays full names from Monday to Sunday.
 * @property weekdayTitles one to three letters above the days, from Monday to Sunday.
 * @property firstDayOfWeek the first column.
 * @property monthPattern title of a month.
 * @property datePattern a date in full, which is what a screen reader says for a day.
 * @property inputPattern a date in numbers, for the text field of a date picker.
 * @property inputHint shows how to write one while the field is empty, for example `TT.MM.JJJJ`.
 * @property inputMonthPattern a month in numbers, for the text field of a month picker. By default
 *   [inputPattern] without the day.
 * @property inputMonthHint shows how to write one while the field is empty.
 * @property timePattern the time of a day, for a time picker: `H` and `HH` for the hour from 0 to 23,
 *   `h` and `hh` from 1 to 12, `mm` for the minute, and `a` for [amPm].
 * @property amPm what stands for the first and the second half of a day.
 * @property digits the ten digits from zero, for languages with their own.
 * @property labels other words.
 */
@Immutable
data class KuiDateLocale(
    val months: List<String> = EnglishMonths,
    val monthTitles: List<String> = months,
    val shortMonths: List<String> = months.map { it.take(3) },
    val weekdays: List<String> = KuiWeekday.entries.map { it.name },
    val weekdayTitles: List<String> = weekdays.map { it.take(2) },
    val firstDayOfWeek: KuiWeekday = KuiWeekday.Sunday,
    val monthPattern: String = "LLLL yyyy",
    val datePattern: String = "EEEE, MMMM d, yyyy",
    val inputPattern: String = "MM/dd/yyyy",
    val inputHint: String = hintOf(inputPattern),
    val inputMonthPattern: String = withoutDay(inputPattern),
    val inputMonthHint: String = hintOf(inputMonthPattern),
    val timePattern: String = "h:mm a",
    val amPm: List<String> = listOf("AM", "PM"),
    val digits: String = "0123456789",
    val labels: KuiCalendarLabels = KuiCalendarLabels(),
) {
    init {
        for (names in listOf(months, monthTitles, shortMonths)) require(names.size == 12) { "A year has 12 months, not ${names.size}: $names" }
        for (names in listOf(weekdays, weekdayTitles)) require(names.size == 7) { "A week has 7 days, not ${names.size}: $names" }
        require(amPm.size == 2) { "A day has two halves, not ${amPm.size}: $amPm" }
        require(digits.length == 10) { "There are 10 digits, not ${digits.length}: $digits" }
    }

    /** Writes [date] with a pattern, for example `format(date, "d MMMM yyyy")`. */
    fun format(date: KuiDate, pattern: String = datePattern): String = write(pattern, date.year, date.month, date)

    /** Writes [month] with a pattern. It must not ask for a day. */
    fun format(month: KuiMonth, pattern: String = monthPattern): String = write(pattern, month.year, month.month, null)

    /** Writes a number with [digits]. */
    fun format(number: Int): String = digitsOf(number.toString())

    private fun digitsOf(text: String) = if (digits == "0123456789") text else text.map { if (it in '0'..'9') digits[it - '0'] else it }.joinToString("")

    private fun write(pattern: String, year: Int, month: Int, date: KuiDate?): String = buildString {
        for ((letter, text) in partsOf(pattern)) {
            val count = text.length
            fun number(value: Int) = digitsOf(value.toString().padStart(count, '0'))
            when (letter) {
                null -> append(text)
                'y', 'u' -> append(if (count == 2) number(year % 100) else number(year))
                'M' -> append(if (count > 3) months[month - 1] else if (count == 3) shortMonths[month - 1] else number(month))
                'L' -> append(if (count > 3) monthTitles[month - 1] else if (count == 3) shortMonths[month - 1] else number(month))
                'd' -> append(number(requireNotNull(date) { "A month has no day for the pattern $pattern" }.day))
                'E', 'c' -> append(weekdays[requireNotNull(date) { "A month has no weekday for the pattern $pattern" }.weekday.ordinal])
                // "AD" belongs to the pattern of a few languages, but never to a date that someone picks.
                'G' -> Unit
                else -> throw IllegalArgumentException("Unknown letters $text in the pattern $pattern. Put text in single quotes")
            }
        }
    }.replace("  ", " ").trim()
}

/**
 * Words of the calendars and date pickers, for apps in other languages. Most are only for
 * accessibility services.
 *
 * @property chooseMonth what a click on the title of a month does.
 * @property chooseYear what a click on the title of a year does.
 * @property chooseDay what a click on the title of the years does.
 * @property openCalendar what the button in the field of a date picker does.
 * @property chooseDate title of what it opens, and [chooseDates] for a range.
 * @property invalidDate the error for a text that is no date, before the [KuiDateLocale.inputHint].
 * @property unavailableDate the error for a date that cannot be chosen, [unavailableDates] for a range.
 * @property rangeStart said for the first day of a range, [rangeEnd] for the last one.
 */
@Immutable
data class KuiCalendarLabels(
    val previousMonth: String = "Previous month",
    val nextMonth: String = "Next month",
    val previousYear: String = "Previous year",
    val nextYear: String = "Next year",
    val previousYears: String = "Previous years",
    val nextYears: String = "Next years",
    val chooseDay: String = "Choose a day",
    val chooseMonth: String = "Choose a month",
    val chooseYear: String = "Choose a year",
    val today: String = "Today",
    val rangeStart: String = "Start",
    val rangeEnd: String = "End",
    val openCalendar: String = "Open calendar",
    val chooseDate: String = "Choose a date",
    val chooseDates: String = "Choose the first and the last date",
    val openMonths: String = "Open months",
    val chooseTime: String = "Choose a time",
    val openTimes: String = "Open times",
    val hours: String = "Hours",
    val minutes: String = "Minutes",
    val halfOfDay: String = "AM or PM",
    val done: String = "Done",
    val invalidDate: String = "Write the date as",
    val unavailableDate: String = "This date is not available",
    val unavailableDates: String = "These dates are not available",
    val invalidMonth: String = "Write the month as",
    val unavailableMonth: String = "This month is not available",
    val invalidTime: String = "Write the time as",
    val unavailableTime: String = "This time is not available",
)

/** How dates are written in the calendars and date pickers below. */
val LocalKuiDateLocale: ProvidableCompositionLocal<KuiDateLocale> = staticCompositionLocalOf { KuiDateLocale() }

private val EnglishMonths = listOf(
    "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
)

/** MM/DD/YYYY for MM/dd/yyyy, and the same for M/d/y. */
internal fun hintOf(pattern: String): String = partsOf(pattern).joinToString("") { (letter, text) ->
    when (letter) {
        null -> text
        'y', 'u' -> if (text.length == 2) "YY" else "YYYY"
        'M', 'L' -> "MM"
        'd' -> "DD"
        else -> ""
    }
}

/** MM/yyyy for MM/dd/yyyy, and y-MM for y-MM-dd. */
internal fun withoutDay(pattern: String): String {
    val parts = partsOf(pattern).toMutableList()
    val day = parts.indexOfFirst { it.first == 'd' }
    if (day < 0) return pattern
    // What stands between the day and the next number goes with it, or else what is before it.
    val beside = if (day + 1 < parts.size) day + 1 else day - 1
    if (beside in parts.indices && parts[beside].first == null) parts.removeAt(beside)
    parts.removeAll { it.first == 'd' }
    return parts.joinToString("") { (letter, text) -> if (letter == null && text.any { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' }) "'${text.replace("'", "''")}'" else text }.trim()
}

/** Cuts a pattern into runs of the same letter, and into text, which has no letter. */
internal fun partsOf(pattern: String): List<Pair<Char?, String>> = buildList {
    var at = 0
    val text = StringBuilder()
    fun flush() {
        if (text.isNotEmpty()) add(null to text.toString())
        text.clear()
    }
    while (at < pattern.length) {
        val char = pattern[at]
        when {
            // Two quotes are one quote, also inside quoted text.
            char == '\'' && pattern.getOrNull(at + 1) == '\'' -> {
                text.append('\'')
                at += 2
            }
            char == '\'' -> {
                at++
                while (at < pattern.length && (pattern[at] != '\'' || pattern.getOrNull(at + 1) == '\'')) {
                    if (pattern[at] == '\'') at++
                    text.append(pattern[at++])
                }
                at++
            }
            char in 'a'..'z' || char in 'A'..'Z' -> {
                flush()
                val end = (at until pattern.length).firstOrNull { pattern[it] != char } ?: pattern.length
                add(char to pattern.substring(at, end))
                at = end
            }
            else -> {
                text.append(char)
                at++
            }
        }
    }
    flush()
}
