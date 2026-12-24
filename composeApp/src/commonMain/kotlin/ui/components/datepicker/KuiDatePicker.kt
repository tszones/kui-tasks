package dev.kui.ui.components.datepicker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import dev.kui.ui.components.calendar.KuiCalendar
import dev.kui.ui.components.calendar.KuiDate
import dev.kui.ui.components.calendar.KuiDateLocale
import dev.kui.ui.components.calendar.LocalKuiDateLocale
import dev.kui.ui.components.calendar.cellSize
import dev.kui.ui.components.calendar.partsOf
import dev.kui.ui.components.calendar.rememberKuiCalendarState
import dev.kui.ui.components.pickerfield.KuiPickerField
import dev.kui.ui.components.pickerfield.KuiPickerFormat
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiControlSizes

/**
 * A text field for a date, with a button that opens a calendar.
 *
 * ```
 * var date by remember { mutableStateOf<KuiDate?>(null) }
 * KuiDatePicker(date, { date = it }, today = KuiDate(2026, 12, 23))
 * ```
 *
 * A date can be typed in the order of [KuiDateLocale.inputPattern], with anything or nothing between
 * the numbers, or as 2026-12-23. The year may have two digits. Alt with the down arrow opens the
 * calendar. A finger opens it from anywhere in the field; what opens has a field to type in too.
 *
 * The calendar opens next to the field, and as a drawer when the window is narrower than 600dp.
 *
 * A separate label is not linked to the field for accessibility services, so name the field:
 * `Modifier.semantics { contentDescription = "Birthday" }`.
 *
 * @param value the chosen date.
 * @param onValueChange called with every other date, also while one is typed. It is `null` as long
 *   as the text is empty or no date that can be chosen. When the caller keeps the old date then, the
 *   field returns to it once the focus leaves.
 * @param today marked in the calendar. Common code cannot ask the system for the time zone, so the
 *   caller passes the date.
 * @param modifier applied to the text field.
 * @param enabled when false, the field is dimmed and cannot be focused or opened.
 * @param isError draws the border in [dev.kui.ui.theme.KuiColors.destructive], for reasons of the
 *   caller. The field does so by itself for a text that is no date, once the focus leaves.
 * @param errorDescription what accessibility services announce while [isError] is true.
 * @param onErrorChange called with the message when the text is no date that can be chosen, and with
 *   `null` when that is over. Show it below the field, and do not submit a form with it.
 * @param min the first date that can be chosen.
 * @param max the last date that can be chosen.
 * @param isDateEnabled whether a date can be chosen, for example no weekends.
 * @param locale how dates are written, and all words.
 */
@Composable
fun KuiDatePicker(
    value: KuiDate?,
    onValueChange: (KuiDate?) -> Unit,
    today: KuiDate,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    errorDescription: String = "Invalid input",
    onErrorChange: (String?) -> Unit = {},
    min: KuiDate = KuiDate.Min,
    max: KuiDate = KuiDate.Max,
    isDateEnabled: (KuiDate) -> Boolean = { true },
    locale: KuiDateLocale = LocalKuiDateLocale.current,
) {
    KuiPickerField(
        value = value,
        onValueChange = onValueChange,
        format = KuiPickerFormat(
            hint = locale.inputHint,
            title = locale.labels.chooseDate,
            open = locale.labels.openCalendar,
            invalid = "${locale.labels.invalidDate} ${locale.inputHint}",
            unavailable = locale.labels.unavailableDate,
            write = { locale.format(it, locale.inputPattern) },
            read = { text, finished -> readDates(text, locale.inputPattern, 1, latestYear(today, max).takeIf { finished || hasShortYear(locale.inputPattern) })?.single() },
            isEnabled = { it in min..max && isDateEnabled(it) },
        ),
        modifier = modifier,
        enabled = enabled,
        isError = isError,
        errorDescription = errorDescription,
        onErrorChange = onErrorChange,
        panelWidth = cellSize() * 7,
        icon = { CalendarIcon() },
    ) { panel ->
        val state = rememberKuiCalendarState((value ?: today).yearMonth)
        LaunchedEffect(state) { state.requestFocus(panel.byKeyboard) }
        KuiCalendar(
            selected = value,
            onSelectedChange = { panel.pick(it, true) },
            today = today,
            modifier = Modifier.fillMaxWidth(),
            state = state,
            min = min,
            max = max,
            isDateEnabled = isDateEnabled,
            locale = locale,
        )
    }
}

