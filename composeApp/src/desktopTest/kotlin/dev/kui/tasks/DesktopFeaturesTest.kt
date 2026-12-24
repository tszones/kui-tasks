package dev.kui.tasks

import androidx.compose.ui.input.key.Key
import dev.kui.ui.components.toast.KuiToasterState
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShortcutMappingTest {
    private fun map(
        key: Key, ctrl: Boolean = false, meta: Boolean = false, shift: Boolean = false, alt: Boolean = false,
    ) = shortcutAction(key, ctrl, meta, shift, alt)

    @Test fun primaryShortcuts() {
        assertEquals(ShortcutAction.QuickAdd, map(Key.N, ctrl = true))
        assertEquals(ShortcutAction.QuickAdd, map(Key.N, meta = true))
        assertEquals(ShortcutAction.Search, map(Key.F, ctrl = true))
        assertEquals(ShortcutAction.Today, map(Key.One, ctrl = true))
        assertEquals(ShortcutAction.Upcoming, map(Key.Two, ctrl = true))
        assertEquals(ShortcutAction.Calendar, map(Key.Three, ctrl = true))
        assertEquals(ShortcutAction.Lists, map(Key.Four, ctrl = true))
        assertEquals(ShortcutAction.SearchPage, map(Key.Five, ctrl = true))
        assertEquals(ShortcutAction.CompleteDetail, map(Key.Enter, ctrl = true))
        assertEquals(ShortcutAction.CompleteDetail, map(Key.NumPadEnter, meta = true))
        assertEquals(ShortcutAction.Undo, map(Key.Z, ctrl = true))
        assertEquals(ShortcutAction.Quit, map(Key.Q, ctrl = true))
    }

    @Test fun plainKeysAndConflictsAreNotStolen() {
        assertNull(map(Key.N))
        assertNull(map(Key.F))
        assertNull(map(Key.One))
        assertNull(map(Key.Z))
        assertNull(map(Key.Z, ctrl = true, shift = true))
        assertNull(map(Key.N, ctrl = true, alt = true))
    }

    @Test fun standaloneKeys() {
        assertEquals(ShortcutAction.Close, map(Key.Escape))
        assertEquals(ShortcutAction.Help, map(Key.F1))
        assertEquals(ShortcutAction.Maximize, map(Key.F11))
    }
}

class ReminderPlannerTest {
    private fun task(
        id: String, remindAt: Long?, completed: Boolean = false, deleted: Boolean = false,
    ) = Task(
        id = id, listId = INBOX_ID, title = id, remindAt = remindAt, completed = completed,
        createdAt = 1, updatedAt = 1, deleted = deleted,
    )

    @Test fun overdueReminderFiresOnceAndSkipsFutureCompletedDeleted() {
        val now = 1_000L
        val planner = ReminderPlanner()
        val state = AppState(
            tasks = listOf(
                task("overdue", 500),
                task("future", 2_000),
                task("done", 500, completed = true),
                task("deleted", 500, deleted = true),
                task("none", null),
            ),
        )
        assertEquals(listOf("overdue"), planner.due(state, now).map { it.id })
        assertTrue(planner.due(state, now).isEmpty())
        assertTrue(planner.due(state, 1_999).isEmpty())
        assertEquals(listOf("future"), planner.due(state, 2_000).map { it.id })
        assertTrue(planner.due(state, 3_000).isEmpty())
    }

    @Test fun completedBeforeDueNeverFires() {
        val planner = ReminderPlanner()
        val pending = task("soon", 1_000)
        assertEquals(listOf("soon"), planner.due(AppState(tasks = listOf(pending)), 1_000).map { it.id })
        val done = task("soon", 1_000, completed = true)
        assertTrue(ReminderPlanner().due(AppState(tasks = listOf(done)), 1_000).isEmpty())
        val deleted = task("soon", 1_000, deleted = true)
        assertTrue(ReminderPlanner().due(AppState(tasks = listOf(deleted)), 1_000).isEmpty())
    }

