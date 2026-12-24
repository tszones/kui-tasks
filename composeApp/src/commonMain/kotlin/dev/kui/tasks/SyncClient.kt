package dev.kui.tasks

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

@Serializable
data class SyncKey(val syncKey: String)

@Serializable
internal data class SyncRequest(val since: Long, val lists: List<TaskList>, val tasks: List<Task>)

@Serializable
data class SyncResult(val now: Long, val lists: List<TaskList>, val tasks: List<Task>)

interface SyncClient {
    suspend fun createAccount(): SyncKey
    suspend fun sync(syncKey: String, since: Long, changedLists: List<TaskList>, changedTasks: List<Task>): SyncResult

    suspend fun sync(state: AppState): SyncResult = sync(
        requireNotNull(state.syncKey) { "Set a sync key first" }, state.lastSyncAt,
        state.lists.filter { it.updatedAt > state.lastSyncAt },
        state.tasks.filter { it.updatedAt > state.lastSyncAt },
    )
}

class KtorSyncClient(
    baseUrl: String = "https://tasks.tszones.com",
    private val http: HttpClient = HttpClient(OkHttp) { followRedirects = false },
) : SyncClient, AutoCloseable {
    private val api = baseUrl.trimEnd('/') + "/api/v1"

    override suspend fun createAccount(): SyncKey {
        val response = http.post("$api/account") { expectSuccess = true }
        return stateJson.decodeFromString<SyncKey>(response.bodyAsText()).also { require(it.syncKey.isNotBlank()) }
    }

    override suspend fun sync(
        syncKey: String, since: Long, changedLists: List<TaskList>, changedTasks: List<Task>,
    ): SyncResult {
        require(syncKey.isNotBlank())
        val response = http.post("$api/sync") {
            expectSuccess = true
            header("X-Sync-Key", syncKey)
            contentType(ContentType.Application.Json)
            setBody(stateJson.encodeToString(SyncRequest(since, changedLists, changedTasks)))
        }
        return stateJson.decodeFromString(response.bodyAsText())
    }

    override fun close() = http.close()
}

object SyncMerge {
    /** A change made during the request must still be sent after advancing the cursor. */
    fun merge(local: AppState, result: SyncResult, sent: AppState = local): AppState {
        require(result.now >= local.lastSyncAt)
        val lists = mergeById(local.lists, result.lists, sent.lists, TaskList::id, TaskList::updatedAt, result.now) {
            it.copy(updatedAt = result.now + 1)
        }
        val tasks = mergeById(local.tasks, result.tasks, sent.tasks, Task::id, Task::updatedAt, result.now) {
            it.copy(updatedAt = result.now + 1)
        }
        return local.copy(lists = lists, tasks = tasks, lastSyncAt = result.now)
    }

    private fun <T : Any> mergeById(
        local: List<T>, remote: List<T>, sent: List<T>, id: (T) -> String,
        updatedAt: (T) -> Long, cursor: Long, markPending: (T) -> T,
    ): List<T> {
        val before = sent.associateBy(id)
        val merged = local.associateByTo(linkedMapOf(), id)
        for (incoming in remote) {
            val existing = merged[id(incoming)]
            if (existing == null || updatedAt(incoming) >= updatedAt(existing)) merged[id(incoming)] = incoming
        }
        for (item in local) {
            if (merged[id(item)] === item && item != before[id(item)] && updatedAt(item) <= cursor) {
                merged[id(item)] = markPending(item)
            }
        }
        return merged.values.toList()
    }
}
