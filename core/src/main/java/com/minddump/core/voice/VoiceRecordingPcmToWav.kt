package com.minddump.core.voice

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

object VoiceRecordingPcmToWav {
    /**
     * PCM16 mono → 标准 44B 头 WAV。
     *
     * [onPeaks]（波形条设计稿 §2.3 T1）：转换流式循环本来就逐块读全量 PCM，桶内取 max
     * 属零成本顺带——传入时在转换过程中累计 96 桶峰值，转换成功后回调（失败不回调）。
     * 回调在转换线程内同步执行；写 sidecar 由调用方决定（VoicePcmHelper 默认写）。
     */
    fun convertPcm16MonoToWav(
        pcmFile: File,
        wavOut: File,
        sampleRate: Int,
        onPeaks: ((DoubleArray) -> Unit)? = null,
    ): Result<Unit> =
        runCatching {
            if (!pcmFile.isFile || pcmFile.length() == 0L) {
                throw IOException("empty_pcm")
            }
            val pcmBytes = pcmFile.length().toInt()
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            val dataSize = pcmBytes
            val riffSize = 36 + dataSize
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(riffSize)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1)
            header.putShort(1)
            header.putInt(sampleRate)
            val byteRate = sampleRate * 2
            header.putInt(byteRate)
            header.putShort(2)
            header.putShort(16)
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataSize)
            val accumulator = onPeaks?.let { WaveformPeaks.Accumulator(pcmBytes / 2L) }
            FileOutputStream(wavOut).use { out ->
                out.write(header.array())
                FileInputStream(pcmFile).use { inp ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        accumulator?.feed(buf, 0, n)
                    }
                }
            }
            accumulator?.let { onPeaks?.invoke(it.result()) }
            pcmFile.delete()
        }
}
