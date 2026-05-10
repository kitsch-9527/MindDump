package com.minddump.service.flashnote.voice

import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object VoiceRecordingWaveformDecoder {
    fun decodeWavToSignedPcmSamples(path: String?, pointCount: Int): FloatArray {
        if (path.isNullOrBlank() || pointCount <= 0) return FloatArray(0)
        val file = File(path)
        if (!file.isFile || file.length() < 46L) return FloatArray(0)
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(44)
                if (input.read(header) != 44) return@use FloatArray(0)
                if (header[0] != 'R'.code.toByte() || header[1] != 'I'.code.toByte()) {
                    return@use FloatArray(0)
                }
                val dataSize = ByteBuffer.wrap(header, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (dataSize <= 0 || dataSize % 2 != 0) return@use FloatArray(0)
                val available = (file.length() - 44).toInt().coerceAtLeast(0)
                val pcmBytes = dataSize.coerceAtMost(available)
                if (pcmBytes < 2) return@use FloatArray(0)
                val pcm = ByteArray(pcmBytes)
                if (input.read(pcm) != pcmBytes) return@use FloatArray(0)
                signedSamplesFromPcm16Mono(pcm, pointCount)
            }
        }.getOrElse { FloatArray(0) }
    }

    private fun readLe16(pcm: ByteArray, offset: Int): Short {
        val lo = pcm[offset].toInt() and 0xFF
        val hi = pcm[offset + 1].toInt()
        return ((hi shl 8) or lo).toShort()
    }

    private fun signedSamplesFromPcm16Mono(pcm: ByteArray, pointCount: Int): FloatArray {
        val totalSamples = pcm.size / 2
        if (totalSamples <= 0 || pointCount <= 0) return FloatArray(0)
        val out = FloatArray(pointCount)
        if (totalSamples == 1) {
            val v = (readLe16(pcm, 0).toFloat() / 32768f).coerceIn(-1f, 1f)
            for (i in out.indices) out[i] = v
            return out
        }
        val denom = pointCount.coerceAtLeast(1)
        for (i in out.indices) {
            val start = (i * totalSamples / denom).coerceIn(0, totalSamples - 1)
            val endExclusive =
                (((i + 1) * totalSamples / denom).coerceAtLeast(start + 1)).coerceAtMost(totalSamples)
            var minV = Short.MAX_VALUE.toInt()
            var maxV = Short.MIN_VALUE.toInt()
            var s = start
            while (s < endExclusive) {
                val v = readLe16(pcm, s * 2).toInt()
                if (v < minV) minV = v
                if (v > maxV) maxV = v
                s++
            }
            val chosen = if (kotlin.math.abs(maxV) >= kotlin.math.abs(minV)) maxV else minV
            out[i] = (chosen.toFloat() / 32768f).coerceIn(-1f, 1f)
        }
        return out
    }
}
