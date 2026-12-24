package dev.kui.ui.components.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * A month to pick one day from.
 *
 * ```
 * var date by remember { mutableStateOf<KuiDate?>(null) }
 * KuiCalendar(date, { date = it }, today = KuiDate(2026, 12, 23))
 * ```
 *
 * A click on the title switches to the months of the year, a second one to the years, and a third one
 * back to the days. The days are one stop for Tab: arrow keys move by a day or a week, Home and End to
 * the ends of the week, Page Up and Page Down by a month and with Shift by a year. Enter and Space
 * select.
 *
 * It is always six weeks high, so that nothing below it moves. Without a width in [modifier] a day
 * is as wide as it is high.
 *
 * @param selected the chosen day.
 * @param onSelectedChange called with the day that was clicked.
 * @param today marked, and the month that is shown when nothing is selected. Common code cannot ask
 *   the system for the time zone, so the caller passes the date.
 * @param modifier applied to the calendar.
 * @param state the month that is shown.
 * @param min the first day that can be selected.
 * @param max the last day that can be selected.
 * @param isDateEnabled whether a day can be selected, for example no weekends. Called often, so it
 *   should not search a long list.
 * @param months how many months to show side by side. As many as fit are shown, at least one.
 * @param enabled when false, nothing can be selected and the month stays.
 * @param locale names, order, and first day of the week.
 */
@Composable
fun KuiCalendar(
    selected: KuiDate?,
    onSelectedChange: (KuiDate) -> Unit,
    today: KuiDate,
    modifier: Modifier = Modifier,
    state: KuiCalendarState = rememberKuiCalendarState((selected ?: today).yearMonth),
    min: KuiDate = KuiDate.Min,
    max: KuiDate = KuiDate.Max,
    isDateEnabled: (KuiDate) -> Boolean = { true },
    months: Int = 1,
    enabled: Boolean = true,
    locale: KuiDateLocale = LocalKuiDateLocale.current,
) {
    CalendarLayout(
        state = state,
        today = today,
        start = selected,
        min = min,
        max = max,
        months = months,
        enabled = enabled,
        locale = locale,
        modifier = modifier,
        dayOf = { date -> DayLook(enabled = isDateEnabled(date), selected = date == selected) },
        onPick = onSelectedChange,
    )
}

/**
 * A month to pick any number of days from. A click adds a day or takes it away. The rest is as in
 * [KuiCalendar].
 *
 * To limit the number, disable the other days once it is reached:
 * `isDateEnabled = { it in selected || selected.size < 5 }`.
 *
 * @param selected the chosen days.
 * @param onSelectedChange called with all days after a click.
 */
@Composable
fun KuiMultiCalendar(
    selected: Set<KuiDate>,
    onSelectedChange: (Set<KuiDate>) -> Unit,
    today: KuiDate,
    modifier: Modifier = Modifier,
    state: KuiCalendarState = rememberKuiCalendarState((selected.minOrNull() ?: today).yearMonth),
    min: KuiDate = KuiDate.Min,
    max: KuiDate = KuiDate.Max,
    isDateEnabled: (KuiDate) -> Boolean = { true },
    months: Int = 1,
    enabled: Boolean = true,
    locale: KuiDateLocale = LocalKuiDateLocale.current,
) {
    CalendarLayout(
        state = state,
        today = today,
        start = selected.minOrNull(),
        min = min,
        max = max,
        months = months,
        enabled = enabled,
        locale = locale,
        modifier = modifier,
        dayOf = { date -> DayLook(enabled = isDateEnabled(date), selected = date in selected) },
        onPick = { onSelectedChange(if (it in selected) selected - it else selected + it) },
    )
}

/**
 * A calendar to pick the first and the last day of a range from, in any order. The rest is as in
 * [KuiCalendar].
 *
 * [onSelectedChange] is called after the second click. Between the two, the days up to the mouse or
 * the arrow keys are marked, and Escape starts again.
 *
 * @param selected the chosen range.
 * @param onSelectedChange called with a complete range.
 * @param isRangeEnabled whether a range can be selected. After the first click it turns off the days
 *   that would make a range which is not allowed: `{ it.length in 2..14 }` for two days to two weeks,
 *   or `{ range -> booked.none { it in range } }` for a hotel.
 */
@Composable
fun KuiRangeCalendar(
    selected: KuiDateRange?,
    onSelectedChange: (KuiDateRange) -> Unit,
    today: KuiDate,
    modifier: Modifier = Modifier,
    state: KuiCalendarState = rememberKuiCalendarState((selected?.start ?: today).yearMonth),
    min: KuiDate = KuiDate.Min,
    max: KuiDate = KuiDate.Max,
    isDateEnabled: (KuiDate) -> Boolean = { true },
    isRangeEnabled: (KuiDateRange) -> Boolean = { true },
    months: Int = 1,
    enabled: Boolean = true,
    locale: KuiDateLocale = LocalKuiDateLocale.current,
) {
    // The first click, until the second one.
    var first by remember { mutableStateOf<KuiDate?>(null) }
    var pointed by remember { mutableStateOf<KuiDate?>(null) }

    fun range(a: KuiDate, b: KuiDate) = KuiDateRange(minOf(a, b), maxOf(a, b))

    val from = first
    val shown = if (from == null) selected else pointed?.takeIf { it == from || isDateEnabled(it) && isRangeEnabled(range(from, it)) }?.let { range(from, it) } ?: KuiDateRange(from, from)

    CalendarLayout(
        state = state,
        today = today,
        start = from ?: selected?.start,
        min = min,
        max = max,
        months = months,
        enabled = enabled,
        locale = locale,
        modifier = modifier,
        dayOf = { date ->
            DayLook(
                // The first day stays on, to take the first click back.
                enabled = isDateEnabled(date) && first.let { it == null || it == date || isRangeEnabled(range(it, date)) },
                selected = date == shown?.start || date == shown?.end,
                // One day alone is no band.
                inRange = shown != null && shown.length > 1 && date in shown,
                isStart = date == shown?.start,
                isEnd = date == shown?.end && (from == null || shown.length > 1),
            )
        },
        onPick = { date ->
            // Not [from]: a second click can come before the next frame.
            val start = first
            if (start == null) {
                first = date
                pointed = null
            } else {
                first = null
                if (isRangeEnabled(range(start, date))) onSelectedChange(range(start, date))
            }
        },
        onPoint = { pointed = it },
        onCancel = { (first != null).also { first = null } },
    )
}
