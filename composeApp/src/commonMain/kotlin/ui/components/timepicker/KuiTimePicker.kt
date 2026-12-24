package dev.kui.ui.components.timepicker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.button.KuiButton
import dev.kui.ui.components.button.KuiButtonText
import dev.kui.ui.components.calendar.KuiDateLocale
import dev.kui.ui.components.calendar.LocalKuiDateLocale
import dev.kui.ui.components.calendar.cellSize
import dev.kui.ui.components.calendar.partsOf
import dev.kui.ui.components.pickerfield.KuiPickerField
import dev.kui.ui.components.pickerfield.KuiPickerFormat
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiControlSizes
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.LocalKuiTypography
import dev.kui.ui.theme.collectIsFocusVisibleAsState
import dev.kui.ui.theme.kuiFocusRing

private const val RowsShown = 6

/**
 * A text field for a time of the day, with a button that opens the hours and minutes.
 *
 * ```
 * var time by remember { mutableStateOf<KuiTime?>(null) }
 * KuiTimePicker(time, { time = it }, step = 15)
 * ```
 *
 * [KuiDateLocale.timePattern] decides between 12 and 24 hours. A time can be typed in both ways:
 * 9:30, 0930, 21:30, 9:30 pm, or 9p. Alt with the down arrow opens the columns. In them the up and down
 * arrows change the time, the left and right ones go to the next column, and Enter closes them.
 *
 * @param value the chosen time.
 * @param onValueChange called with every other time. It is `null` as long as the text is empty or no
 *   time that can be chosen. When the caller keeps the old time then, the field returns to it once
 *   the focus leaves.
 * @param modifier applied to the text field.
 * @param enabled when false, the field is dimmed and cannot be focused or opened.
 * @param isError draws the border in [dev.kui.ui.theme.KuiColors.destructive], for reasons of the caller.
 * @param errorDescription what accessibility services announce while [isError] is true.
 * @param onErrorChange called with the message when the text is no time that can be chosen, and with
 *   `null` when that is over.
 * @param step the minutes from one time to the next, a part of an hour such as 5, 15, or 30. Others
 *   cannot be typed either.
 * @param min the first time that can be chosen.
 * @param max the last time that can be chosen.
 * @param isTimeEnabled whether a time can be chosen, for example not at noon.
 * @param locale how times are written, and all words.
 */
@Composable
fun KuiTimePicker(
    value: KuiTime?,
    onValueChange: (KuiTime?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    errorDescription: String = "Invalid input",
    onErrorChange: (String?) -> Unit = {},
    step: Int = 1,
    min: KuiTime = KuiTime.Min,
    max: KuiTime = KuiTime.Max,
    isTimeEnabled: (KuiTime) -> Boolean = { true },
    locale: KuiDateLocale = LocalKuiDateLocale.current,
) {
    require(step in 1..60 && 60 % step == 0) { "An hour cannot be divided into steps of $step minutes" }
    val halves = hasHalves(locale.timePattern)
    val hourPattern = partsOf(locale.timePattern).firstOrNull { (letter, _) -> letter != null && letter in "HhKk" }?.second ?: "HH"
    // An example says more than letters: 9:30 AM, 09:30.
    val hint = locale.format(KuiTime(9, 30))

    fun isAllowed(time: KuiTime) = time.minute % step == 0 && time in min..max && isTimeEnabled(time)

    KuiPickerField(
        value = value,
        onValueChange = onValueChange,
        format = KuiPickerFormat(
            hint = hint,
            title = locale.labels.chooseTime,
            open = locale.labels.openTimes,
            invalid = "${locale.labels.invalidTime} $hint",
            unavailable = locale.labels.unavailableTime,
            write = { locale.format(it) },
            read = { text, finished -> readTime(text, locale.amPm, locale.timePattern, finished) },
            isEnabled = ::isAllowed,
            keyboard = if (halves) KeyboardType.Text else KeyboardType.Number,
        ),
        modifier = modifier,
        enabled = enabled,
        isError = isError,
        errorDescription = errorDescription,
        onErrorChange = onErrorChange,
        panelWidth = ColumnWidth * (if (halves) 3 else 2) + LocalKuiSpacing.current.sm * (if (halves) 2 else 1),
        icon = { ClockIcon() },
    ) { panel ->
        val times = (0 until 24 * 60 step step).map(KuiTime::ofMinute).filter(::isAllowed)
        // The half that is shown while there is no time yet.
        var pickedHalf by remember { mutableStateOf((times.firstOrNull()?.hour ?: 0) / 12) }
        val half = if (value != null) value.hour / 12 else pickedHalf

        /** The time that can be chosen and is closest to the one that was meant. */
        fun pick(meant: Int, fits: (KuiTime) -> Boolean) {
            times.filter(fits).minByOrNull { kotlin.math.abs(it.minuteOfDay - meant) }?.let { panel.pick(it, false) }
        }

        val minute = value?.minute ?: 0
        val hours = if (halves) (0..11).map { it + half * 12 } else (0..23).toList()
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { first.requestFocus() }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(LocalKuiSpacing.current.sm)) {
            TimeColumn(
                name = locale.labels.hours,
                texts = hours.map { hour -> locale.format(KuiTime(hour, 0), hourPattern) },
                chosen = value?.let { hours.indexOf(it.hour) } ?: -1,
                isEnabled = { index -> times.any { it.hour == hours[index] } },
                modifier = Modifier.focusRequester(first),
                onEnter = panel.close,
            ) { index -> pick(hours[index] * 60 + minute) { it.hour == hours[index] } }
            val minutes = (0 until 60 step step).toList()
            val hour = value?.hour ?: times.firstOrNull { it.hour / 12 == half }?.hour ?: 0
            TimeColumn(
                name = locale.labels.minutes,
                texts = minutes.map { locale.format(it).padStart(2, locale.digits[0]) },
                chosen = value?.let { minutes.indexOf(it.minute) } ?: -1,
                isEnabled = { index -> times.any { it.hour == hour && it.minute == minutes[index] } },
                onEnter = panel.close,
            ) { index -> pick(hour * 60 + minutes[index]) { it.hour == hour && it.minute == minutes[index] } }
            if (halves) {
                TimeColumn(
                    name = locale.labels.halfOfDay,
                    texts = locale.amPm,
                    chosen = half,
                    isEnabled = { index -> times.any { it.hour / 12 == index } },
                    onEnter = panel.close,
                ) { index ->
                    pickedHalf = index
                    if (value != null) pick(value.minuteOfDay % 720 + index * 720) { it.hour / 12 == index }
                }
            }
        }
        if (!panel.isWide) KuiButton(panel.close, Modifier.fillMaxWidth()) { KuiButtonText(locale.labels.done) }
    }
}

