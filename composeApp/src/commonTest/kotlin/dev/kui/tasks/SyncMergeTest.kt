package dev.kui.tasks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SyncMergeTest {
    private val list = TaskList("work", "工作", updatedAt = 10)
    private val task = Task("t", list.id, "本地", createdAt = 2, updatedAt = 10)
    private val local = AppState(lists = listOf(list), tasks = listOf(task), syncKey = "key", lastSyncAt = 5)

    @Test fun newerWinsAndAddsNewIds() {
        val newList = list.copy(name = "项目", updatedAt = 11)
        val older = task.copy(title = "旧", updatedAt = 9)
        val another = task.copy(id = "t2")
        val merged = SyncMerge.merge(local, SyncResult(20, listOf(newList), listOf(older, another)))
        assertEquals(local.copy(lists = listOf(newList), tasks = listOf(task, another), lastSyncAt = 20), merged)
    }

    @Test fun tombstonesSurviveStaleUpdates() {
        val deletedList = list.copy(deleted = true, updatedAt = 12)
        val deletedTask = task.copy(deleted = true, updatedAt = 13)
        val deleted = SyncMerge.merge(local, SyncResult(15, listOf(deletedList), listOf(deletedTask)))
        val merged = SyncMerge.merge(deleted, SyncResult(20, listOf(list), listOf(task)))
        assertTrue(merged.visibleLists().isEmpty())
        assertTrue(merged.visibleTasks().isEmpty())
        assertEquals(deletedTask, merged.tasks.single())
        assertEquals(deletedList, merged.lists.single())
    }

    @Test fun equalVersionUsesServerAndRepeatingIsSafe() {
        val result = SyncResult(20, emptyList(), listOf(task.copy(title = "服务端")))
        val merged = SyncMerge.merge(local, result)
        assertEquals("服务端", merged.tasks.single().title)
        assertEquals(merged, SyncMerge.merge(merged, result))
    }

    @Test fun concurrentEditRemainsPending() {
        val edited = task.copy(title = "新", updatedAt = 12)
        val current = local.copy(tasks = listOf(edited), themeMode = "dark")
        val merged = SyncMerge.merge(current, SyncResult(20, emptyList(), listOf(task)), local)
        assertEquals(edited.copy(updatedAt = 21), merged.tasks.single())
        assertEquals("dark", merged.themeMode)
    }

    @Test fun rejectsRegressingCursor() {
        assertFailsWith<IllegalArgumentException> { SyncMerge.merge(local, SyncResult(4, emptyList(), emptyList())) }
    }
}
