package com.minddump.service.flashnote.voice

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VoiceRecordingWaveformDecoderTest {

    private lateinit var tempDir: File

    @Before
    fun setup() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "waveform_decoder_test_${System.nanoTime()}")
        tempDir.mkdirs()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `decodeWavToSignedPcmSamples returns correct samples for known PCM`() {
        val wav = createValidWavWithSilence()
        val samples = VoiceRecordingWaveformDecoder.decodeWavToSignedPcmSamples(
            wav.absolutePath, 4
        )
        // All zeros (silence)
        assertEquals(4, samples.size)
        for (s in samples) assertEquals(0f, s, 0.001f)
    }

    @Test
    fun `decodeWavToSignedPcmSamples returns empty for null path`() {
        val result = VoiceRecordingWaveformDecoder.decodeWavToSignedPcmSamples(null, 10)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `decodeWavToSignedPcmSamples returns empty for blank path`() {
        val result = VoiceRecordingWaveformDecoder.decodeWavToSignedPcmSamples("  ", 10)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `decodeWavToSignedPcmSamples returns empty for non-existent path`() {
        val result = VoiceRecordingWaveformDecoder.decodeWavToSignedPcmSamples(
            "/nonexistent/file.wav", 10
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `decodeWavToEnvelope returns correct envelope for known PCM`() {
        val wav = createValidWavWithSilence()
        val envelope = VoiceRecordingWaveformDecoder.decodeWavToEnvelope(
            wav.absolutePath, 4
        )
        assertEquals(4, envelope.size)
        // All zeros (silence)
        for (e in envelope) assertEquals(0f, e, 0.001f)
    }

    @Test
    fun `decodeWavToEnvelope returns empty for null path`() {
        val result = VoiceRecordingWaveformDecoder.decodeWavToEnvelope(null, 10)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `decodeWavToSpectrogram returns correct dimensions`() {
        val wav = createValidWavWithSilence()
        val spec = VoiceRecordingWaveformDecoder.decodeWavToSpectrogram(
            wav.absolutePath, 3, 4
        )
        assertEquals(12, spec.size) // 3 * 4
    }

    @Test
    fun `decodeWavToSpectrogram returns empty for null path`() {
        val result = VoiceRecordingWaveformDecoder.decodeWavToSpectrogram(null, 3, 4)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `all decoders return empty for invalid file`() {
        val f = File(tempDir, "invalid.wav")
        FileOutputStream(f).use { it.write(ByteArray(20)) } // too short

        assertTrue(VoiceRecordingWaveformDecoder.decodeWavToSignedPcmSamples(f.absolutePath, 4).isEmpty())
        assertTrue(VoiceRecordingWaveformDecoder.decodeWavToEnvelope(f.absolutePath, 4).isEmpty())
        assertTrue(VoiceRecordingWaveformDecoder.decodeWavToSpectrogram(f.absolutePath, 3, 4).isEmpty())
    }

    @Test
    fun `all decoders return empty for non-wav file`() {
        val f = File(tempDir, "notwav.pcm")
        // Write 44 bytes of garbage (no RIFF signature)
        FileOutputStream(f).use { it.write(ByteArray(44)) }

        assertTrue(VoiceRecordingWaveformDecoder.decodeWavToSignedPcmSamples(f.absolutePath, 4).isEmpty())
        assertTrue(VoiceRecordingWaveformDecoder.decodeWavToEnvelope(f.absolutePath, 4).isEmpty())
        assertTrue(VoiceRecordingWaveformDecoder.decodeWavToSpectrogram(f.absolutePath, 3, 4).isEmpty())
    }

    // ---- helpers ----

    /** Creates a WAV file with silent PCM (all zeros), > 44 bytes. */
    private fun createValidWavWithSilence(): File {
        val wav = File(tempDir, "silence.wav")
        val pcmBytes = 3200 // 200ms @16kHz = 3200 bytes = 1600 samples
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + pcmBytes)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(1) // mono
        header.putInt(16_000) // sample rate
        header.putInt(16_000 * 2) // byte rate
        header.putShort(2) // block align
        header.putShort(16) // bits per sample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcmBytes)
        FileOutputStream(wav).use { out ->
            out.write(header.array())
            out.write(ByteArray(pcmBytes)) // silence
        }
        assertTrue(wav.isFile && wav.length() > 44L)
        return wav
    }
}