    @Test fun persistedKeysAvoidRepeatAndNewRemindAtFires() {
        val planner = ReminderPlanner()
        val original = task("a", 500)
        assertEquals(1, planner.due(AppState(tasks = listOf(original)), 1_000).size)
        val restored = ReminderPlanner(planner.snapshot())
        assertTrue(restored.due(AppState(tasks = listOf(original)), 1_000).isEmpty())
        val moved = original.copy(remindAt = 600)
        assertEquals(listOf("a"), restored.due(AppState(tasks = listOf(moved)), 1_000).map { it.id })
        assertTrue(restored.due(AppState(tasks = listOf(moved)), 1_000).isEmpty())
    }
}

class TaskTransferTest {
    private val inbox = TaskList(INBOX_ID, "收集箱", icon = "inbox", updatedAt = 1)
    private val work = TaskList("work", "工作", updatedAt = 20, order = 1)
    private val rent = Task(
        "a", INBOX_ID, "交房租", dueAt = 50, priority = 3, tags = listOf("家"), createdAt = 2, updatedAt = 10,
    )
    private val done = Task(
        "b", "work", "已办", completed = true, completedAt = 11, createdAt = 3, updatedAt = 11,
    )
    private val state = AppState(
        lists = listOf(inbox, work), tasks = listOf(rent, done), syncKey = "secret",
        themeMode = "dark", closeToTray = false,
    )