/** Whether a year has two digits, so that these are all there will be. */
internal fun hasShortYear(pattern: String): Boolean = partsOf(pattern).any { (letter, text) -> letter == 'y' && text.length == 2 }

/** The last year that two digits can mean. Birthdays are longer ago than plans are ahead. */
internal fun latestYear(today: KuiDate, max: KuiDate): Int = minOf(today.year + 20, max.year)

/**
 * Reads [count] dates in numbers, in the order of [pattern] or with the year first. Whatever is
 * between the numbers does not matter, and eight digits need nothing.
 *
 * @param latestYear the last year that two digits can mean, or `null` to read only years with four.
 * @return `null` when the text is something else.
 */
internal fun readDates(text: String, pattern: String, count: Int, latestYear: Int?): List<KuiDate>? =
    readNumbers(text, pattern, count, latestYear)?.map { KuiDate.orNull(it['y'] ?: 0, it['M'] ?: 0, it['d'] ?: 0) ?: return null }

/** The year, month, and day of each of [count] dates, as far as [pattern] has them. They may not exist. */
internal fun readNumbers(text: String, pattern: String, count: Int, latestYear: Int?): List<Map<Char, Int>>? {
    val order = partsOf(pattern).mapNotNull { (letter, _) ->
        when (letter) {
            'y', 'u' -> 'y'
            'M', 'L' -> 'M'
            'd' -> 'd'
            else -> null
        }
    }.joinToString("")
    val others = (order.length - 1) * 2

    var numbers = numbersIn(text).flatMap { if (it.length == (others + 4) * count) it.chunked(others + 4) else listOf(it) }
    if (numbers.size == count) {
        numbers = numbers.flatMap { digits ->
            val yearLength = digits.length - others
            if (yearLength != 4 && (yearLength != 2 || latestYear == null)) return null
            var at = 0
            order.map { digits.substring(at, at + if (it == 'y') yearLength else 2).also { part -> at += part.length } }
        }
    }
    if (numbers.size != count * order.length) return null
    return numbers.chunked(order.length).map { parts ->
        // A year first is read as year, month, day unless the pattern itself starts with the year.
        val letters = if (parts[0].length == 4 && !order.startsWith('y')) "yMd".filter { it in order } else order
        letters.toList().zip(parts).associate { (letter, digits) ->
            val number = digits.toIntOrNull() ?: return null
            letter to when {
                letter != 'y' || digits.length == 4 -> number
                latestYear != null && digits.length <= 2 -> latestYear - (latestYear - number).mod(100)
                else -> return null
            }
        }
    }
}

/** The numbers in a text, with the digits 0 to 9 whatever they were written with. */
internal fun numbersIn(text: String): List<String> =
    text.map { char -> char.digitToIntOrNull()?.digitToChar() ?: ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }

@Composable
internal fun CalendarIcon() {
    val color = LocalKuiContentColor.current
    Canvas(Modifier.size(LocalKuiControlSizes.current.icon)) {
        // Drawn on 24 units, like the icons around it.
        scale(size.width / 24f, Offset.Zero) {
            val stroke = Stroke(2f, cap = StrokeCap.Round)
            drawRoundRect(color, Offset(3f, 4f), Size(18f, 18f), CornerRadius(2f), stroke)
            drawLine(color, Offset(3f, 10f), Offset(21f, 10f), 2f)
            drawLine(color, Offset(8f, 2f), Offset(8f, 6f), 2f, StrokeCap.Round)
            drawLine(color, Offset(16f, 2f), Offset(16f, 6f), 2f, StrokeCap.Round)
        }
    }
}
