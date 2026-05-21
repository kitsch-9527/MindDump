package com.minddump.app.testserver

import android.util.Log
import com.minddump.core.sync.ws.FnsWsTransport
import com.minddump.core.sync.ws.RealFnsWebSocketTransport
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.util.Collections
import java.util.concurrent.TimeUnit

/**
 * Mock FNS server for androidTest.
 *
 * Simulates the FNS sync protocol over a single [MockWebServer] that handles both
 * the HTTP health check (`GET /api/health`) and the WebSocket connection upgrade
 * to the sync endpoint (`GET /api/user/sync`).
 *
 * ## Wire protocol
 *
 * All WebSocket text frames use the FNS pipe-delimited format:
 * ```
 * action|payloadJson
 * ```
 * where `action` is the frame type (e.g. `NoteSyncModify`) and `payloadJson` is the
 * JSON body. The first pipe character separates the two parts.
 *
 * ## Scenario-based responses
 *
 * Call [setScenario] before initiating sync to control what the mock server sends
 * during the `NoteSync` / `FileSync` pull phase:
 *
 * | Scenario | Pull behaviour |
 * |---|---|
 * | [FnsScenario.EMPTY] | Empty pull (no capsules) |
 * | [FnsScenario.PULL_THREE_CAPSULES] | Sends three capsules via `NoteSyncModify` |
 * | [FnsScenario.PULL_WITH_ATTACHMENT] | Sends capsule-3 (journal with image ref) |
 * | [FnsScenario.BIDIRECTIONAL] | Sends capsules 1-2 (server data available) |
 * | [FnsScenario.SERVER_PUSH] | Server proactively pushes a capsule |
 * | [FnsScenario.SERVER_ERROR] | Sends a `NoteSyncEnd` with error code |
 * | [FnsScenario.RECONNECT] | Empty pull (test reconnect logic) |
 */