/** One stop for Tab, in which the up and down arrows choose another row at once. */
@Composable
private fun RowScope.TimeColumn(
    name: String,
    texts: List<String>,
    chosen: Int,
    isEnabled: (Int) -> Boolean,
    modifier: Modifier = Modifier,
    onEnter: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val row = cellSize()
    val source = remember { MutableInteractionSource() }
    val focusVisible by source.collectIsFocusVisibleAsState()
    val focusManager = LocalFocusManager.current
    val rowHeight = with(LocalDensity.current) { row.roundToPx() }
    // The chosen row in the middle.
    val scroll = remember { ScrollState(((chosen - RowsShown / 2) * rowHeight + rowHeight / 2).coerceAtLeast(0)) }
    LaunchedEffect(chosen, rowHeight) {
        if (chosen < 0) return@LaunchedEffect
        val top = chosen * rowHeight
        val bottom = top + rowHeight - scroll.viewportSize
        if (scroll.viewportSize > 0) {
            if (top < scroll.value) scroll.scrollTo(top) else if (bottom > scroll.value) scroll.scrollTo(bottom)
        }
    }

    fun move(by: Int) {
        val enabled = texts.indices.filter(isEnabled)
        val next = if (by > 0) enabled.firstOrNull { it > chosen } else enabled.lastOrNull { chosen < 0 || it < chosen }
        if (next != null) onPick(next)
    }

    Box(
        modifier
            .weight(1f)
            .kuiFocusRing(visible = focusVisible, color = LocalKuiColors.current.ring, cornerRadius = LocalKuiRadius.current.md)
            .semantics {
                contentDescription = name
                stateDescription = texts.getOrNull(chosen).orEmpty()
            }
            .onKeyEvent { event ->
                val isDown = event.type == KeyEventType.KeyDown
                when (event.key) {
                    Key.DirectionUp -> if (isDown) move(-1)
                    Key.DirectionDown -> if (isDown) move(1)
                    Key.MoveHome -> if (isDown) texts.indices.firstOrNull(isEnabled)?.let(onPick)
                    Key.MoveEnd -> if (isDown) texts.indices.lastOrNull(isEnabled)?.let(onPick)
                    Key.DirectionLeft -> if (isDown) focusManager.moveFocus(FocusDirection.Left)
                    Key.DirectionRight -> if (isDown) focusManager.moveFocus(FocusDirection.Right)
                    Key.Enter, Key.NumPadEnter, Key.Spacebar -> if (isDown) onEnter()
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable(interactionSource = source),
    ) {
        Column(Modifier.height(row * RowsShown).verticalScroll(scroll).selectableGroup()) {
            texts.forEachIndexed { index, text -> TimeRow(text, index == chosen, isEnabled(index), row) { onPick(index) } }
        }
    }
}

@Composable
private fun TimeRow(text: String, chosen: Boolean, enabled: Boolean, height: Dp, onClick: () -> Unit) {
    val colors = LocalKuiColors.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val content = if (chosen) colors.primaryForeground else colors.foreground
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .background(
                color = if (chosen) colors.primary else if (hovered && enabled) colors.accent else Color.Transparent,
                shape = RoundedCornerShape(LocalKuiRadius.current.md),
            )
            // The whole column has the focus.
            .focusProperties { canFocus = false }
            .clickable(source, indication = null, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { selected = chosen },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = LocalKuiTypography.current.body.copy(color = if (enabled) content else content.copy(alpha = content.alpha / 2)),
            maxLines = 1,
        )
    }
}

@Composable
private fun ClockIcon() {
    val color = LocalKuiContentColor.current
    Canvas(Modifier.size(LocalKuiControlSizes.current.icon)) {
        // Drawn on 24 units, like the icons around it.
        scale(size.width / 24f, Offset.Zero) {
            drawCircle(color, 10f, Offset(12f, 12f), style = Stroke(2f))
            drawLine(color, Offset(12f, 6f), Offset(12f, 12f), 2f, StrokeCap.Round)
            drawLine(color, Offset(12f, 12f), Offset(16f, 14f), 2f, StrokeCap.Round)
        }
    }
}

private val ColumnWidth = 72.dp