    @Test fun backupRoundTripAndCorruptFiles() {
        val encoded = TaskTransfer.encodeBackup(state, 999)
        assertTrue(encoded.contains("\"schemaVersion\": 1"))
        assertTrue(encoded.contains("\"exportedAt\": 999"))
        assertEquals(state, TaskTransfer.decodeBackup(encoded))
        assertEquals(state, TaskTransfer.decodeBackup(stateJson.encodeToString(state)))
        assertFailsWith<IllegalArgumentException> { TaskTransfer.decodeBackup("{not json") }
        assertFailsWith<IllegalArgumentException> { TaskTransfer.decodeBackup("{\"foo\":1}") }
        assertFailsWith<IllegalArgumentException> { TaskTransfer.decodeBackup("[]") }
        assertFailsWith<IllegalArgumentException> {
            TaskTransfer.decodeBackup(encoded.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99"))
        }
        assertFailsWith<IllegalArgumentException> {
            TaskTransfer.decodeBackup(encoded.replace("\"app\": \"Kui Tasks\"", "\"app\": \"Other\""))
        }
    }

    @Test fun importMergesNewerAndPreservesLocalNewerAndSettings() {
        val localKeep = Task("keep", INBOX_ID, "本地新", createdAt = 1, updatedAt = 20)
        val localOlder = Task("update", INBOX_ID, "本地旧", createdAt = 1, updatedAt = 10)
        val current = AppState(
            lists = listOf(inbox), tasks = listOf(localKeep, localOlder), syncKey = "local-key",
            themeMode = "light", closeToTray = true,
        )
        val incoming = AppState(
            lists = listOf(inbox, work),
            tasks = listOf(
                localKeep.copy(title = "导入旧", updatedAt = 15),
                localOlder.copy(title = "导入新", updatedAt = 30),
                Task("new", "work", "新增", createdAt = 1, updatedAt = 5),
                Task("bad", INBOX_ID, "无效优先级", priority = 9, createdAt = 1, updatedAt = 40),
                Task("orphan", "missing", "未知清单", createdAt = 1, updatedAt = 4),
            ),
            syncKey = "remote-key", themeMode = "dark", closeToTray = false,
        )
        val merge = TaskTransfer.mergeImport(current, incoming)
        assertEquals(ImportSummary(addedLists = 1, updatedLists = 0, addedTasks = 2, updatedTasks = 1), merge.summary)
        val titles = merge.state.visibleTasks().associate { it.id to it.title }
        assertEquals(mapOf("keep" to "本地新", "update" to "导入新", "new" to "新增", "orphan" to "未知清单"), titles)
        assertEquals(INBOX_ID, merge.state.visibleTasks().first { it.id == "orphan" }.listId)
        assertEquals("local-key", merge.state.syncKey)
        assertEquals("light", merge.state.themeMode)
        assertTrue(merge.state.closeToTray)
        assertEquals(listOf(INBOX_ID, "work"), merge.state.visibleLists().map { it.id })
    }

    @Test fun importSanitizesCyclesAndRestoresInbox() {
        val cyclicA = Task("a", INBOX_ID, "A", parentId = "b", createdAt = 1, updatedAt = 5)
        val cyclicB = Task("b", INBOX_ID, "B", parentId = "a", createdAt = 1, updatedAt = 5)
        val deletedInbox = inbox.copy(deleted = true, updatedAt = 9)
        val merge = TaskTransfer.mergeImport(
            AppState(),
            AppState(lists = listOf(deletedInbox), tasks = listOf(cyclicA, cyclicB)),
        )
        assertFalse(merge.state.visibleLists().single().deleted)
        assertTrue(merge.state.visibleTasks().all { it.parentId == null })
    }

    @Test fun storeImportCommitsAndCounts() {
        val local = MemoryStore()
        val store = TaskStore(local) { 100 }
        val incoming = AppState(tasks = listOf(Task("x", INBOX_ID, "导入", createdAt = 1, updatedAt = 5)))
        val summary = store.importBackup(incoming)
        assertEquals(1, summary.addedTasks)
        assertEquals("导入", store.state.value.visibleTasks().single().title)
        assertEquals("导入", TaskStore(local).state.value.visibleTasks().single().title)
        val repeat = store.importBackup(incoming)
        assertFalse(repeat.changed)
        assertEquals(0, repeat.addedTasks)
    }

    @Test fun markdownExportGroupsByListAndChecksCompleted() {
        val markdown = TaskTransfer.exportMarkdown(state)
        assertTrue(markdown.startsWith("# Kui Tasks\n"))
        assertTrue(markdown.contains("## 收集箱"))
        assertTrue(markdown.contains("- [ ] 交房租"))
        assertTrue(markdown.contains("## 工作"))
        assertTrue(markdown.contains("- [x] 已办"))
        assertTrue(markdown.indexOf("## 收集箱") < markdown.indexOf("## 工作"))
        assertTrue(markdown.indexOf("- [ ] 交房租") < markdown.indexOf("## 工作"))
    }

    @Test fun dropTextUsesParserPerLineWithLimit() {
        val zone = TimeZone.of("Asia/Shanghai")
        val now = LocalDateTime.parse("2025-12-31T18:30").toInstant(zone).toEpochMilliseconds()
        val result = TaskTransfer.parseDropText(
            "\n买牛奶\n\n明天 9:00 交房租 !高 #家 @生活\n!中\n",
            now = now, zone = zone, max = 50,
        )
        assertEquals(listOf("买牛奶", "交房租"), result.parsed.map { it.title })
        assertEquals(3, result.parsed[1].priority)
        assertEquals(listOf("家"), result.parsed[1].tags)
        assertEquals("生活", result.parsed[1].listNameHint)
        assertEquals(1, result.skipped)
        assertEquals(0, result.truncated)

        val limited = TaskTransfer.parseDropText("a\nb\nc\n", now = now, zone = zone, max = 2)
        assertEquals(listOf("a", "b"), limited.parsed.map { it.title })
        assertEquals(1, limited.truncated)
    }

    @Test fun importQuickTextAddsToMatchingListAndInbox() {
        val zone = TimeZone.of("Asia/Shanghai")
        val now = LocalDateTime.parse("2025-12-31T18:30").toInstant(zone).toEpochMilliseconds()
        val store = TaskStore(MemoryStore()) { now }
        val life = store.addList("生活")
        val result = store.importQuickText(
            "买牛奶\n明天 9:00 交房租 !高 #家 @生活\n@不存在 杂事\n",
            now = now, zone = zone,
        )
        assertEquals(3, result.parsed.size)
        val tasks = store.state.value.visibleTasks()
        assertEquals(3, tasks.size)
        assertEquals(life.id, tasks.first { it.title == "交房租" }.listId)
        assertEquals(3, tasks.first { it.title == "交房租" }.priority)
        assertEquals(listOf("家"), tasks.first { it.title == "交房租" }.tags)
        assertEquals(INBOX_ID, tasks.first { it.title == "买牛奶" }.listId)
        assertEquals(INBOX_ID, tasks.first { it.title == "杂事" }.listId)
        assertNull(tasks.first { it.title == "买牛奶" }.dueAt)
    }
}

class UndoTest {
    @Test fun undoCompletionAndDeletion() {
        val store = TaskStore(MemoryStore()) { 10 }
        val task = store.addTask("任务")
        val beforeComplete = store.state.value
        store.toggleComplete(task.id)
        val afterComplete = store.state.value
        assertTrue(store.state.value.tasks.single().completed)
        store.applyUndo(beforeComplete, afterComplete)
        val undone = store.state.value.tasks.single()
        assertFalse(undone.completed)
        assertNull(undone.completedAt)
        assertTrue(undone.updatedAt > afterComplete.tasks.single().updatedAt)

        val parent = store.addTask("父")
        val child = store.addTask("子", parentId = parent.id)
        val beforeDelete = store.state.value
        store.deleteTask(parent.id)
        val afterDelete = store.state.value
        assertTrue(store.state.value.visibleTasks().none { it.id == parent.id || it.id == child.id })
        store.applyUndo(beforeDelete, afterDelete)
        assertEquals(3, store.state.value.visibleTasks().size)
    }

