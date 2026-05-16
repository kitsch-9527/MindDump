package com.minddump.core.voice

import java.io.File
import java.io.FileOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VoicePcmHelperTest {

    private lateinit var tempDir: File

    @Before
    fun setup() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "voice_pcm_test_${System.nanoTime()}")
        tempDir.mkdirs()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `convertPcmFileToWavPath returns path for valid PCM file`() {
        val pcm = createValidPcmFile()
        val wavPath = VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000)

        assertNotNull(wavPath)
        assertTrue(wavPath!!.endsWith(".wav"))

        // Verify WAV file exists and has correct header
        val wavFile = File(wavPath)
        assertTrue(wavFile.isFile)
        assertTrue(wavFile.length() > 44)

        // PCM should be deleted on success
        assertFalse(pcm.isFile)
    }

    @Test
    fun `convertPcmFileToWavPath returns null for too-short PCM`() {
        val pcm = File(tempDir, "short.pcm")
        // Write 100 bytes (< 1600 threshold)
        FileOutputStream(pcm).use { it.write(ByteArray(100) { 42 }) }

        val result = VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000)
        assertNull(result)
        // PCM should be deleted
        assertFalse(pcm.isFile)
    }

    @Test
    fun `convertPcmFileToWavPath returns null for non-existent file`() {
        val pcm = File(tempDir, "nonexistent.pcm")
        val result = VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000)
        assertNull(result)
    }

    @Test
    fun `convertPcmFileToWavPath returns null for empty file`() {
        val pcm = File(tempDir, "empty.pcm")
        pcm.createNewFile() // 0 bytes
        val result = VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000)
        assertNull(result)
        assertFalse(pcm.isFile)
    }

    // ---- helpers ----

    /** Creates a valid PCM16 mono file with at least 1600 bytes of silent data. */
    private fun createValidPcmFile(): File {
        val pcm = File(tempDir, "test.pcm")
        val sampleCount = 1600 / 2 // 800 samples = 1600 bytes
        FileOutputStream(pcm).use { out ->
            val buf = ByteArray(1600) // exactly 1600 bytes
            out.write(buf)
        }
        assertTrue(pcm.isFile && pcm.length() >= 1600L)
        return pcm
    }
}