class MockFnsServer(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder().build(),
) {

    private val server = MockWebServer()

    private var scenario: FnsScenario = FnsScenario.EMPTY
    private val receivedPushPayloads: MutableList<String> =
        Collections.synchronizedList(mutableListOf())
    private val receivedPushJson: MutableList<String> =
        Collections.synchronizedList(mutableListOf())

    private var started = false
    private var currentWs: WebSocket? = null

    // ---------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------

    /**
     * The base URL that test settings should use as [com.minddump.core.settings.TriggerSettings.fnsServerUrl].
     * The transport uses this URL for both the HTTP health check and the WebSocket connection.
     */
    val localUrl: String
        get() = "http://127.0.0.1:${server.port}"

    /**
     * Starts the mock server and queues default responses.
     *
     * Response queue order:
     * 1. HTTP 200 for `GET /api/health`
     * 2. WebSocket upgrade for `GET /api/user/sync?…`
     *
     * After the WS upgrade, all further frames travel through the [WebSocketListener].
     */
    fun start() {
        if (started) return
        started = true

        // 1. Health check — the transport probes GET {baseUrl}/api/health
        //    before initiating the WebSocket connection.
        server.enqueue(MockResponse().setResponseCode(200))

        // 2. WebSocket upgrade — the transport connects to
        //    ws://{baseUrl}/api/user/sync?vault=…&client=…&clientName=…&…
        server.enqueue(
            MockResponse().withWebSocketUpgrade(
                object : WebSocketListener() {

                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        currentWs = webSocket
                        Log.d(TAG, "onOpen handshakeCode=${response.code}")
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        Log.v(TAG, "onMessage len=${text.length} preview=${text.take(120)}")
                        dispatchWsMessage(webSocket, text)
                    }

                    override fun onFailure(
                        webSocket: WebSocket,
                        t: Throwable,
                        response: Response?,
                    ) {
                        Log.w(TAG, "onFailure ${t.javaClass.simpleName}: ${t.message}")
                        if (currentWs === webSocket) currentWs = null
                    }

                    override fun onClosed(
                        webSocket: WebSocket,
                        code: Int,
                        reason: String,
                    ) {
                        Log.d(TAG, "onClosed code=$code reason=$reason")
                        if (currentWs === webSocket) currentWs = null
                    }

                    override fun onClosing(
                        webSocket: WebSocket,
                        code: Int,
                        reason: String,
                    ) {
                        Log.d(TAG, "onClosing code=$code reason=$reason")
                    }
                },
            ),
        )

        server.start(0)
        Log.i(TAG, "started port=${server.port}")
    }

    /**
     * Gracefully stops the mock server and closes any active WebSocket.
     */
    fun stop() {
        if (!started) return
        started = false
        currentWs?.close(1000, "test completed")
        currentWs = null
        server.shutdown()
        Log.i(TAG, "stopped")
    }

    /** Selects the scenario for the next [NoteSync] pull phase. */
    fun setScenario(scenario: FnsScenario) {
        this.scenario = scenario
    }

    /** Returns the raw `payloadJson` strings of all `NoteModify` frames received. */
    fun receivedPushes(): List<String> = receivedPushPayloads.toList()

    /** Alias for [receivedPushes]. */
    fun receivedPushContents(): List<String> = receivedPushJson.toList()

    /**
     * Creates a [FnsWsTransport] (a [RealFnsWebSocketTransport]) configured to use the
     * shared [okHttpClient]. The test is responsible for wiring this transport into
     * the [com.minddump.core.sync.core.FnsSyncOrchestrator] and for setting
     * `fnsServerUrl = mockServer.localUrl` on [TriggerSettings][com.minddump.core.settings.TriggerSettings].
     */
    fun createTransport(): FnsWsTransport {
        return RealFnsWebSocketTransport(okHttpClient)
    }

    /**
     * Enqueues a raw HTTP [MockResponse] for any subsequent HTTP request to the server
     * (e.g. a health-check retry). Responses are consumed from the queue in FIFO order.
     */
    fun enqueueHttpResponse(code: Int = 200, body: String = "OK") {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    /** Clears all recorded push payloads. Call in @Before to avoid cross-test contamination. */
    fun resetReceivedPushes() {
        receivedPushPayloads.clear()
        receivedPushJson.clear()
    }

    /**
     * Non-blocking request peek. Returns the next HTTP request if one arrived within
     * [timeoutMs], or `null` otherwise.
     */
    fun takeHttpRequest(timeoutMs: Long = 0): RecordedRequest? =
        server.takeRequest(timeoutMs, TimeUnit.MILLISECONDS)

    // ---------------------------------------------------------------
    // WS frame dispatch
    // ---------------------------------------------------------------

    /**
     * Dispatches an incoming WS text frame. The wire format is `action|payloadJson`.
     * Splits on the first pipe character.
     */
    private fun dispatchWsMessage(webSocket: WebSocket, message: String) {
        val sep = message.indexOf('|')
        if (sep < 0) {
            Log.w(TAG, "malformed_frame (no pipe) message=${message.take(100)}")
            return
        }
        val action = message.substring(0, sep)
        val payloadJson = message.substring(sep + 1)

        when (action) {
            "Authorization" -> onAuthorization(webSocket, payloadJson)
            "ClientInfo" -> onClientInfo(webSocket, payloadJson)
            "NoteSync" -> onNoteSync(webSocket, payloadJson)
            "FileSync" -> onFileSync(webSocket, payloadJson)
            "NoteModify" -> onNoteModify(webSocket, payloadJson)
            "FileUploadCheck" -> onFileUploadCheck(webSocket, payloadJson)
            "FileUpload" -> Log.v(TAG, "FileUpload (binary chunk — no-op)")
            "ping" -> webSocket.send("pong|{}")
            "heartbeat" -> webSocket.send("pong|{}")
            else -> Log.d(TAG, "unhandled_action=$action payloadLen=${payloadJson.length}")
        }
    }

    // ---------------------------------------------------------------
    // Protocol message handlers
    // ---------------------------------------------------------------

    /**
     * Handles `Authorization|token` from the client.
     * Responds with `Authorization|{"code":1,"status":true}` to signal a successful login.
     * The transport waits for this response before sending NoteSync/FileSync.
     */
    private fun onAuthorization(webSocket: WebSocket, payloadJson: String) {
        Log.d(TAG, "Authorization received tokenLen=${payloadJson.length}")
        webSocket.send("Authorization|{\"code\":1,\"status\":true}")
    }

    /**
     * Handles `ClientInfo|{…}` — no response needed; the transport proceeds to
     * sending NoteSync and FileSync after receiving the auth confirmation.
     */
    private fun onClientInfo(webSocket: WebSocket, payloadJson: String) {
        Log.v(TAG, "ClientInfo received len=${payloadJson.length}")
    }

    /**
     * Handles `NoteSync|{…}` from the client.
     * Sends `NoteSyncModify` frames (per scenario) followed by a `NoteSyncEnd` frame.
     */
    private fun onNoteSync(webSocket: WebSocket, payloadJson: String) {
        Log.d(TAG, "NoteSync received scenario=$scenario payloadLen=${payloadJson.length}")

        when (scenario) {
            FnsScenario.PULL_THREE_CAPSULES -> {
                for (id in FnsScenarioData.pullThreeCapsuleIds) {
                    sendNoteSyncModify(
                        webSocket = webSocket,
                        capsuleId = id,
                        path = "Jots/Test/mindump-20260520.md",
                        mtime = 1716184800000L,
                    )
                }
                sendNoteSyncEnd(webSocket, 1716184800000L)
            }

            FnsScenario.PULL_WITH_ATTACHMENT -> {
                for (id in FnsScenarioData.pullWithAttachmentCapsuleIds) {
                    sendNoteSyncModify(
                        webSocket = webSocket,
                        capsuleId = id,
                        path = "Jots/Test/mindump-20260520.md",
                        mtime = 1716184800000L,
                    )
                }
                sendNoteSyncEnd(webSocket, 1716184800000L)
            }

            FnsScenario.BIDIRECTIONAL -> {
                for (id in FnsScenarioData.bidirectionalServerIds) {
                    sendNoteSyncModify(
                        webSocket = webSocket,
                        capsuleId = id,
                        path = "Jots/Test/mindump-20260520.md",
                        mtime = 1716184800000L,
                    )
                }
                sendNoteSyncEnd(webSocket, 1716184800000L)
            }

            FnsScenario.SERVER_PUSH -> {
                sendNoteSyncModify(
                    webSocket = webSocket,
                    capsuleId = "capsule-1",
                    path = "Jots/Test/mindump-20260520.md",
                    mtime = 1716184800000L,
                )
                sendNoteSyncEnd(webSocket, 1716184800000L)
            }

            FnsScenario.SERVER_ERROR -> {
                // Send one modify then close the connection to simulate a server crash
                sendNoteSyncModify(
                    webSocket = webSocket,
                    capsuleId = "capsule-1",
                    path = "Jots/Test/mindump-20260520.md",
                    mtime = 1716184800000L,
                )
                webSocket.close(1011, "Internal error")
            }

            FnsScenario.EMPTY,
            FnsScenario.PUSH_ONE_CAPSULE,
            FnsScenario.RECONNECT -> {
                sendNoteSyncEnd(webSocket, 0L)
            }
        }
    }

    /**
     * Handles `FileSync|{…}` from the client.
     * Sends a `FileSyncEnd` frame with the cursor for the current scenario.
     */
    private fun onFileSync(webSocket: WebSocket, payloadJson: String) {
        Log.d(TAG, "FileSync received scenario=$scenario payloadLen=${payloadJson.length}")

        val lastCursor = when (scenario) {
            FnsScenario.PULL_THREE_CAPSULES -> 1716184800000L
            FnsScenario.PULL_WITH_ATTACHMENT -> 1716184800000L
            FnsScenario.BIDIRECTIONAL -> 1716184800000L
            FnsScenario.SERVER_PUSH -> 1716184800000L
            else -> 0L
        }
        webSocket.send("FileSyncEnd|{\"data\":{\"lastFileSyncTime\":$lastCursor}}")
    }

    /**
     * Handles `NoteModify|{…}` from the client (push).
     * Records the push payload and sends a `NoteModifyAck`.
     */
    private fun onNoteModify(webSocket: WebSocket, payloadJson: String) {
        receivedPushPayloads.add(payloadJson)

        when (scenario) {
            FnsScenario.SERVER_ERROR -> {
                webSocket.send("NoteModifyAck|{\"data\":{\"code\":500,\"msg\":\"Push rejected\"}}")
            }
            else -> {
                receivedPushJson.add(payloadJson)
                val mtime = extractJsonLong(payloadJson, "mtime")
                    ?: System.currentTimeMillis()
                webSocket.send("NoteModifyAck|{\"data\":{\"lastTime\":$mtime}}")
            }
        }
    }

    /**
     * Handles `FileUploadCheck|{…}` from the client (attachment upload handshake).
     * Echoes the path back so the attachment transfer receives a `FileUploadAck`
     * which completes the handshake with [SkipAck][com.minddump.core.sync.core.UploadCheckResult.SkipAck].
     */
    private fun onFileUploadCheck(webSocket: WebSocket, payloadJson: String) {
        val path = extractJsonString(payloadJson, "path") ?: ""
        Log.d(TAG, "FileUploadCheck path=$path")
        webSocket.send("FileUploadAck|{\"data\":{\"path\":\"$path\"}}")
    }

    // ---------------------------------------------------------------
    // Frame building helpers
    // ---------------------------------------------------------------

    /**
     * Sends a `NoteSyncModify` frame simulating a remote jot file modification.
     *
     * Wire format:
     * ```
     * NoteSyncModify|{"data":{"path":"…","content":"…","mtime":…,"ctime":…}}
     * ```
     */
    private fun sendNoteSyncModify(
        webSocket: WebSocket,
        capsuleId: String,
        path: String,
        mtime: Long,
    ) {
        val content = FnsScenarioData.jotForCapsuleId(capsuleId)
        val escapedContent = jsonEscape(content)
        val payload =
            """{"data":{"path":"$path","content":"$escapedContent","mtime":$mtime,"ctime":$mtime}}"""
        webSocket.send("NoteSyncModify|$payload")
        Log.v(TAG, "sent NoteSyncModify capsuleId=$capsuleId path=$path")
    }

    /**
     * Sends a `NoteSyncEnd` frame to signal the end of the note sync pull phase.
     *
     * Wire format:
     * ```
     * NoteSyncEnd|{"data":{"lastTime":…}}
     * ```
     */
    private fun sendNoteSyncEnd(webSocket: WebSocket, lastTime: Long) {
        webSocket.send("NoteSyncEnd|{\"data\":{\"lastTime\":$lastTime}}")
        Log.v(TAG, "sent NoteSyncEnd lastTime=$lastTime")
    }

    // ---------------------------------------------------------------
    // JSON helpers
    // ---------------------------------------------------------------

    /**
     * Escapes a string for safe embedding in a JSON string value.
     *
     * Handles: backslash, double-quote, newline, carriage-return, tab,
     * form-feed, backspace, and controls below 0x20.
     */
    private fun jsonEscape(s: String): String {
        val out = StringBuilder(s.length + 16)
        for (ch in s) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '' -> out.append("\\f")
                '' -> out.append("\\b")
                else -> {
                    if (ch.code in 0..0x1f) {
                        out.append("\\u")
                        out.append(String.format("%04x", ch.code))
                    } else {
                        out.append(ch)
                    }
                }
            }
        }
        return out.toString()
    }

    /**
     * Extracts a named string field from a JSON payload using regex.
     * Finds both `"field":"value"` and `"field": "value"` patterns.
     */
    private fun extractJsonString(payloadJson: String, field: String): String? {
        val regex = Regex("\"$field\"\\s*:\"((?:[^\"\\\\]|\\\\.)*)\"")
        val m = regex.find(payloadJson) ?: return null
        return m.groupValues[1]
    }

    /**
     * Extracts a named numeric field from a JSON payload using regex.
     * Finds `"field":1234` patterns.
     */
    private fun extractJsonLong(payloadJson: String, field: String): Long? {
        val regex = Regex("\"$field\"\\s*:(\\d+)")
        return regex.find(payloadJson)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    companion object {
        private const val TAG = "MockFnsServer"
    }
}
