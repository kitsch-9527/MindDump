package com.minddump.app.testclient

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * WebSocket client for the real FNS sync server.
 *
 * Connects to the FNS server at [serverUrl], authenticates via API token,
 * and provides CRUD operations on the server-side notes using the
 * `action|payloadJson` wire format.
 *
 * Protocol flow:
 * 1. Connect: WebSocket upgrade to `/api/user/sync?vault=...&client=...&...`
 * 2. Authorize: Send `Authorization|${token}`, wait for `Authorization|{"code":1,...}`
 * 3. Identify: Send `ClientInfo|{"name":"...","version":"...","type":"..."}`
 * 4. Pull: Send `NoteSync|...`, receive `NoteSyncModify` frames, terminated by `NoteSyncEnd`
 * 5. Push: Send `NoteModify|...`, wait for `NoteModifyAck`
 */

data class RemoteNote(
    val path: String,
    val content: String,
    val mtime: Long,
    val ctime: Long,
)

data class RemotePushResult(
    val success: Boolean,
    val lastTime: Long = 0L,
    val error: String? = null,
)

class FnsRemoteClient(
    private val serverUrl: String = "http://116.196.116.72:9000",
    private val vault: String = "minddmp-test",
    private val token: String = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEsIm5pY2tuYW1lIjoiIiwidG9rZW5JZCI6MTEsIm5vbmNlIjoiNFJPSHJveHdVd25iZUx3VCIsImlzcyI6ImZhc3Qtbm90ZS1zeW5jLXNlcnZpY2UiLCJzdWIiOiJ1c2VyLXRva2VuIiwiZXhwIjoxODEwODg1NjAyLCJuYmYiOjE3NzkzNDk2MDIsImlhdCI6MTc3OTM0OTYwMiwianRpIjoiMSJ9.Vth3ImXSvOgm5mEHybxy3y6Le2OtSl1mWmRl2o8jnOc",
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build(),
    private val clientType: String = "ObsidianPlugin",
    private val clientName: String = "android-test",
    private val clientVersion: String = "1.0",
) {

    private var ws: WebSocket? = null
    private val isConnected = AtomicBoolean(false)

    // Async coordination for the multi-frame protocol
    private val authReceived = CompletableDeferred<Unit>()
    private var pullCompleted: CompletableDeferred<List<RemoteNote>>? = null
    private var pushCompleted: CompletableDeferred<RemotePushResult>? = null
    private val collectedNotes = mutableListOf<RemoteNote>()

    // ---------------------------------------------------------------
    // WebSocket listener — dispatches all inbound frames
    // ---------------------------------------------------------------

    private val wsListener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            // 1. Authorization — raw token in payload (same as production transport)
            webSocket.send("Authorization|$token")
            // 2. ClientInfo — identify this client to the server
            webSocket.send(
                "ClientInfo|{\"name\":\"$clientName\",\"version\":\"$clientVersion\",\"type\":\"$clientType\"}",
            )
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            handleFrame(text)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            isConnected.set(false)
            val ex = t
            if (!authReceived.isCompleted) {
                authReceived.completeExceptionally(ex)
            }
            pullCompleted?.let { if (!it.isCompleted) it.completeExceptionally(ex) }
            pushCompleted?.let { if (!it.isCompleted) it.completeExceptionally(ex) }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            isConnected.set(false)
        }
    }

    // ---------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------

    /**
     * Opens a WebSocket connection to the FNS server, authorizes, and identifies
     * this client. Blocks until the authorization response is received.
     *
     * Performs a GET /api/health probe (with one retry) before establishing the
     * WebSocket — matching production FnsWebSocketTransport behavior.
     *
     * @throws IllegalStateException if health check fails or auth fails
     */
    suspend fun connect() {
        // Health check before WebSocket — matches production transport
        val healthy = healthCheckWithRetry()
        if (!healthy) {
            throw IllegalStateException("fns_health_check_failed")
        }

        val url = buildWsUrl()
        val request = Request.Builder().url(url).build()
        ws = client.newWebSocket(request, wsListener)
        withTimeout(30_000L) { authReceived.await() }
        isConnected.set(true)
    }

    /**
     * Gracefully closes the WebSocket connection.
     */
    suspend fun disconnect() {
        isConnected.set(false)
        ws?.close(1000, "test completed")
        ws = null
    }

    // ---------------------------------------------------------------
    // Health check — matches production FnsWebSocketTransport
    // ---------------------------------------------------------------

    /**
     * Quick health probe: GET /api/health. Accepts 2xx or 404.
     * Uses a short timeout so a dead host fails fast.
     */
    private suspend fun healthCheck(): Boolean = withContext(Dispatchers.IO) {
        val url = "${serverUrl.trimEnd('/')}/api/health"
        val probeClient = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
        try {
            val req = Request.Builder().url(url).get().build()
            probeClient.newCall(req).execute().use { res ->
                res.code in 200..299 || res.code == 404
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Calls [healthCheck]; retries once on failure. Matches production
     * healthCheckWithRetry() behaviour.
     */
    private suspend fun healthCheckWithRetry(): Boolean {
        var ok = healthCheck()
        if (!ok) {
            ok = healthCheck()
        }
        return ok
    }

    /**
     * Sends a [NoteSync] frame to pull all remote notes.
     *
     * The server responds with zero or more [NoteSyncModify] frames
     * (one per remote note), terminated by a [NoteSyncEnd] frame.
     *
     * @return list of [RemoteNote] parsed from [NoteSyncModify] frames
     * @throws IllegalStateException if not connected
     */
    suspend fun pullAllNotes(): List<RemoteNote> {
        check(isConnected.get()) { "Not connected — call connect() first" }

        val ctx = java.util.UUID.randomUUID().toString()
        val payload = JSONObject()
            .put("context", ctx)
            .put("vault", vault)
            .put("lastTime", 0L)
            .put("notes", org.json.JSONArray())
            .toString()

        synchronized(collectedNotes) { collectedNotes.clear() }
        pullCompleted = CompletableDeferred()

        ws?.send("NoteSync|$payload")

        return withTimeout(30_000L) { pullCompleted!!.await() }
    }

    /**
     * Pushes a note to the server by sending a [NoteModify] frame.
     *
     * The payload includes path, content, timestamps, path hash, content hash,
     * and a `baseHashMissing` flag indicating this is a new remote note
     * (matching the production [FnsPushProcessor] format).
     *
     * @param path vault-relative path (e.g. `MindDump/mindump-20260521.md`)
     * @param content JotBlock-formatted markdown content
     * @param mtime modification timestamp in epoch millis (default: now)
     * @return [RemotePushResult] indicating success/failure
     * @throws IllegalStateException if not connected
     */
    suspend fun pushNote(
        path: String,
        content: String,
        mtime: Long = System.currentTimeMillis(),
    ): RemotePushResult {
        check(isConnected.get()) { "Not connected — call connect() first" }
        val ctime = mtime
        val pathHash = fnsPathHash(path)
        val contentHash = fnsContentHash(content)

        val payload = JSONObject()
            .put("vault", vault)
            .put("ctime", ctime)
            .put("mtime", mtime)
            .put("path", path)
            .put("pathHash", pathHash)
            .put("content", content)
            .put("contentHash", contentHash)
            .put("baseHashMissing", true)
            .toString()

        pushCompleted = CompletableDeferred()
        ws?.send("NoteModify|$payload")

        return withTimeout(30_000L) { pushCompleted!!.await() }
    }

    /**
     * Deletes a remote note by pushing empty content for the given path.
     *
     * The server treats a [NoteModify] with empty content as a deletion
     * (the note's blocks are removed during pull processing).
     *
     * @param path vault-relative path of the note to delete
     * @return [RemotePushResult] indicating success/failure
     */
    suspend fun deleteNote(path: String): RemotePushResult {
        return pushNote(path, "", System.currentTimeMillis())
    }

    // ---------------------------------------------------------------
    // Frame handling
    // ---------------------------------------------------------------

    /**
     * Parses an inbound `action|payloadJson` text frame and dispatches
     * to the appropriate handler.
     */
    private fun handleFrame(text: String) {
        val sep = text.indexOf('|')
        if (sep < 0) return
        val action = text.substring(0, sep)
        val payloadJson = text.substring(sep + 1)

        when (action) {
            "Authorization" -> handleAuthorization(payloadJson)
            "NoteSyncModify" -> handleNoteSyncModify(payloadJson)
            "NoteSyncEnd" -> handleNoteSyncEnd(payloadJson)
            "NoteModifyAck" -> handleNoteModifyAck(payloadJson)
            // FileSync / FileSyncEnd — silently consumed (not tracked here)
        }
    }

    private fun handleAuthorization(payloadJson: String) {
        if (authReceived.isCompleted) return
        try {
            val json = JSONObject(payloadJson)
            val code = json.optInt("code", 0)
            val status = json.optBoolean("status", false)
            if ((code in 1..299) || status) {
                authReceived.complete(Unit)
            } else {
                authReceived.completeExceptionally(
                    IllegalStateException("FNS auth rejected code=$code"),
                )
            }
        } catch (e: Exception) {
            if (!authReceived.isCompleted) {
                authReceived.completeExceptionally(e)
            }
        }
    }

    private fun handleNoteSyncModify(payloadJson: String) {
        try {
            val data = JSONObject(payloadJson).optJSONObject("data")
            if (data != null) {
                val note = RemoteNote(
                    path = data.optString("path", ""),
                    content = data.optString("content", ""),
                    mtime = data.optLong("mtime", 0L),
                    ctime = data.optLong("ctime", 0L),
                )
                synchronized(collectedNotes) { collectedNotes.add(note) }
            }
        } catch (_: Exception) {
            // Malformed frame — skip
        }
    }

    private fun handleNoteSyncEnd(payloadJson: String) {
        pullCompleted?.let { deferred ->
            if (deferred.isCompleted) return
            synchronized(collectedNotes) {
                deferred.complete(collectedNotes.toList())
            }
        }
    }

    private fun handleNoteModifyAck(payloadJson: String) {
        val deferred = pushCompleted ?: return
        if (deferred.isCompleted) return
        try {
            val obj = JSONObject(payloadJson)
            val data = obj.optJSONObject("data")
            val hasError = data?.optInt("code", 0)?.let { it >= 300 } ?: false
            if (hasError) {
                deferred.complete(
                    RemotePushResult(
                        success = false,
                        error = data?.optString("msg") ?: "push_rejected",
                    ),
                )
            } else {
                deferred.complete(
                    RemotePushResult(
                        success = true,
                        lastTime = data?.optLong("lastTime", 0L) ?: 0L,
                    ),
                )
            }
        } catch (e: Exception) {
            if (!deferred.isCompleted) {
                deferred.completeExceptionally(e)
            }
        }
    }

    // ---------------------------------------------------------------
    // URL builder
    // ---------------------------------------------------------------

    /**
     * Builds the WebSocket URL matching the FNS sync endpoint format:
     * `ws://{host}/api/user/sync?vault=...&client=...&clientName=...&clientVersion=...&lang=zh-CN&count=1&_=TIMESTAMP`
     */
    private fun buildWsUrl(): String {
        val base = serverUrl.trimEnd('/')
        val wsScheme = if (base.startsWith("https")) "wss" else "ws"
        val host = base.removePrefix("http://").removePrefix("https://")
        val params = listOf(
            "vault=$vault",
            "client=$clientType",
            "clientName=$clientName",
            "clientVersion=$clientVersion",
            "lang=zh-CN",
            "count=1",
            "_=${System.currentTimeMillis()}",
        )
        return "$wsScheme://$host/api/user/sync?${params.joinToString("&")}"
    }

    companion object {
        /**
         * FNS 32-bit string hash matched to `EncodeHash32` in the server.
         * Iterates UTF-16 code units: `hash = (hash shl 5) - hash + codeUnit`.
         */
        fun fnsPathHash(path: String): String {
            var hash = 0
            for (i in path.indices) {
                hash = (hash shl 5) - hash + path[i].code
            }
            return hash.toString()
        }

        fun fnsContentHash(content: String): String = fnsPathHash(content)
    }
}