    @Test fun undoKeepsEditsMadeAfterTheAction() {
        val store = TaskStore(MemoryStore()) { 10 }
        val first = store.addTask("A")
        val second = store.addTask("B")
        val before = store.state.value
        store.toggleComplete(first.id)
        val after = store.state.value
        store.updateTask(second.copy(title = "B2"))
        store.applyUndo(before, after)
        assertEquals("B2", store.state.value.visibleTasks().first { it.id == second.id }.title)
        assertFalse(store.state.value.visibleTasks().first { it.id == first.id }.completed)

        val store2 = TaskStore(MemoryStore()) { 10 }
        val a = store2.addTask("A")
        val before2 = store2.state.value
        store2.toggleComplete(a.id)
        val after2 = store2.state.value
        store2.updateTask(store2.state.value.tasks.single().copy(title = "A2"))
        store2.applyUndo(before2, after2)
        val current = store2.state.value.tasks.single()
        assertEquals("A2", current.title)
        assertTrue(current.completed)
    }

    @Test fun undoControllerShowsUndoAndOnlyOnce() {
        val store = TaskStore(MemoryStore()) { 10 }
        val task = store.addTask("任务")
        val toaster = KuiToasterState()
        val undo = UndoController(store, toaster)
        undo.toggleComplete(task)
        assertTrue(store.state.value.tasks.single().completed)
        assertTrue(undo.undo())
        assertFalse(store.state.value.tasks.single().completed)
        assertFalse(undo.undo())
    }

    @Test fun closeToTrayPersistsAndDefaultsOn() {
        val local = MemoryStore()
        val store = TaskStore(local) { 10 }
        assertTrue(store.state.value.closeToTray)
        store.setCloseToTray(false)
        assertFalse(store.state.value.closeToTray)
        assertFalse(TaskStore(local).state.value.closeToTray)
    }
}
