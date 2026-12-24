package dev.kui.tasks

import kotlinx.coroutines.*
import kotlin.test.*

class SyncControllerTest {
    private val store = TaskStore(MemoryStore()) { 10L }
    private val calls = mutableListOf<List<Task>>()
    private val release = CompletableDeferred<Unit>()
    private val client = object : SyncClient {
        override suspend fun createAccount() = SyncKey("test")
        override suspend fun sync(syncKey: String, since: Long, changedLists: List<TaskList>, changedTasks: List<Task>): SyncResult {
            calls.add(changedTasks)
            release.await()
            return SyncResult(since + 100, changedLists, changedTasks)
        }
    }

    @Test fun startupAndEditsAreSerializedAndChangesAreCoalesced() = runBlocking {
        val sync = SyncController(store, client, this)
        store.setSyncKey("test")
        val task = store.addTask("first")
        sync.changed(store.state.value)
        yield()
        assertTrue(sync.busy)
        sync.sync()
        store.updateTask(task.copy(title = "second"))
        sync.changed(store.state.value)
        store.updateTask(task.copy(title = "final"))
        sync.changed(store.state.value)
        assertEquals(1, calls.size)
        release.complete(Unit)
        withTimeout(6000) {
            while (calls.size < 2 || sync.busy) delay(20)
        }
        assertEquals(listOf("first", "final"), calls.map { it.single().title })
        assertEquals(200L, store.state.value.lastSyncAt)
        assertFalse(sync.busy)
        assertNull(sync.error)
    }

    @Test fun handlesCreationAndOfflineFailureWithoutDiscardingLocalChanges() = runBlocking {
        val sync = SyncController(store, client, this)
        sync.changed(store.state.value)
        assertTrue(calls.isEmpty())
        store.addTask("local")
        release.completeExceptionally(IllegalStateException("offline"))
        sync.sync(create = true)
        yield()
        assertEquals("test", store.state.value.syncKey)
        assertEquals("local", store.state.value.tasks.single().title)
        assertEquals(0L, store.state.value.lastSyncAt)
        assertNotNull(sync.error)
        assertFalse(sync.busy)
    }
}
