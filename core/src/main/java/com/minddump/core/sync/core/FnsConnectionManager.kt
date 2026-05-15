package com.minddump.core.sync.core

import com.minddump.core.sync.ws.FnsWebSocketTransport
import java.io.Closeable
import kotlinx.coroutines.channels.Channel

/**
 * Manages the inbound event channel for an active FNS WebSocket session.
 *
 * Registers text and binary frame listeners on [wsTransport] and funnels them into a single
 * [Channel<InboundEvt>] so the consumer (push / pull) can process both types from one place.
 */
class FnsConnectionManager(
    private val wsTransport: FnsWebSocketTransport,
) {

    /**
     * Normalised inbound event from the WebSocket transport.
     * [Text] wraps text frames (action + payload), [Bin] wraps binary attachment chunks.
     */
    sealed class InboundEvt {
        data class Text(val action: String, val payloadJson: String) : InboundEvt()
        data class Bin(val sessionId: String, val chunkIndex: Int, val data: ByteArray) : InboundEvt()
    }

    /**
     * Registers text and binary frame listeners on [wsTransport] that push into [events].
     * Returns a [Closeable] that removes both listeners.
     */
    fun registerInboundChannels(events: Channel<InboundEvt>): Closeable {
        val text =
            wsTransport.addIncomingFrameListener { action, payloadJson ->
                events.trySend(InboundEvt.Text(action, payloadJson))
            }
        val bin =
            wsTransport.addBinaryFrameListener { sessionId, chunkIndex, data ->
                events.trySend(InboundEvt.Bin(sessionId, chunkIndex, data))
            }
        return Closeable {
            text.close()
            bin.close()
        }
    }
}
