package com.minddump.core.voice

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 孤儿语音产物清理单测（VoicePcmHelper.cleanupOrphanPcm / cleanupOrphanWav）：
 * PCM 一律删、WAV 按引用白名单删、非产物文件不动、目录缺失安全返回。
 */
class VoicePcmHelperCleanupTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun voiceDir(): File = tmp.newFolder("voice_captures")

    @Test
    fun `cleanupOrphanPcm deletes all pcm files regardless of age`() {
        val dir = voiceDir()
        val old = File(dir, "web_1000.pcm").apply { writeBytes(ByteArray(10)) }
        val fresh = File(dir, "web_2000.pcm").apply { writeBytes(ByteArray(10)) }
        assertEquals(2, VoicePcmHelper.cleanupOrphanPcm(dir))
        assertFalse(old.exists())
        assertFalse(fresh.exists())
    }

    @Test
    fun `cleanupOrphanPcm keeps wav and unrelated files`() {
        val dir = voiceDir()
        val wav = File(dir, "web_1000.wav").apply { writeBytes(ByteArray(10)) }
        val txt = File(dir, "notes.txt").apply { writeText("keep") }
        assertEquals(0, VoicePcmHelper.cleanupOrphanPcm(dir))
        assertTrue(wav.exists())
        assertTrue(txt.exists())
    }

    @Test
    fun `cleanupOrphanWav deletes unreferenced and keeps referenced including recycle bin rows`() {
        val dir = voiceDir()
        val referenced = File(dir, "web_1000.wav").apply { writeBytes(ByteArray(10)) }
        val orphan = File(dir, "web_2000.wav").apply { writeBytes(ByteArray(10)) }
        // 引用白名单按绝对路径匹配（DAO 存绝对路径）
        assertEquals(1, VoicePcmHelper.cleanupOrphanWav(dir, listOf(referenced.absolutePath)))
        assertTrue(referenced.exists())
        assertFalse(orphan.exists())
    }

    @Test
    fun `cleanupOrphanWav with empty whitelist deletes all wav files`() {
        val dir = voiceDir()
        val a = File(dir, "web_1000.wav").apply { writeBytes(ByteArray(10)) }
        val b = File(dir, "web_2000.wav").apply { writeBytes(ByteArray(10)) }
        assertEquals(2, VoicePcmHelper.cleanupOrphanWav(dir, emptyList()))
        assertFalse(a.exists())
        assertFalse(b.exists())
    }

    @Test
    fun `cleanup on missing directory returns zero`() {
        assertEquals(0, VoicePcmHelper.cleanupOrphanPcm(File(tmp.root, "nope")))
        assertEquals(0, VoicePcmHelper.cleanupOrphanWav(File(tmp.root, "nope"), emptyList()))
    }
}
