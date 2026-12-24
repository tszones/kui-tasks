package dev.kui.ui.components.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester

/**
 * Which month a calendar shows. [rememberKuiCalendarState] creates one.
 *
 * @param month the month that is shown first.
 */
@Stable
class KuiCalendarState(month: KuiMonth) {
    /** The month that is shown, or the first of them. Set it to go to another one. */
    var month: KuiMonth by mutableStateOf(month)

    /** The day that the arrow keys have reached. */
    internal var current: KuiDate? by mutableStateOf(null)

    internal var view: CalendarView by mutableStateOf(CalendarView.Days)
        private set

    /** Whether the last input was a key, which decides if the focus is drawn. */
    internal var byKeyboard: Boolean by mutableStateOf(true)

    internal val grid = FocusRequester()
    internal var hasFocus = false

    /** The control that was clicked goes away with the old view, and the focus has to go on. */
    internal var refocuses = false

    internal fun show(view: CalendarView) {
        refocuses = hasFocus
        this.view = view
    }

    /** How often the focus was asked for. The days take it when they are there. */
    internal var requests: Int by mutableStateOf(0)
        private set

    /** Moves the focus to the days, for example when a popover with the calendar opens. */
    fun requestFocus() {
        view = CalendarView.Days
        requests++
    }

    /** Moves the focus to what is shown, and draws it only for someone who uses the keyboard. */
    internal fun requestFocus(byKeyboard: Boolean) {
        refocuses = true
        this.byKeyboard = byKeyboard
        requests++
    }

    companion object {
        internal val Saver: Saver<KuiCalendarState, Int> = Saver(
            save = { it.month.index },
            restore = { KuiCalendarState(KuiMonth(it / 12, it % 12 + 1)) },
        )
    }
}

/** Remembers a [KuiCalendarState], also when the app is recreated. */
@Composable
fun rememberKuiCalendarState(month: KuiMonth): KuiCalendarState = rememberSaveable(saver = KuiCalendarState.Saver) { KuiCalendarState(month) }

/** What a calendar shows below its title. */
internal enum class CalendarView { Days, Months, Years }
