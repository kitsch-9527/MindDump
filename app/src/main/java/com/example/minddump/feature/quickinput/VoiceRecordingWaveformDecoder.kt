package com.example.minddump.feature.quickinput

import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.pow

/**
 * Builds a fixed-length envelope (0…1 per bucket) from a mono 16-bit LE PCM WAV file,
 * such as those produced by [VoiceRecordingPcmToWav].
 */
object VoiceRecordingWaveformDecoder {

    private const val DEFAULT_SAMPLE_RATE = 16_000
    private const val SPECTROGRAM_FFT_SIZE = 512

    /** Returns signed PCM preview points in \[-1,1\] sampled across the full WAV duration. */
    fun decodeWavToSignedPcmSamples(path: String?, pointCount: Int): FloatArray {
        if (path.isNullOrBlank() || pointCount <= 0) return FloatArray(0)
        val file = File(path)
        if (!file.isFile || file.length() < 46L) return FloatArray(0)
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(44)
                if (input.read(header) != 44) return@runCatching FloatArray(0)
                if (header[0] != 'R'.code.toByte() || header[1] != 'I'.code.toByte()) {
                    return@runCatching FloatArray(0)
                }
                val dataSize = ByteBuffer.wrap(header, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (dataSize <= 0 || dataSize % 2 != 0) return@runCatching FloatArray(0)
                val available = (file.length() - 44).toInt().coerceAtLeast(0)
                val pcmBytes = dataSize.coerceAtMost(available)
                if (pcmBytes < 2) return@runCatching FloatArray(0)
                val pcm = ByteArray(pcmBytes)
                if (input.read(pcm) != pcmBytes) return@runCatching FloatArray(0)
                signedSamplesFromPcm16Mono(pcm, pointCount)
            }
        }.getOrElse { FloatArray(0) }
    }

    /**
     * Row-major magnitudes in \[0,1\]: index `t * freqBands + f` with time `t` left→right,
     * frequency `f` bottom→top (low frequency at bottom).
     */
    fun decodeWavToSpectrogram(
        path: String?,
        timeColumns: Int,
        freqBands: Int,
    ): FloatArray {
        if (path.isNullOrBlank() || timeColumns <= 0 || freqBands <= 0) return FloatArray(0)
        val file = File(path)
        if (!file.isFile || file.length() < 46L) return FloatArray(0)
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(44)
                if (input.read(header) != 44) return@runCatching FloatArray(0)
                if (header[0] != 'R'.code.toByte() || header[1] != 'I'.code.toByte()) {
                    return@runCatching FloatArray(0)
                }
                val dataSize = ByteBuffer.wrap(header, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (dataSize <= 0 || dataSize % 2 != 0) return@runCatching FloatArray(0)
                val available = (file.length() - 44).toInt().coerceAtLeast(0)
                val pcmBytes = dataSize.coerceAtMost(available)
                if (pcmBytes < 2) return@runCatching FloatArray(0)
                val pcm = ByteArray(pcmBytes)
                if (input.read(pcm) != pcmBytes) return@runCatching FloatArray(0)
                spectrogramFromPcm16Mono(pcm, timeColumns, freqBands)
            }
        }.getOrElse { FloatArray(0) }
    }

    fun decodeWavToEnvelope(path: String?, barCount: Int): FloatArray {
        if (path.isNullOrBlank() || barCount <= 0) return FloatArray(0)
        val file = File(path)
        if (!file.isFile || file.length() < 46L) return FloatArray(0)
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(44)
                if (input.read(header) != 44) return@runCatching FloatArray(0)
                if (header[0] != 'R'.code.toByte() || header[1] != 'I'.code.toByte()) {
                    return@runCatching FloatArray(0)
                }
                val dataSize = ByteBuffer.wrap(header, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (dataSize <= 0 || dataSize % 2 != 0) return@runCatching FloatArray(0)
                val available = (file.length() - 44).toInt().coerceAtLeast(0)
                val pcmBytes = dataSize.coerceAtMost(available)
                if (pcmBytes < 2) return@runCatching FloatArray(0)
                val pcm = ByteArray(pcmBytes)
                if (input.read(pcm) != pcmBytes) return@runCatching FloatArray(0)
                envelopeFromPcm16Mono(pcm, barCount)
            }
        }.getOrElse { FloatArray(0) }
    }

    private fun envelopeFromPcm16Mono(pcm: ByteArray, barCount: Int): FloatArray {
        val totalSamples = pcm.size / 2
        if (totalSamples <= 0) return FloatArray(0)
        val out = FloatArray(barCount)
        if (totalSamples < barCount) {
            val denom = (barCount - 1).coerceAtLeast(1)
            for (b in 0 until barCount) {
                val idx = if (totalSamples <= 1) {
                    0
                } else {
                    (b * (totalSamples - 1) / denom).coerceIn(0, totalSamples - 1)
                }
                out[b] = normalizePeak(readLe16(pcm, idx * 2))
            }
            return out
        }
        val samplesPerBar = totalSamples / barCount
        var offset = 0
        for (b in 0 until barCount) {
            val end = if (b == barCount - 1) totalSamples else offset + samplesPerBar
            var peak = 0f
            var i = offset
            while (i < end) {
                val s = readLe16(pcm, i * 2)
                val a = abs(s.toInt()) / 32768f
                if (a > peak) peak = a
                i++
            }
            out[b] = (peak * 1.35f).coerceIn(0f, 1f)
            offset = end
        }
        return out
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

    private fun normalizePeak(sample: Short): Float {
        val peak = abs(sample.toInt()).toFloat() / 32768f
        return (peak * 1.35f).coerceIn(0f, 1f)
    }

    private fun spectrogramFromPcm16Mono(
        pcm: ByteArray,
        timeColumns: Int,
        freqBands: Int,
    ): FloatArray {
        val totalSamples = pcm.size / 2
        if (totalSamples <= 0) return FloatArray(0)
        val fftSize = SPECTROGRAM_FFT_SIZE
        val win = VoiceSpectrumFft.hanningWindow(fftSize)
        val re = FloatArray(fftSize)
        val im = FloatArray(fftSize)
        val out = FloatArray(timeColumns * freqBands)
        for (c in 0 until timeColumns) {
            val center = ((c + 0.5) * totalSamples / timeColumns).toInt()
            val start = (center - fftSize / 2).coerceIn(0, (totalSamples - fftSize).coerceAtLeast(0))
            for (i in 0 until fftSize) {
                val si = start + i
                val s = if (si in 0 until totalSamples) {
                    readLe16(pcm, si * 2).toFloat() / 32768f
                } else {
                    0f
                }
                re[i] = s * win[i]
                im[i] = 0f
            }
            VoiceSpectrumFft.fftMagnitudesRealInput(re, im)
            val bands = VoiceSpectrumFft.magnitudesToLogBands(
                fftMagnitudes = re,
                sampleRate = DEFAULT_SAMPLE_RATE,
                fftSize = fftSize,
                bandCount = freqBands,
            )
            for (f in 0 until freqBands) {
                out[c * freqBands + f] = bands[f]
            }
        }
        normalizeSpectrogram01(out)
        return out
    }

    private fun normalizeSpectrogram01(cells: FloatArray) {
        if (cells.isEmpty()) return
        var sum = 0.0
        for (v in cells) sum += v.toDouble()
        val mean = (sum / cells.size).toFloat()
        var mx = mean * 2.5f
        for (v in cells) if (v > mx) mx = v
        mx = mx.coerceAtLeast(1e-5f)
        val inv = 1f / mx
        for (i in cells.indices) {
            val x = (cells[i] * inv).coerceIn(0f, 1f)
            cells[i] = x.toDouble().pow(0.55).toFloat().coerceIn(0.03f, 1f)
        }
    }
}
