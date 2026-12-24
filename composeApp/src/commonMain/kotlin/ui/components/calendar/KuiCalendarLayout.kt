package dev.kui.ui.components.calendar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.kui.ui.components.button.KuiButton
import dev.kui.ui.components.button.KuiButtonText
import dev.kui.ui.components.button.KuiButtonVariant
import dev.kui.ui.components.iconbutton.KuiIconButton
import dev.kui.ui.components.iconbutton.KuiIconButtonVariant
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiControlSizes
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.LocalKuiTypography
import dev.kui.ui.theme.kuiFocusRing

private const val Weeks = 6
private const val YearsShown = 12
private const val ChoiceColumns = 3

/** How a day is drawn and what a screen reader says about it. */
internal class DayLook(
    val enabled: Boolean,
    val selected: Boolean,
    val inRange: Boolean = false,
    val isStart: Boolean = false,
    val isEnd: Boolean = false,
)

/**
 * What all calendars share: the title, the days, and the months and years to choose from.
 *
 * @param start where Tab enters when it is on the screen.
 * @param onPoint the day under the mouse, or the one that the arrow keys have reached.
 * @param onCancel for Escape, or null to leave the key to what is around the calendar.
 */
@Composable
internal fun CalendarLayout(
    state: KuiCalendarState,
    today: KuiDate,
    start: KuiDate?,
    min: KuiDate,
    max: KuiDate,
    months: Int,
    enabled: Boolean,
    locale: KuiDateLocale,
    modifier: Modifier,
    dayOf: (KuiDate) -> DayLook,
    onPick: (KuiDate) -> Unit,
    onPoint: (KuiDate) -> Unit = {},
    onCancel: () -> Boolean = { false },
) {
    require(min <= max) { "The last day $max is before the first one $min" }
    require(months >= 1) { "A calendar cannot show $months months" }
    val cell = cellSize()
    val gap = LocalKuiSpacing.current.xl

    Calendar(state, modifier.width(cell * 7 * months + gap * (months - 1)), months, cell, gap) { count ->
        // Keys can be faster than frames, so they call these again and do not use what was drawn last.
        fun first(): KuiMonth = state.month.coerceIn(min.yearMonth, maxOf(min.yearMonth, max.yearMonth.plusMonths(1 - count)))

        fun current(): KuiDate {
            val page = first()..first().plusMonths(count - 1)
            return state.current?.takeIf { it.yearMonth in page }
                ?: listOfNotNull(start, today).firstOrNull { it.yearMonth in page && it in min..max }
                ?: page.start.firstDay.coerceIn(min, max)
        }

        val shown = first()
        val last = shown.plusMonths(count - 1)

        if (state.view != CalendarView.Days) {
            Choice(state, shown, min.yearMonth, max.yearMonth, enabled, cell, locale) { state.month = it }
            return@Calendar
        }

        val drawn = current()

        fun isEnabled(date: KuiDate) = enabled && date in min..max && dayOf(date).enabled

        fun moveTo(date: KuiDate) {
            val target = date.coerceIn(min, max)
            state.current = target
            if (target.yearMonth < first()) state.month = target.yearMonth
            if (target.yearMonth > first().plusMonths(count - 1)) state.month = target.yearMonth.plusMonths(1 - count)
            onPoint(target)
        }

        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
            repeat(count) { i ->
                val month = shown.plusMonths(i)
                Header(
                    title = locale.format(month),
                    action = locale.labels.chooseMonth,
                    onTitle = { state.show(CalendarView.Months) },
                    enabled = enabled,
                    locale = locale,
                    previous = if (i > 0) null else Step(locale.labels.previousMonth, shown > min.yearMonth) { state.month = shown.plusMonths(-1) },
                    next = if (i < count - 1) null else Step(locale.labels.nextMonth, last < max.yearMonth) { state.month = shown.plusMonths(1) },
                )
            }
        }

        val firstColumn = locale.firstDayOfWeek.ordinal
        KeyboardGrid(
            state = state,
            description = if (count == 1) locale.format(shown) else "${locale.format(shown)}, ${locale.format(last)}",
            current = describe(drawn, dayOf(drawn), today, locale),
            rows = Weeks,
            columns = 7,
            enabled = enabled,
            onKey = { key, shift ->
                val current = current()
                val column = (current.weekday.ordinal - firstColumn).mod(7)
                when (key) {
                    GridKey.Back -> moveTo(current.plusDays(-1))
                    GridKey.Forward -> moveTo(current.plusDays(1))
                    GridKey.Up -> moveTo(current.plusDays(-7))
                    GridKey.Down -> moveTo(current.plusDays(7))
                    GridKey.Start -> moveTo(current.plusDays(-column))
                    GridKey.End -> moveTo(current.plusDays(6 - column))
                    GridKey.PageUp -> moveTo(current.plusMonths(if (shift) -12 else -1))
                    GridKey.PageDown -> moveTo(current.plusMonths(if (shift) 12 else 1))
                    GridKey.Pick -> if (isEnabled(current)) {
                        state.current = current
                        onPick(current)
                    }
                    GridKey.Cancel -> return@KeyboardGrid onCancel()
                }
                true
            },
        ) { showsFocus ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
                repeat(count) { i ->
                    val month = shown.plusMonths(i)
                    val before = (month.firstDay.weekday.ordinal - firstColumn).mod(7)
                    Column(Modifier.weight(1f)) {
                        WeekdayTitles(locale)
                        repeat(Weeks) { week ->
                            Row(Modifier.fillMaxWidth().padding(top = LocalKuiSpacing.current.xs)) {
                                repeat(7) { column ->
                                    val day = week * 7 + column - before + 1
                                    if (day in 1..month.length) {
                                        val date = KuiDate(month.year, month.month, day)
                                        val look = dayOf(date)
                                        Day(
                                            text = locale.format(day),
                                            description = locale.format(date),
                                            details = details(date, look, today, locale),
                                            look = look,
                                            enabled = enabled && look.enabled && date in min..max,
                                            isToday = date == today,
                                            // The band of a range is round where it stops, and at the ends of a week and of the month.
                                            opens = look.isStart || column == 0 || day == 1,
                                            closes = look.isEnd || column == 6 || day == month.length,
                                            showsFocus = showsFocus && date == drawn,
                                            height = cell,
                                            position = CollectionItemInfo(week, 1, column, 1),
                                            onHover = { onPoint(date) },
                                        ) {
                                            state.current = date
                                            onPick(date)
                                        }
                                    } else {
                                        Outside(month.firstDay, day, month.length, count == 1, cell, locale) { date ->
                                            if (isEnabled(date)) {
                                                moveTo(date)
                                                onPick(date)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The months of a year, or the years, in the place of the days and as high as they are. It is also
 * what a month picker shows.
 *
 * @param chosen marked as selected.
 */
@Composable
internal fun ColumnScope.Choice(
    state: KuiCalendarState,
    chosen: KuiMonth?,
    min: KuiMonth,
    max: KuiMonth,
    enabled: Boolean,
    cell: Dp,
    locale: KuiDateLocale,
    goesToDays: Boolean = true,
    isMonthEnabled: (KuiMonth) -> Boolean = { true },
    thisMonth: KuiMonth? = null,
    onMonth: (KuiMonth) -> Unit,
) {
    fun yearNow() = state.month.year.coerceIn(min.year, max.year)

    val year = yearNow()
    val labels = locale.labels

    fun show(year: Int) {
        state.month = KuiMonth(year.coerceIn(min.year, max.year), state.month.month)
    }

    if (state.view == CalendarView.Years) {
        // Always the same twelve, so that a year is found again in the same place.
        fun firstOf(year: Int) = (year - 1) / YearsShown * YearsShown + 1

        val first = firstOf(year)
        var reached by remember { mutableStateOf(year) }
        ChoiceGrid(
            state = state,
            title = "${locale.format(first)} – ${locale.format((first + YearsShown - 1).coerceAtMost(9999))}",
            action = if (goesToDays) labels.chooseDay else labels.chooseMonth,
            onTitle = { state.show(if (goesToDays) CalendarView.Days else CalendarView.Months) },
            enabled = enabled,
            locale = locale,
            previous = Step(labels.previousYears, first > min.year) { show(year - YearsShown) },
            next = Step(labels.nextYears, first + YearsShown - 1 < max.year) { show(year + YearsShown) },
            cell = cell,
            names = List(YearsShown) { locale.format(first + it) },
            descriptions = null,
            first = first,
            isEnabled = { it in min.year..max.year },
            chosen = chosen?.year?.takeIf { it == year },
            marked = null,
            current = { yearNow().let { if (firstOf(reached) == firstOf(it)) reached else it } },
            onCurrent = {
                reached = it.coerceIn(min.year, max.year)
                if (firstOf(reached) != firstOf(yearNow())) show(reached)
            },
            page = YearsShown,
        ) {
            show(it)
            state.show(CalendarView.Months)
        }
    } else {
        fun monthOf(index: Int) = KuiMonth(index / 12, index % 12 + 1)

        var reached by remember { mutableStateOf(state.month) }
        ChoiceGrid(
            state = state,
            title = locale.format(year),
            action = labels.chooseYear,
            onTitle = { state.show(CalendarView.Years) },
            enabled = enabled,
            locale = locale,
            previous = Step(labels.previousYear, year > min.year) { show(year - 1) },
            next = Step(labels.nextYear, year < max.year) { show(year + 1) },
            cell = cell,
            names = locale.shortMonths,
            descriptions = List(12) { locale.format(KuiMonth(year, it + 1)) },
            first = KuiMonth(year, 1).index,
            isEnabled = { monthOf(it).let { month -> month in min..max && isMonthEnabled(month) } },
            chosen = chosen?.index,
            marked = thisMonth?.index,
            current = { (if (reached.year == yearNow()) reached else KuiMonth(yearNow(), state.month.month).coerceIn(min, max)).index },
            onCurrent = {
                reached = monthOf(it.coerceIn(min.index, max.index))
                show(reached.year)
            },
            page = 12,
        ) {
            onMonth(monthOf(it))
            if (goesToDays) state.show(CalendarView.Days)
        }
    }
}

/**
 * @param first the number of the first cell. [chosen], [marked], [current], and the functions count from
 *   the same start and not within the page, because keys can turn the page before it is drawn.
 */
@Composable
private fun ColumnScope.ChoiceGrid(
    state: KuiCalendarState,
    title: String,
    action: String,
    onTitle: () -> Unit,
    enabled: Boolean,
    locale: KuiDateLocale,
    previous: Step,
    next: Step,
    cell: Dp,
    names: List<String>,
    descriptions: List<String>?,
    first: Int,
    isEnabled: (Int) -> Boolean,
    chosen: Int?,
    marked: Int?,
    current: () -> Int,
    onCurrent: (Int) -> Unit,
    page: Int,
    onPick: (Int) -> Unit,
) {
    val rows = names.size / ChoiceColumns
    val gap = LocalKuiSpacing.current.xs
    val drawn = current()
    Row(Modifier.fillMaxWidth()) { Header(title, action, onTitle, enabled, locale, previous, next) }
    KeyboardGrid(
        state = state,
        description = title,
        current = (descriptions ?: names)[drawn - first],
        rows = rows,
        columns = ChoiceColumns,
        enabled = enabled,
        onKey = { key, _ ->
            val current = current()
            val column = (current - first).mod(ChoiceColumns)
            when (key) {
                GridKey.Back -> onCurrent(current - 1)
                GridKey.Forward -> onCurrent(current + 1)
                GridKey.Up -> onCurrent(current - ChoiceColumns)
                GridKey.Down -> onCurrent(current + ChoiceColumns)
                GridKey.Start -> onCurrent(current - column)
                GridKey.End -> onCurrent(current - column + ChoiceColumns - 1)
                GridKey.PageUp -> onCurrent(current - page)
                GridKey.PageDown -> onCurrent(current + page)
                GridKey.Pick -> if (isEnabled(current)) onPick(current)
                GridKey.Cancel -> return@KeyboardGrid false
            }
            true
        },
    ) { showsFocus ->
        // As high as the titles of the weekdays and six weeks.
        Column(Modifier.height(titleHeight() + (cell + gap) * Weeks), Arrangement.SpaceBetween) {
            for (row in 0 until rows) {
                Row(Modifier.fillMaxWidth().padding(top = gap).weight(1f), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
                    for (column in 0 until ChoiceColumns) {
                        val index = row * ChoiceColumns + column
                        val number = first + index
                        Day(
                            text = names[index],
                            description = descriptions?.get(index) ?: names[index],
                            details = null,
                            look = DayLook(enabled = true, selected = number == chosen),
                            enabled = enabled && isEnabled(number),
                            isToday = number == marked,
                            opens = true,
                            closes = true,
                            showsFocus = showsFocus && number == drawn,
                            height = cell,
                            position = CollectionItemInfo(row, 1, column, 1),
                            onHover = {},
                        ) { onPick(number) }
                    }
                }
            }
        }
    }
}

/** Remembers how the calendar was used last, and works out how many months fit. */
@Composable
internal fun Calendar(state: KuiCalendarState, modifier: Modifier, months: Int, cell: Dp, gap: Dp, content: @Composable ColumnScope.(count: Int) -> Unit) {
    val pointer = remember { booleanArrayOf(false) }
    val root = modifier
        .onFocusChanged {
            state.hasFocus = it.hasFocus
            if (it.hasFocus && !pointer[0] && !state.refocuses) state.byKeyboard = true
        }
        .onPreviewKeyEvent {
            state.byKeyboard = true
            false
        }
        .pointerInput(state) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Press) state.byKeyboard = false
                    pointer[0] = event.changes.any { it.pressed }
                }
            }
        }
    val spacing = Arrangement.spacedBy(LocalKuiSpacing.current.sm)
    if (months == 1) {
        Column(root, spacing) { content(1) }
    } else {
        BoxWithConstraints(root) {
            // A little narrower is still fine: the days share what there is.
            val count = ((maxWidth + gap) / (cell * 7 + gap) + 0.1f).toInt().coerceIn(1, months)
            Column(verticalArrangement = spacing) { content(count) }
        }
    }
}

/** The height of a day, which grows with the text. */
@Composable
internal fun cellSize(): Dp {
    val text = with(LocalDensity.current) { LocalKuiTypography.current.body.lineHeight.toDp() }
    return maxOf(LocalKuiControlSizes.current.medium, text + LocalKuiSpacing.current.xs)
}

@Composable
private fun titleHeight(): Dp = with(LocalDensity.current) { LocalKuiTypography.current.caption.lineHeight.toDp() } + LocalKuiSpacing.current.xs

/** A button that goes to the previous or the next page. */
internal class Step(val name: String, val enabled: Boolean, val onClick: () -> Unit)

@Composable
internal fun RowScope.Header(title: String, action: String, onTitle: () -> Unit, enabled: Boolean, locale: KuiDateLocale, previous: Step?, next: Step?) {
    val space = LocalKuiControlSizes.current.medium
    // Large text can take two lines. Every title leaves room for them, so that nothing below moves with the next month.
    val longest = remember(locale) { (1..12).map { locale.format(KuiMonth(2000, it)) }.maxBy { it.length } }
    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun Arrow(step: Step?, forward: Boolean) {
            if (step == null) {
                Box(Modifier.size(space))
            } else {
                KuiIconButton(step.name, step.onClick, variant = KuiIconButtonVariant.Ghost, enabled = enabled && step.enabled) { Chevron(if (forward) Pointing.Forward else Pointing.Back) }
            }
        }
        Arrow(previous, forward = false)
        Box(Modifier.weight(1f), Alignment.Center) {
            KuiButton(
                onClick = onTitle,
                modifier = Modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                    onClick(label = action, action = null)
                },
                variant = KuiButtonVariant.Ghost,
                enabled = enabled,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(LocalKuiSpacing.current.xs), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f, fill = false), Alignment.Center) {
                        Box(Modifier.clearAndSetSemantics { }.onlyHeight()) { KuiButtonText(longest) }
                        KuiButtonText(title)
                    }
                    Chevron(Pointing.Down)
                }
            }
        }
        Arrow(next, forward = true)
    }
}

/** Takes the height of the content, and neither draws it nor takes its width. */
private fun Modifier.onlyHeight(): Modifier = layout { measurable, constraints ->
    val height = measurable.measure(constraints).height
    layout(0, height) { }
}

@Composable
private fun WeekdayTitles(locale: KuiDateLocale) {
    val style = LocalKuiTypography.current.caption.copy(color = LocalKuiColors.current.mutedForeground)
    // Every day says its weekday, so a screen reader does not need these.
    Row(Modifier.fillMaxWidth().height(titleHeight()).clearAndSetSemantics { }) {
        repeat(7) { column ->
            Box(Modifier.weight(1f), Alignment.TopCenter) {
                BasicText(locale.weekdayTitles[(locale.firstDayOfWeek.ordinal + column) % 7], style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
            }
        }
    }
}

@Composable
private fun RowScope.Day(
    text: String,
    description: String,
    details: String?,
    look: DayLook,
    enabled: Boolean,
    isToday: Boolean,
    opens: Boolean,
    closes: Boolean,
    showsFocus: Boolean,
    height: Dp,
    position: CollectionItemInfo,
    onHover: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = LocalKuiColors.current
    val radius = LocalKuiRadius.current.md
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    LaunchedEffect(hovered) { if (hovered) onHover() }

    val shape = RoundedCornerShape(radius)
    val fill = when {
        look.selected -> colors.primary
        (hovered || pressed) && enabled -> if (look.inRange) colors.border else colors.accent
        else -> Color.Transparent
    }
    val content = if (look.selected) colors.primaryForeground else if (look.inRange) colors.accentForeground else colors.foreground
    val opening = if (opens) radius else 0.dp
    val closing = if (closes) radius else 0.dp
    val band = RoundedCornerShape(topStart = opening, topEnd = closing, bottomEnd = closing, bottomStart = opening)
    Box(
        modifier = Modifier
            .weight(1f)
            // Above its neighbors, which would cover the ring.
            .zIndex(if (showsFocus) 1f else 0f)
            .height(height)
            .background(if (look.inRange) colors.accent else Color.Transparent, band)
            .kuiFocusRing(visible = showsFocus, color = colors.ring, cornerRadius = radius)
            .background(fill.copy(alpha = if (enabled) fill.alpha else fill.alpha / 2), shape)
            .then(if (isToday && !look.selected) Modifier.border(1.dp, colors.input, shape) else Modifier)
            // The whole grid has the focus.
            .focusProperties { canFocus = false }
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                selected = look.selected || look.inRange
                if (details != null) stateDescription = details
                collectionItemInfo = position
            },
        contentAlignment = Alignment.Center,
    ) {
        Label(text, content.copy(alpha = if (enabled || look.selected) content.alpha else content.alpha / 2), if (isToday) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** A day before the first or after the last one of a month, for the mouse. Its own month has it for everyone else. */
@Composable
private fun RowScope.Outside(first: KuiDate, day: Int, length: Int, visible: Boolean, height: Dp, locale: KuiDateLocale, onClick: (KuiDate) -> Unit) {
    val target = first.plusDays(day - 1)
    // Before the year 1 and after 9999 there is nothing.
    val exists = target.yearMonth != first.yearMonth
    if (!visible || !exists) {
        Box(Modifier.weight(1f).height(height))
        return
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .height(height)
            .focusProperties { canFocus = false }
            .clickable(remember { MutableInteractionSource() }, indication = null) { onClick(target) }
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Label(locale.format(target.day), LocalKuiColors.current.mutedForeground.copy(alpha = 0.6f), FontWeight.Normal)
    }
}

@Composable
private fun Label(text: String, color: Color, weight: FontWeight) {
    val style: TextStyle = LocalKuiTypography.current.body
    BasicText(text, style = style.copy(color = color, fontWeight = weight), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
}

private enum class GridKey { Back, Forward, Up, Down, Start, End, PageUp, PageDown, Pick, Cancel }

/** One stop for Tab, in which [onKey] moves a mark. */
@Composable
private fun KeyboardGrid(
    state: KuiCalendarState,
    description: String,
    current: String,
    rows: Int,
    columns: Int,
    enabled: Boolean,
    onKey: (key: GridKey, shift: Boolean) -> Boolean,
    content: @Composable (showsFocus: Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val requests = state.requests
    var served by remember { mutableStateOf(0) }
    LaunchedEffect(state.view, requests) {
        if (state.refocuses || requests != served) {
            served = requests
            state.grid.requestFocus()
            withFrameNanos { }
            state.refocuses = false
        }
    }

    Box(
        Modifier
            .semantics {
                contentDescription = description
                collectionInfo = CollectionInfo(rows, columns)
                if (focused) stateDescription = current
            }
            .onKeyEvent { event ->
                if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return@onKeyEvent false
                val key = when (event.key) {
                    Key.DirectionLeft -> if (rtl) GridKey.Forward else GridKey.Back
                    Key.DirectionRight -> if (rtl) GridKey.Back else GridKey.Forward
                    Key.DirectionUp -> GridKey.Up
                    Key.DirectionDown -> GridKey.Down
                    Key.MoveHome -> GridKey.Start
                    Key.MoveEnd -> GridKey.End
                    Key.PageUp -> GridKey.PageUp
                    Key.PageDown -> GridKey.PageDown
                    Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter -> GridKey.Pick
                    Key.Escape -> GridKey.Cancel
                    else -> return@onKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) onKey(key, event.isShiftPressed) else key != GridKey.Cancel
            }
            .focusRequester(state.grid)
            .focusable(enabled, source)
            .pointerInput(state) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        // A finger does not take the focus, so the keyboard of a phone stays.
                        if (event.type == PointerEventType.Press && event.changes.any { it.type == PointerType.Mouse }) state.grid.requestFocus()
                    }
                }
            },
    ) { content(focused && state.byKeyboard) }
}

/** What a screen reader says for a day besides its date. */
private fun details(date: KuiDate, look: DayLook, today: KuiDate, locale: KuiDateLocale): String? = listOfNotNull(
    locale.labels.today.takeIf { date == today },
    locale.labels.rangeStart.takeIf { look.isStart },
    locale.labels.rangeEnd.takeIf { look.isEnd },
).takeIf { it.isNotEmpty() }?.joinToString(", ")

private fun describe(date: KuiDate, look: DayLook, today: KuiDate, locale: KuiDateLocale): String =
    listOfNotNull(locale.format(date), details(date, look, today, locale)).joinToString(", ")

private enum class Pointing { Back, Forward, Down }

@Composable
private fun Chevron(pointing: Pointing) {
    val color = LocalKuiContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val turn = when (pointing) {
            Pointing.Down -> 90f
            Pointing.Forward -> if (layoutDirection == LayoutDirection.Ltr) 0f else 180f
            Pointing.Back -> if (layoutDirection == LayoutDirection.Ltr) 180f else 0f
        }
        rotate(turn) {
            val path = Path().apply {
                moveTo(6.dp.toPx(), 4.dp.toPx())
                lineTo(10.dp.toPx(), 8.dp.toPx())
                lineTo(6.dp.toPx(), 12.dp.toPx())
            }
            drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
