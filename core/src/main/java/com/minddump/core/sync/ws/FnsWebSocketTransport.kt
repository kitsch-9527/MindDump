package com.minddump.core.sync.ws

import android.os.SystemClock
import com.minddump.core.sync.FnsSyncLog
import com.minddump.core.sync.protocol.FnsBinaryFrameCodec
import com.minddump.core.sync.protocol.FnsWsFrameCodec
import com.minddump.core.sync.protocol.FnsWsFrameDecodeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.io.Closeable
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Minimal OkHttp WebSocket transport for FNS.
 *
 * **Authorization payload:** raw API token bytes after `|`, matching Obsidian plugin
 * (`Authorization|${apiToken}`) and server `ParseTokenWithKey(string(msg.Data), ...)`.
 *
 * Sessions are **reference-counted**: multiple concurrent [withAuthorizedSession] callers
 * share one connection (same url/vault/token) so e.g. home-screen presence and push sync
 * do not block each other.
 */
sealed class FnsWsConnectionState {
    data object Disconnected : FnsWsConnectionState()

    data object Connecting : FnsWsConnectionState()

    data object Connected : FnsWsConnectionState()

    data class Error(val throwable: Throwable?) : FnsWsConnectionState()
}

private data class FnsWsSessionKey(
    val httpBaseUrl: String,
    val vault: String,
    val token: String,
) {
    fun matches(httpBaseUrl: String, vault: String, token: String): Boolean =
        this.httpBaseUrl == httpBaseUrl && this.vault == vault && this.token == token
}

