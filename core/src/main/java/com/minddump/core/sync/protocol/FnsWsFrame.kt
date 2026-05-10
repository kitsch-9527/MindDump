package com.minddump.core.sync.protocol

/** One WebSocket text frame: `action` then `|` then JSON payload (FNS-style). */
data class FnsWsFrame(
    val action: String,
    val payloadJson: String,
)

sealed class FnsWsFrameDecodeResult {
    data class Ok(val frame: FnsWsFrame) : FnsWsFrameDecodeResult()
    data class Malformed(val reason: String) : FnsWsFrameDecodeResult()
}

object FnsWsFrameCodec {
    fun encode(action: String, payloadJson: String): String {
        require(action.isNotBlank()) { "action must not be blank" }
        require('|' !in action) { "action must not contain '|'" }
        return buildString(action.length + 1 + payloadJson.length) {
            append(action)
            append('|')
            append(payloadJson)
        }
    }

    fun decode(frame: String): FnsWsFrameDecodeResult {
        val sep = frame.indexOf('|')
        if (sep < 0) {
            return FnsWsFrameDecodeResult.Malformed("missing '|' separator")
        }
        val action = frame.substring(0, sep)
        if (action.isBlank()) {
            return FnsWsFrameDecodeResult.Malformed("missing action")
        }
        val payloadJson = frame.substring(sep + 1)
        if (payloadJson.isEmpty()) {
            return FnsWsFrameDecodeResult.Malformed("missing payload")
        }
        return FnsWsFrameDecodeResult.Ok(FnsWsFrame(action = action, payloadJson = payloadJson))
    }
}
