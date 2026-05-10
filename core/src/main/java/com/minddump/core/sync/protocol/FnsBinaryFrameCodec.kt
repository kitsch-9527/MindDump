package com.minddump.core.sync.protocol

import java.nio.charset.StandardCharsets

private val PREFIX = byteArrayOf('0'.code.toByte(), '0'.code.toByte())

private const val SESSION_FIELD_LEN = 36
private const val HEADER_LEN = 2 + SESSION_FIELD_LEN + 4 // prefix + session + chunk index

/** Not a data class: [data] is a [ByteArray]; structural equality would be misleading. */
class ParsedChunk(
    val sessionId: String,
    val chunkIndex: Int,
    val data: ByteArray,
)

/**
 * FileSync binary WebSocket frame: ASCII `"00"`, 36-byte UTF-8 session id (null-padded),
 * 4-byte big-endian chunk index, then chunk payload bytes.
 */
object FnsBinaryFrameCodec {

    fun buildChunk(sessionId: String, chunkIndex: Int, data: ByteArray): ByteArray {
        val sidBytes = sessionId.toByteArray(StandardCharsets.UTF_8)
        require(sidBytes.size <= SESSION_FIELD_LEN) {
            "sessionId UTF-8 length ${sidBytes.size} exceeds $SESSION_FIELD_LEN"
        }
        val sessionField = ByteArray(SESSION_FIELD_LEN)
        sidBytes.copyInto(sessionField, destinationOffset = 0, startIndex = 0, endIndex = sidBytes.size)

        val out = ByteArray(HEADER_LEN + data.size)
        PREFIX.copyInto(out, destinationOffset = 0)
        sessionField.copyInto(out, destinationOffset = 2)
        putIntBe(out, offset = 2 + SESSION_FIELD_LEN, chunkIndex)
        data.copyInto(out, destinationOffset = HEADER_LEN)
        return out
    }

    fun parseChunk(frame: ByteArray): ParsedChunk? {
        if (frame.size < HEADER_LEN) return null
        if (frame[0] != PREFIX[0] || frame[1] != PREFIX[1]) return null

        val sessionRaw = frame.copyOfRange(2, 2 + SESSION_FIELD_LEN)
        var sessionEnd = sessionRaw.size
        while (sessionEnd > 0 && sessionRaw[sessionEnd - 1] == 0.toByte()) {
            sessionEnd--
        }
        val sessionId =
            if (sessionEnd == 0) {
                ""
            } else {
                String(sessionRaw, 0, sessionEnd, StandardCharsets.UTF_8)
            }

        val chunkIndex = readIntBe(frame, offset = 2 + SESSION_FIELD_LEN)
        val payload = frame.copyOfRange(HEADER_LEN, frame.size)
        return ParsedChunk(sessionId = sessionId, chunkIndex = chunkIndex, data = payload)
    }

    private fun putIntBe(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value ushr 24).toByte()
        buf[offset + 1] = (value ushr 16).toByte()
        buf[offset + 2] = (value ushr 8).toByte()
        buf[offset + 3] = value.toByte()
    }

    private fun readIntBe(buf: ByteArray, offset: Int): Int {
        return ((buf[offset].toInt() and 0xff) shl 24) or
            ((buf[offset + 1].toInt() and 0xff) shl 16) or
            ((buf[offset + 2].toInt() and 0xff) shl 8) or
            (buf[offset + 3].toInt() and 0xff)
    }
}