class FnsWebSocketTransport(
    private val okHttpClient: OkHttpClient,
) {
    /** Plain class so each registration is a distinct [CopyOnWriteArraySet] element. */
    private class IncomingFrameListenerRegistration(
        val listener: (action: String, payloadJson: String) -> Unit,
    )

    private class BinaryFrameListenerRegistration(
        val listener: (sessionId: String, chunkIndex: Int, data: ByteArray) -> Unit,
    )

    private val _connectionState = MutableStateFlow<FnsWsConnectionState>(FnsWsConnectionState.Disconnected)
    val connectionState: StateFlow<FnsWsConnectionState> = _connectionState.asStateFlow()

    private val sessionMutex = Mutex()

    @Volatile
    private var activeSocket: WebSocket? = null

    private var sessionRefCount = 0
    private var sessionKey: FnsWsSessionKey? = null
    private val incomingFrameListeners = CopyOnWriteArraySet<IncomingFrameListenerRegistration>()
    private val binaryFrameListeners = CopyOnWriteArraySet<BinaryFrameListenerRegistration>()

    fun addIncomingFrameListener(listener: (action: String, payloadJson: String) -> Unit): Closeable {
        val registration = IncomingFrameListenerRegistration(listener = listener)
        incomingFrameListeners.add(registration)
        return Closeable {
            incomingFrameListeners.remove(registration)
        }
    }

    fun addBinaryFrameListener(listener: (sessionId: String, chunkIndex: Int, data: ByteArray) -> Unit): Closeable {
        val registration = BinaryFrameListenerRegistration(listener = listener)
        binaryFrameListeners.add(registration)
        return Closeable {
            binaryFrameListeners.remove(registration)
        }
    }

    /**
     * Sends one text frame `action|payloadJson` using [FnsWsFrameCodec].
     * Returns false if not connected or queue failed.
     *
     * @param logPrefix e.g. `sync[abc12345] ` from [withAuthorizedSession] for log correlation.
     */
    fun send(action: String, payloadJson: String, logPrefix: String = ""): Boolean {
        val ws = activeSocket
        if (ws == null) {
            FnsSyncLog.w(
                "${logPrefix}ws_send skip action=$action reason=no_active_socket state=${_connectionState.value}",
            )
            return false
        }
        if (_connectionState.value != FnsWsConnectionState.Connected) {
            FnsSyncLog.w(
                "${logPrefix}ws_send skip action=$action reason=not_connected state=${_connectionState.value}",
            )
            return false
        }
        val text = FnsWsFrameCodec.encode(action, payloadJson)
        FnsSyncLog.v(
            "${logPrefix}ws_send enqueue action=$action payloadJsonLen=${payloadJson.length} wireChars=${text.length}",
        )
        val ok = ws.send(text)
        if (!ok) {
            FnsSyncLog.w(
                "${logPrefix}ws_send action=$action payloadJsonLen=${payloadJson.length} wireChars=${text.length} result=false",
            )
        } else {
            FnsSyncLog.v(
                "${logPrefix}ws_send ok action=$action payloadJsonLen=${payloadJson.length} wireChars=${text.length}",
            )
        }
        return ok
    }

    /**
     * Sends one binary WebSocket frame. Returns false if not connected or queue failed.
     */
    fun sendBytes(data: ByteArray, logPrefix: String = ""): Boolean {
        val ws = activeSocket
        if (ws == null) {
            FnsSyncLog.w(
                "${logPrefix}ws_send_bytes skip reason=no_active_socket state=${_connectionState.value}",
            )
            return false
        }
        if (_connectionState.value != FnsWsConnectionState.Connected) {
            FnsSyncLog.w(
                "${logPrefix}ws_send_bytes skip reason=not_connected state=${_connectionState.value}",
            )
            return false
        }
        FnsSyncLog.v("${logPrefix}ws_send_bytes enqueue len=${data.size}")
        val payload = data.toByteString()
        val ok = ws.send(payload)
        if (!ok) {
            FnsSyncLog.w("${logPrefix}ws_send_bytes len=${data.size} result=false")
        } else {
            FnsSyncLog.v("${logPrefix}ws_send_bytes ok len=${data.size}")
        }
        return ok
    }

    /**
     * Opens WS (or reuses an existing authorized session), sends `Authorization` when new,
     * runs [block], then decrements refs and closes when the last ref ends.
     * [block] runs on [Dispatchers.IO].
     */
    suspend fun <T> withAuthorizedSession(
        httpBaseUrl: String,
        vault: String,
        token: String,
        syncRunId: String? = null,
        clientIdentity: FnsWsClientIdentity? = null,
        block: suspend (send: (action: String, payloadJson: String) -> Boolean) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            val rid = syncRunId?.let { "sync[$it] " } ?: ""
            sessionMutex.withLock {
                acquireSessionLocked(httpBaseUrl, vault, token, rid, clientIdentity)
                sessionRefCount++
                FnsSyncLog.v("${rid}ws_session ref++ count=$sessionRefCount")
            }
            try {
                val sendFn: (String, String) -> Boolean = { action, payloadJson ->
                    send(action, payloadJson, logPrefix = rid)
                }
                block(sendFn)
            } finally {
                sessionMutex.withLock {
                    sessionRefCount--
                    FnsSyncLog.v("${rid}ws_session ref-- count=$sessionRefCount")
                    if (sessionRefCount == 0) {
                        disconnectLocked(rid)
                    }
                }
            }
        }

    private suspend fun acquireSessionLocked(
        httpBaseUrl: String,
        vault: String,
        token: String,
        rid: String,
        clientIdentity: FnsWsClientIdentity?,
    ) {
        when {
            sessionRefCount > 0 -> {
                val key = sessionKey
                if (key == null || !key.matches(httpBaseUrl, vault, token)) {
                    throw IllegalStateException(
                        "fns_ws_session_mismatch activeRefs=$sessionRefCount",
                    )
                }
                FnsSyncLog.v("${rid}ws_session reuse existing authorized session refs=$sessionRefCount")
            }
            else -> {
                connectNewSessionLocked(httpBaseUrl, vault, token, rid, clientIdentity)
                sessionKey = FnsWsSessionKey(httpBaseUrl, vault, token)
            }
        }
    }

    private suspend fun connectNewSessionLocked(
        httpBaseUrl: String,
        vault: String,
        token: String,
        rid: String,
        clientIdentity: FnsWsClientIdentity?,
    ) {
        val url =
            try {
                FnsWsUrlBuilder.buildSyncWebSocketUrl(httpBaseUrl, vault)
            } catch (e: IllegalArgumentException) {
                FnsSyncLog.e(
                    "${rid}ws_url_build_failed httpBaseLen=${httpBaseUrl.length} " +
                        "httpBasePreview=${httpBaseUrl.trim().take(80)} vaultLen=${vault.length}",
                    e,
                )
                throw e
            }
        val sessionT0 = SystemClock.elapsedRealtime()
        FnsSyncLog.i(
            "${rid}ws_session begin url=$url tokenLen=${token.length} " +
                "httpBaseLen=${httpBaseUrl.length} vaultLen=${vault.length}",
        )
        FnsSyncLog.i(
            "${rid}ws_session state -> Connecting requestHost=${url.substringAfter("://").substringBefore("/")}",
        )
        _connectionState.value = FnsWsConnectionState.Connecting
        var socketRef: WebSocket? = null
        try {
            suspendCancellableCoroutine<Unit> { cont ->
                val request = Request.Builder().url(url).build()
                socketRef =
                    okHttpClient.newWebSocket(
                        request,
                        object : WebSocketListener() {
                            override fun onOpen(webSocket: WebSocket, response: Response) {
                                FnsSyncLog.i(
                                    "${rid}ws onOpen code=${response.code} protocol=${response.protocol} " +
                                        "message=${response.message} handshakeMs=${SystemClock.elapsedRealtime() - sessionT0}",
                                )
                                FnsSyncLog.v(
                                    "${rid}ws onOpen headersSecWsAccept=${response.header("Sec-WebSocket-Accept") != null} " +
                                        "secWsExt=${response.header("Sec-WebSocket-Extensions")}",
                                )
                                // Sending from OkHttp's reader thread can yield send()==false right after
                                // handshake; defer + short retries matches intermittent authorization_send_failed
                                // seen in the wild (logcat: "Authorization frame enqueue failed").
                                okHttpClient.dispatcher.executorService.execute {
                                    if (!cont.isActive) {
                                        FnsSyncLog.w("${rid}ws postOpen cont cancelled; closing socket")
                                        webSocket.close(1000, null)
                                        return@execute
                                    }
                                    val authFrame = FnsWsFrameCodec.encode("Authorization", token)
                                    if (!enqueueWsTextWithRetries(webSocket, authFrame, rid, "Authorization")) {
                                        FnsSyncLog.e(
                                            "${rid}ws Authorization frame enqueue failed after retries " +
                                                "wireChars=${authFrame.length} " +
                                                "secWsExt=${response.header("Sec-WebSocket-Extensions")}",
                                        )
                                        webSocket.close(1000, null)
                                        if (cont.isActive) {
                                            cont.resumeWithException(IllegalStateException("authorization_send_failed"))
                                        }
                                        return@execute
                                    }
                                    FnsSyncLog.i(
                                        "${rid}ws Authorization frame enqueued wireChars=${authFrame.length} " +
                                            "(payload is token; not logged)",
                                    )
                                    if (clientIdentity != null) {
                                        val payload =
                                            JSONObject()
                                                .put("name", clientIdentity.displayName)
                                                .put("version", clientIdentity.appVersion)
                                                .put("type", clientIdentity.clientPluginType)
                                                .toString()
                                        val clientInfoFrame = FnsWsFrameCodec.encode("ClientInfo", payload)
                                        if (!enqueueWsTextWithRetries(
                                                webSocket,
                                                clientInfoFrame,
                                                rid,
                                                "ClientInfo",
                                            )
                                        ) {
                                            FnsSyncLog.e(
                                                "${rid}ws ClientInfo enqueue failed after retries " +
                                                    "wireChars=${clientInfoFrame.length}",
                                            )
                                            webSocket.close(1000, null)
                                            if (cont.isActive) {
                                                cont.resumeWithException(
                                                    IllegalStateException("clientinfo_send_failed"),
                                                )
                                            }
                                            return@execute
                                        }
                                        FnsSyncLog.i(
                                            "${rid}ws ClientInfo enqueued type=${clientIdentity.clientPluginType} " +
                                                "nameLen=${clientIdentity.displayName.length} " +
                                                "versionLen=${clientIdentity.appVersion.length}",
                                        )
                                    }
                                    if (!cont.isActive) {
                                        FnsSyncLog.w("${rid}ws postOpen handshake done but cont cancelled; closing")
                                        webSocket.close(1000, null)
                                        return@execute
                                    }
                                    activeSocket = webSocket
                                    _connectionState.value = FnsWsConnectionState.Connected
                                    FnsSyncLog.i(
                                        "${rid}ws state -> Connected openToConnectedMs=${SystemClock.elapsedRealtime() - sessionT0}",
                                    )
                                    cont.resume(Unit)
                                }
                            }

                            override fun onMessage(webSocket: WebSocket, text: String) {
                                FnsSyncLog.v(
                                    "${rid}ws onMessage textLen=${text.length} preview=${text.take(400)}",
                                )
                                when (val decoded = FnsWsFrameCodec.decode(text)) {
                                    is FnsWsFrameDecodeResult.Ok -> {
                                        notifyIncomingFrameListeners(
                                            decoded.frame.action,
                                            decoded.frame.payloadJson,
                                        )
                                    }
                                    is FnsWsFrameDecodeResult.Malformed -> {
                                        FnsSyncLog.w(
                                            "${rid}ws onMessage decode_malformed reason=${decoded.reason}",
                                        )
                                    }
                                }
                            }

                            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                                FnsSyncLog.v("${rid}ws onMessage binary len=${bytes.size}")
                                val buf = bytes.toByteArray()
                                when (val parsed = FnsBinaryFrameCodec.parseChunk(buf)) {
                                    null ->
                                        FnsSyncLog.w("${rid}ws onMessage binary malformed_or_short len=${buf.size}")
                                    else -> {
                                        val sessionId = parsed.sessionId
                                        val chunkIndex = parsed.chunkIndex
                                        val payload = parsed.data
                                        okHttpClient.dispatcher.executorService.execute {
                                            notifyBinaryFrameListeners(sessionId, chunkIndex, payload)
                                        }
                                    }
                                }
                            }

                            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                                FnsSyncLog.i("${rid}ws onClosing code=$code reason=$reason")
                            }

                            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                                FnsSyncLog.i("${rid}ws onClosed code=$code reason=$reason")
                            }

                            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                                FnsSyncLog.e(
                                    "${rid}ws onFailure ${t.javaClass.simpleName}: ${t.message} " +
                                        "responseCode=${response?.code} responseMsg=${response?.message}",
                                    t,
                                )
                                _connectionState.value = FnsWsConnectionState.Error(t)
                                activeSocket = null
                                if (cont.isActive) {
                                    cont.resumeWithException(t)
                                }
                            }
                        },
                    )
                cont.invokeOnCancellation {
                    FnsSyncLog.i("${rid}ws_session coroutine cancelled during handshake; cancel socket")
                    socketRef?.cancel()
                    activeSocket = null
                }
            }
            FnsSyncLog.i(
                "${rid}ws_session authorized; ready for use elapsedMs=${SystemClock.elapsedRealtime() - sessionT0}",
            )
        } catch (e: Exception) {
            activeSocket = null
            sessionKey = null
            _connectionState.value = FnsWsConnectionState.Disconnected
            throw e
        }
    }

    private fun disconnectLocked(rid: String) {
        FnsSyncLog.i("${rid}ws_session closing socket (last ref)")
        activeSocket?.close(1000, null)
        activeSocket = null
        sessionKey = null
        _connectionState.value = FnsWsConnectionState.Disconnected
        FnsSyncLog.i("${rid}ws_session state -> Disconnected")
    }

    /** OkHttp [WebSocket.send] can return false briefly after handshake; used from [dispatcher] thread. */
    private fun enqueueWsTextWithRetries(
        webSocket: WebSocket,
        frame: String,
        rid: String,
        label: String,
    ): Boolean {
        repeat(WS_FRAME_SEND_MAX_ATTEMPTS) { attempt ->
            if (webSocket.send(frame)) {
                return true
            }
            if (attempt < WS_FRAME_SEND_MAX_ATTEMPTS - 1) {
                FnsSyncLog.w(
                    "${rid}ws $label send()==false attempt=${attempt + 1}/${WS_FRAME_SEND_MAX_ATTEMPTS} " +
                        "retrying in ${WS_FRAME_SEND_RETRY_MS}ms",
                )
                try {
                    Thread.sleep(WS_FRAME_SEND_RETRY_MS)
                } catch (_: InterruptedException) {
                    return false
                }
            }
        }
        return false
    }

    private companion object {
        private const val WS_FRAME_SEND_MAX_ATTEMPTS = 8
        private const val WS_FRAME_SEND_RETRY_MS = 20L
    }

    private fun notifyIncomingFrameListeners(action: String, payloadJson: String) {
        for (registration in incomingFrameListeners) {
            runCatching { registration.listener(action, payloadJson) }
                .onFailure { e ->
                    FnsSyncLog.w("ws_incoming_listener_failed action=$action message=${e.message}", e)
                }
        }
    }

    private fun notifyBinaryFrameListeners(sessionId: String, chunkIndex: Int, data: ByteArray) {
        for (registration in binaryFrameListeners) {
            runCatching { registration.listener(sessionId, chunkIndex, data) }
                .onFailure { e ->
                    FnsSyncLog.w(
                        "ws_binary_listener_failed sessionIdLen=${sessionId.length} chunkIndex=$chunkIndex " +
                            "dataLen=${data.size} message=${e.message}",
                        e,
                    )
                }
        }
    }
}
