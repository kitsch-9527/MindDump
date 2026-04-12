package com.example.minddump.feature.quickinput

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

object VoiceRecordingPcmToWav {
    /**
     * Wraps little-endian 16-bit mono PCM in a WAV container. Deletes [pcmFile] on success.
     */
    fun convertPcm16MonoToWav(
        pcmFile: File,
        wavOut: File,
        sampleRate: Int,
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
            FileOutputStream(wavOut).use { out ->
                out.write(header.array())
                FileInputStream(pcmFile).use { inp ->
                    inp.copyTo(out)
                }
            }
            pcmFile.delete()
        }
}
