package dev.kui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.button.*
import dev.kui.ui.components.calendar.*
import dev.kui.ui.components.icon.*
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.components.timepicker.KuiTime
import dev.kui.ui.components.timepicker.format
import dev.kui.ui.components.surface.KuiSurface
import dev.kui.ui.theme.*
import kotlinx.datetime.*
import kotlin.time.Instant

internal val chineseLocale = KuiDateLocale(
    months = (1..12).map { "${it}月" }, weekdays = "一二三四五六日".map { "周$it" },
    weekdayTitles = "一二三四五六日".map { it.toString() }, firstDayOfWeek = KuiWeekday.Monday,
    monthPattern = "yyyy'年'MMMM", datePattern = "yyyy'年'MMMM d'日' EEEE", inputPattern = "yyyy-MM-dd",
    timePattern = "HH:mm", amPm = listOf("上午", "下午"),
    labels = KuiCalendarLabels(
        previousMonth = "上月", nextMonth = "下月", previousYear = "上一年", nextYear = "下一年",
        previousYears = "更早年份", nextYears = "更晚年份", chooseDay = "选择日期", chooseMonth = "选择月份",
        chooseYear = "选择年份", today = "今天", openCalendar = "打开日历", chooseDate = "选择日期",
        openMonths = "打开月份", chooseTime = "选择时间", openTimes = "打开时间", hours = "小时", minutes = "分钟",
        halfOfDay = "上午或下午", done = "确定", invalidDate = "请按格式输入日期", invalidTime = "请按格式输入时间",
        unavailableDate = "日期不可用", unavailableTime = "时间不可用",
    ),
)

internal fun Long.day(zone: TimeZone = TimeZone.currentSystemDefault()): KuiDate {
    val date = localDate(zone)
    return when {
        date.year < 1 -> KuiDate.Min
        date.year > 9999 -> KuiDate.Max
        else -> KuiDate(date.year, date.month.ordinal + 1, date.day)
    }
}
internal fun Long.time(zone: TimeZone = TimeZone.currentSystemDefault()): KuiTime {
    val local = Instant.fromEpochMilliseconds(this).toLocalDateTime(zone)
    return KuiTime(local.hour, local.minute)
}
internal fun KuiDate.millis(time: KuiTime = KuiTime.Min, zone: TimeZone = TimeZone.currentSystemDefault()): Long =
    LocalDate(year, month, day).atTime(time.hour, time.minute).toInstant(zone).toEpochMilliseconds()
internal fun KuiDate.label() = chineseLocale.format(this, "MMMMd'日'  EEEE")
internal fun Long.hhmm() = chineseLocale.format(time())

@Composable
internal fun MonthGrid(today: KuiDate, selected: KuiDate, marked: Set<KuiDate>, overdue: Set<KuiDate>, wide: Boolean, select: (KuiDate) -> Unit) {
    val colors = LocalKuiColors.current
    val month = selected.yearMonth
    val offset = selected.copy(day = 1).weekday.ordinal
    val spacing = LocalKuiSpacing.current
    KuiSurface(Modifier.widthIn(max = if (wide) 560.dp else 520.dp).fillMaxWidth().padding(bottom = spacing.lg)) {
        Column(Modifier.padding(spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Hint("${month.year} 年")
                    KuiText("${month.month} 月", variant = KuiTextVariant.Title)
                }
                Action("上个月", KuiIcons.ChevronLeft) { select(selected.plusMonths(-1)) }
                KuiButton({ select(today) }, variant = KuiButtonVariant.Ghost) { KuiButtonText("今天") }
                Action("下个月", KuiIcons.ChevronRight) { select(selected.plusMonths(1)) }
            }
            Row {
                for (name in chineseLocale.weekdayTitles) {
                    Box(Modifier.weight(1f).height(28.dp), Alignment.Center) { Hint(name) }
                }
            }
            for (week in 0 until (offset + month.length + 6) / 7) {
                Row {
                    for (column in 0..6) {
                        val day = week * 7 + column - offset + 1
                        val date = KuiDate.orNull(month.year, month.month, day)
                        if (date == null) {
                            Spacer(Modifier.weight(1f))
                            continue
                        }
                        val active = selected == date
                        val ink = when {
                            active -> colors.primaryForeground
                            date in overdue -> colors.destructive
                            else -> colors.foreground
                        }
                        val shape = RoundedCornerShape(LocalKuiRadius.current.md)
                        Box(Modifier.weight(1f).height(44.dp).selectable(active) { select(date) }.semantics {
                            contentDescription = date.label() + (if (date == today) "，今天" else "") +
                                (if (date in marked) "，有任务" else "") + (if (date in overdue) "，有逾期任务" else "")
                        }, Alignment.Center) {
                            Box(Modifier.size(40.dp).background(if (active) colors.primary else Color.Transparent, shape)
                                .border(1.dp, if (date == today && !active) colors.foreground else Color.Transparent, shape), Alignment.Center) {
                                KuiText(day.toString(), color = ink)
                                if (date in marked) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                                    .size(4.dp).background(ink, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}
