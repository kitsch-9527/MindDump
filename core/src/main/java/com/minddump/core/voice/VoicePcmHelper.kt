package com.minddump.core.voice

import java.io.File

/**
 * Pure helper for the common PCM→WAV conversion pattern.
 *
 * Encapsulates the "check length → convert → delete PCM → return WAV path" logic
 * so that callers only need one call. Callers are responsible for capsule repository
 * updates and waveform schedule after receiving the WAV path.
 */
object VoicePcmHelper {

    /**
     * Checks that [pcmFile] is a file with length > 1600 bytes, converts it to a WAV
     * file (same directory, same stem, .wav extension), and deletes the PCM on success.
     *
     * @param pcmFile  The source PCM 16-bit mono file.
     * @param sampleRate  Sample rate in Hz (default 16 000).
     * @return The absolute path of the converted WAV file, or `null` on failure.
     */
    fun convertPcmFileToWavPath(pcmFile: File, sampleRate: Int = 16_000): String? {
        if (!pcmFile.isFile || pcmFile.length() < 1600L) {
            pcmFile.delete()
            return null
        }
        val wavFile = File(pcmFile.parent, pcmFile.nameWithoutExtension + ".wav")
        return VoiceRecordingPcmToWav.convertPcm16MonoToWav(pcmFile, wavFile, sampleRate)
            .fold(
                onSuccess = { wavFile.absolutePath },
                onFailure = { pcmFile.delete(); null },
            )
    }
}
