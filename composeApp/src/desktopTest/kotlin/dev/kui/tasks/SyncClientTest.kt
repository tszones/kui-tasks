package dev.kui.tasks

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncClientTest {
    @Test fun accountAndDeltas() = runBlocking {
        val local = MemoryStore()
        val store = TaskStore(local) { 10L }
        val task = store.addTask("收件")
        val requests = mutableListOf<SyncRequest>()
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            when (request.url.toString()) {
                "https://example.test/api/v1/account" -> {
                    assertNull(request.headers["X-Sync-Key"])
                    respond("""{"syncKey":"mock"}""")
                }
                "https://example.test/api/v1/sync" -> {
                    assertEquals("mock", request.headers["X-Sync-Key"])
                    requests += stateJson.decodeFromString<SyncRequest>(request.body.toByteArray().decodeToString())
                    respond("""{"now":${requests.size * 100},"lists":[],"tasks":[]}""")
                }
                else -> error("Unexpected URL")
            }
        }
        KtorSyncClient("https://example.test/", HttpClient(engine)).use { client ->
            store.setSyncKey(client.createAccount().syncKey)
            store.sync(client)
            store.deleteTask(task.id)
            store.sync(client)
            store.sync(client)
        }
        assertEquals(SyncRequest(0, AppState().lists, listOf(task)), requests[0])
        assertEquals(SyncRequest(100, emptyList(), listOf(task.copy(deleted = true, updatedAt = 101))), requests[1])
        assertEquals(SyncRequest(200, emptyList(), emptyList()), requests[2])
        assertEquals(300L, TaskStore(local).state.value.lastSyncAt)
        store.setSyncKey("other")
        assertEquals(0L, store.state.value.lastSyncAt)
    }

    @Test fun rejectedKeyDoesNotAdvanceCursor() = runBlocking {
        val store = TaskStore(MemoryStore())
        val engine = MockEngine { respond("{}", HttpStatusCode.Unauthorized) }
        KtorSyncClient(http = HttpClient(engine)).use { client ->
            assertFailsWith<IllegalArgumentException> { store.sync(client) }
            assertTrue(engine.requestHistory.isEmpty())
            store.setSyncKey("invalid")
            val before = store.state.value
            assertFailsWith<ClientRequestException> { store.sync(client) }
            assertEquals(before, store.state.value)
        }
    }
}
