package dev.kui.tasks

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class MemoryStore : LocalStore {
    private var saved: String? = null
    override fun load() = saved
    override fun save(json: String) { saved = json }
}

class TaskStoreTest {
    private val local = MemoryStore()
    private val store = TaskStore(local) { 10L }
    private val state get() = store.state.value

    @Test fun roundTrip() {
        val list = store.addList("工作", "#226699", "flag")
        val task = store.addTask("起草", list.id, notes = "备注", dueAt = 18, remindAt = 17,
            priority = 2, tags = listOf("文案"), repeat = "weekly")
        store.renameList(list.id, "项目")
        store.updateTask(task.copy(title = "发布"))
        store.setTheme("dark", "blue")
        store.setSyncKey(" key ")
        assertEquals("项目", state.visibleLists().last().name)
        assertEquals("发布", state.listTasks(list.id).single().title)
        assertEquals("key", state.syncKey)
        assertEquals(state, TaskStore(local).state.value)
    }

    @Test fun completionTracksTime() {
        val task = store.addTask("办事")
        store.toggleComplete(task.id)
        val done = state.completed().single()
        assertEquals(11L, done.completedAt)
        assertEquals(11L, done.updatedAt)
        store.toggleComplete(task.id)
        assertTrue(state.completed().isEmpty())
        assertNull(state.tasks.single().completedAt)
        assertEquals(12L, state.tasks.single().updatedAt)
    }

    @Test fun deleteListMovesTasks() {
        val list = store.addList("购物")
        val parent = store.addTask("超市", list.id)
        val child = store.addTask("水果", list.id, parentId = parent.id)
        store.deleteList(list.id)
        assertEquals(INBOX_ID, state.visibleLists().single().id)
        assertTrue(state.lists.last().deleted)
        assertEquals(2, state.listTasks(INBOX_ID).size)
        assertEquals(child.id, state.subtasks(parent.id).single().id)
        assertTrue(state.tasks.all { it.updatedAt > child.updatedAt })
        assertFailsWith<IllegalArgumentException> { store.deleteList(INBOX_ID) }
    }

    @Test fun deleteDescendants() {
        val first = store.addTask("first")
        val second = store.addTask("second", parentId = first.id)
        val third = store.addTask("third", parentId = second.id)
        val other = store.addTask("keep")
        assertFailsWith<IllegalArgumentException> { store.updateTask(first.copy(parentId = third.id)) }
        store.deleteTask(first.id)
        assertEquals(listOf(other), state.visibleTasks())
        assertEquals(3, state.tasks.count { it.deleted && it.updatedAt == 11L })
        assertEquals(state, TaskStore(local).state.value)
    }

    @Test fun localCalendarAcrossDst() {
        val zone = TimeZone.of("America/New_York")
        fun at(date: String) = LocalDateTime.parse(date).toInstant(zone).toEpochMilliseconds()
        val now = at("2025-03-09T12:00")
        store.addTask("overdue", dueAt = at("2025-03-08T23:59"))
        store.addTask("today", dueAt = at("2025-03-09T00:00"))
        store.addTask("tomorrow", dueAt = at("2025-03-10T00:00"))
        store.addTask("seven", dueAt = at("2025-03-15T23:59"))
        store.addTask("outside", dueAt = at("2025-03-16T00:00"))
        store.addTask("no date")
        store.toggleComplete(store.addTask("done", dueAt = now).id)
        store.deleteTask(store.addTask("deleted", dueAt = now).id)
        assertEquals(listOf("overdue", "today"), state.todayTasks(now, zone).map { it.title })
        assertEquals(listOf("today", "tomorrow", "seven"), state.upcoming(now, 7, zone).map { it.title })
        assertEquals("今天 12:00", formatDueAt(now, now, zone))
        assertEquals("明天", formatDueAt(at("2025-03-10T00:00"), now, zone))
        assertEquals("周六 23:59", formatDueAt(at("2025-03-15T23:59"), now, zone))
        assertEquals("3月16日", formatDueAt(at("2025-03-16T00:00"), now, zone))
    }

    @Test fun saveFailureDoesNotPublish() {
        val failing = TaskStore(object : LocalStore {
            override fun load() = null
            override fun save(json: String) = error("disk full")
        })
        assertFailsWith<IllegalStateException> { failing.addTask("task") }
        assertFalse(failing.state.value.tasks.isNotEmpty())
    }
}
