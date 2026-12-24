package dev.kui.ui.components.calendar

import androidx.compose.runtime.Immutable

/**
 * A day of the calendar that is used internationally (ISO 8601), from the year 1 to 9999.
 *
 * It has no time and no time zone. It is part of Kui so that an app needs no library for dates. If
 * you use one, converting takes one line:
 *
 * ```
 * // java.time on Android and the desktop
 * fun LocalDate.toKui() = KuiDate(year, monthValue, dayOfMonth)
 * fun KuiDate.toJava(): LocalDate = LocalDate.of(year, month, day)
 *
 * // kotlinx-datetime
 * fun LocalDate.toKui() = KuiDate.fromEpochDays(toEpochDays().toLong())
 * fun KuiDate.toKotlinx() = LocalDate(year, month, day)
 * ```
 *
 * @property year from 1 to 9999.
 * @property month from 1 to 12.
 * @property day from 1 to the length of the month. Anything else throws an
 *   `IllegalArgumentException`; [orNull] does not.
 */
@Immutable
data class KuiDate(val year: Int, val month: Int, val day: Int) : Comparable<KuiDate> {
    init {
        require(isDate(year, month, day)) { "There is no day $year-$month-$day" }
    }

    val yearMonth: KuiMonth get() = KuiMonth(year, month)

    // 1 January 1970 was a Thursday.
    val weekday: KuiWeekday get() = KuiWeekday.entries[(toEpochDays() + 3).mod(7)]

    /** The days since 1 January 1970, which is 0. Days before that are negative. */
    fun toEpochDays(): Long {
        // Counts years from March, so that a leap day is the last day of a year.
        val y = if (month <= 2) year - 1 else year
        val century = y.floorDiv(400)
        val yearOfEra = y - century * 400
        val dayOfYear = (153 * ((month + 9) % 12) + 2) / 5 + day - 1
        val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
        return century * DaysPerEra + dayOfEra - DaysBefore1970
    }

    /** This many days later, or earlier when [days] is negative. Stops at [Min] and [Max]. */
    fun plusDays(days: Int): KuiDate = fromEpochDays((toEpochDays() + days).coerceIn(Min.toEpochDays(), Max.toEpochDays()))

    /**
     * The same day of another month, or its last day when it is shorter: one month after 31 January
     * is 28 or 29 February. Stops at the months of [Min] and [Max].
     */
    fun plusMonths(months: Int): KuiDate = yearMonth.plusMonths(months).let { KuiDate(it.year, it.month, minOf(day, it.length)) }

    override fun compareTo(other: KuiDate): Int = compareValuesBy(this, other, KuiDate::year, KuiDate::month, KuiDate::day)

    /** The date as in ISO 8601, for example 2026-01-31. [parse] reads it. */
    override fun toString(): String = "$yearMonth-${day.toString().padStart(2, '0')}"

    companion object {
        val Min: KuiDate = KuiDate(1, 1, 1)
        val Max: KuiDate = KuiDate(9999, 12, 31)

        /** The day, or `null` when there is no such day, like 30 February. */
        fun orNull(year: Int, month: Int, day: Int): KuiDate? = if (isDate(year, month, day)) KuiDate(year, month, day) else null

        /** The opposite of [toEpochDays]. */
        fun fromEpochDays(days: Long): KuiDate {
            val shifted = days + DaysBefore1970
            val century = shifted.floorDiv(DaysPerEra)
            val dayOfEra = (shifted - century * DaysPerEra).toInt()
            val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36524 - dayOfEra / 146096) / 365
            val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
            val fromMarch = (5 * dayOfYear + 2) / 153
            val month = (fromMarch + 2) % 12 + 1
            val year = century * 400 + yearOfEra + if (month <= 2) 1 else 0
            require(year in 1L..9999L) { "$days days from 1970 is not between the years 1 and 9999" }
            return KuiDate(year.toInt(), month, dayOfYear - (153 * fromMarch + 2) / 5 + 1)
        }

        /** Reads a date as in ISO 8601, for example 2026-01-31, or returns `null`. */
        fun parse(text: String): KuiDate? {
            val parts = Iso.matchEntire(text)?.groupValues ?: return null
            return orNull(parts[1].toInt(), parts[2].toInt(), parts[3].toInt())
        }
    }
}

/**
 * A month of a year, for example for a [KuiCalendarState].
 *
 * @property year from 1 to 9999.
 * @property month from 1 to 12.
 */
@Immutable
data class KuiMonth(val year: Int, val month: Int) : Comparable<KuiMonth> {
    init {
        require(year in 1..9999 && month in 1..12) { "There is no month $year-$month" }
    }

    /** How many days it has, from 28 to 31. */
    val length: Int get() = lengthOf(year, month)
    val firstDay: KuiDate get() = KuiDate(year, month, 1)
    val lastDay: KuiDate get() = KuiDate(year, month, length)

    /** This many months later, or earlier when [months] is negative. Stops at [Min] and [Max]. */
    fun plusMonths(months: Int): KuiMonth {
        val all = (index.toLong() + months).coerceIn(Min.index.toLong(), Max.index.toLong()).toInt()
        return KuiMonth(all / 12, all % 12 + 1)
    }

    internal val index: Int get() = year * 12 + month - 1

    override fun compareTo(other: KuiMonth): Int = index.compareTo(other.index)

    /** The month as in ISO 8601, for example 2026-01. */
    override fun toString(): String = "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}"

    companion object {
        val Min: KuiMonth = KuiMonth(1, 1)
        val Max: KuiMonth = KuiMonth(9999, 12)
    }
}

/**
 * The days from [start] to [end]. Both belong to it, and both can be the same day.
 */
@Immutable
data class KuiDateRange(val start: KuiDate, val end: KuiDate) {
    init {
        require(start <= end) { "$end is before $start" }
    }

    /** How many days it has, at least 1. */
    val length: Int get() = (end.toEpochDays() - start.toEpochDays()).toInt() + 1

    operator fun contains(date: KuiDate): Boolean = date >= start && date <= end

    override fun toString(): String = "$start/$end"
}

/** A day of the week. */
enum class KuiWeekday { Monday, Tuesday, Wednesday, Thursday, Friday, Saturday, Sunday }

private val Iso = Regex("""(\d{4})-(\d{2})-(\d{2})""")

/** 400 years, after which the calendar repeats. */
private const val DaysPerEra = 146_097L

/** From 1 March of the year 0. */
private const val DaysBefore1970 = 719_468L

private fun isDate(year: Int, month: Int, day: Int) = year in 1..9999 && month in 1..12 && day in 1..lengthOf(year, month)

private fun lengthOf(year: Int, month: Int): Int = when (month) {
    2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}
