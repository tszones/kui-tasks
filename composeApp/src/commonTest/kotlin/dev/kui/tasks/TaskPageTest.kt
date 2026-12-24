package dev.kui.tasks

import dev.kui.ui.components.calendar.KuiDate
import dev.kui.ui.components.timepicker.KuiTime
import kotlin.test.*

class TaskPageTest {
    private val today = KuiDate(2026, 12, 24)
    private val now = today.millis(KuiTime(10, 30))
    private val store = TaskStore(MemoryStore()) { now }

    @Test fun dateOnlyIsDueThroughTheWholeLocalDay() {
        val task = assertNotNull(store.quickAdd("散步", INBOX_ID, today, now))
        assertEquals(task, store.state.value.todayTasks(now).single())
        assertFalse(task.overdue(now))
        assertTrue(task.overdue(today.plusDays(1).millis()))
        assertTrue(task.copy(dueAt = today.millis(KuiTime(10, 29))).overdue(now))
        assertFalse(task.copy(dueAt = now).overdue(now))
        assertFalse(task.copy(completed = true).overdue(today.plusDays(1).millis()))
    }

    @Test fun quickAddRespectsExplicitDateAndListAndFallsBackToCurrentList() {
        val list = store.addList("生活")
        val rent = assertNotNull(store.quickAdd("明天 9:00 交房租 !高 #家 @生活", INBOX_ID, today, now))
        assertEquals(list.id, rent.listId)
        assertEquals(today.plusDays(1).millis(KuiTime(9, 0)), rent.dueAt)
        assertEquals(3, rent.priority)
        assertEquals(listOf("家"), rent.tags)
        val other = assertNotNull(store.quickAdd("随手记 @不存在", list.id, null, now))
        assertEquals(list.id, other.listId)
        assertNull(other.dueAt)
        assertNull(store.quickAdd("明天 !高 #家", INBOX_ID, today, now))
        assertEquals(2, store.state.value.tasks.size)
    }

    @Test fun searchIncludesNotesAndTags() {
        val task = store.addTask("Review", notes = "Friday", tags = listOf("Design"))
        assertTrue(task.matches("VIEW"))
        assertTrue(task.matches("fri"))
        assertTrue(task.matches("#design"))
        assertTrue(task.matches("sig"))
        assertFalse(task.matches("tomorrow"))
    }
}
