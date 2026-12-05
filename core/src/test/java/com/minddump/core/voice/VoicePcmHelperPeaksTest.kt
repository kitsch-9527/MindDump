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

/**
 * 波形 sidecar 生命周期单测（波形条设计稿 §2.3 T1/T2/T3 + §2.7 缓存生命周期）：
 * 转换顺带产出、缓存直读、mtime 失效重算、懒算幂等、清理连带删除。
 */
class VoicePcmHelperPeaksTest {

    private lateinit var tempDir: File

    @Before
    fun setup() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "voice_peaks_test_${System.nanoTime()}")
        tempDir.mkdirs()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    /** 1 秒 16kHz 正弦样 PCM（3276 = 10% 振幅）。 */
    private fun createPcmFile(name: String = "web_${System.nanoTime()}.pcm"): File {
        val pcm = File(tempDir, name)
        FileOutputStream(pcm).use { out ->
            val buf = ByteArray(32_000)
            for (i in buf.indices step 2) {
                val s = if (i < buf.size / 2) 3276 else 1000
                buf[i] = (s and 0xFF).toByte()
                buf[i + 1] = (s shr 8).toByte()
            }
            out.write(buf)
        }
        return pcm
    }

    @Test
    fun `conversion writes sidecar next to wav`() {
        val pcm = createPcmFile()
        val wavPath = VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000)!!
        val wav = File(wavPath)
        val sidecarFile = WaveformPeaks.sidecarFileFor(wav)
        assertTrue("转换成功即应有 sidecar", sidecarFile.isFile)
        val sidecar = WaveformPeaks.Sidecar.fromJson(sidecarFile.readText())
        assertNotNull(sidecar)
        assertEquals(16_000, sidecar!!.sampleRate)
        assertEquals(96, sidecar.bars)
        assertEquals("durMs 应等于样本数换算", 1000L, sidecar.durationMs)
        assertEquals(1.0, sidecar.peaks[0], 1e-9) // 全局归一化 → 最大桶 1.0
    }

    @Test
    fun `conversion failure leaves no sidecar`() {
        // <1600 字节直接丢弃，不转换不产 sidecar
        val pcm = File(tempDir, "tiny.pcm")
        FileOutputStream(pcm).use { it.write(ByteArray(100)) }
        assertNull(VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000))
        assertEquals(0, tempDir.listFiles()!!.size)
    }

    @Test
    fun `readPeaksSidecar returns cached then invalidates on newer wav`() {
        val pcm = createPcmFile()
        val wav = File(VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000)!!)
        val cached = VoicePcmHelper.readPeaksSidecar(wav)
        assertNotNull(cached)

        // T3 mtime 失效：WAV 比缓存新 → 视为失效
        val staleRead = wav.setLastModified(System.currentTimeMillis() + 5_000)
        assertTrue("测试前置：应能改动 wav mtime", staleRead)
        assertNull("WAV 新于缓存应判定失效", VoicePcmHelper.readPeaksSidecar(wav))
    }

    @Test
    fun `getOrComputePeaks lazily computes then caches`() {
        val pcm = createPcmFile()
        val wav = File(VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000)!!)
        val sidecarFile = WaveformPeaks.sidecarFileFor(wav)
        assertTrue(sidecarFile.delete()) // 模拟 legacy WAV：无 sidecar

        // 首次：懒算 + 补写
        val first = VoicePcmHelper.getOrComputePeaks(wav)
        assertNotNull(first)
        assertEquals("computed", first!!.second)
        assertEquals(96, first.first.peaks.size)
        assertTrue("懒算后应补写缓存", sidecarFile.isFile)

        // 二次：直读缓存，且与懒算结果一致（幂等）
        val second = VoicePcmHelper.getOrComputePeaks(wav)
        assertNotNull(second)
        assertEquals("cached", second!!.second)
        assertTrue(first.first.matches(second.first))
    }

    @Test
    fun `getOrComputePeaks returns null for missing file`() {
        assertNull(VoicePcmHelper.getOrComputePeaks(File(tempDir, "nope.wav")))
    }

    @Test
    fun `computed peaks match direct pcm scan`() {
        val pcm = createPcmFile()
        val sourceBytes = pcm.readBytes()
        val wav = File(VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000)!!)
        // 删 sidecar 走懒算路径：懒算从 WAV 扫描，应与源 PCM 一次性扫描一致
        assertTrue(WaveformPeaks.sidecarFileFor(wav).delete())
        val computed = VoicePcmHelper.getOrComputePeaks(wav)!!.first
        val expected = WaveformPeaks.compute(sourceBytes)
        expected.indices.forEach { assertEquals(expected[it], computed.peaks[it], 1e-9) }
    }

    @Test
    fun `cleanupOrphanWav removes sidecar with orphan wav and stale sidecar`() {
        val dir = tempDir
        val orphanWav = File(dir, "orphan.wav").apply { writeBytes(ByteArray(100)) }
        val orphanSidecar = WaveformPeaks.sidecarFileFor(orphanWav).apply { writeText("{}") }
        val keptWav = File(dir, "kept.wav").apply { writeBytes(ByteArray(100)) }
        val keptSidecar = WaveformPeaks.sidecarFileFor(keptWav).apply { writeText("{}") }
        val staleSidecar = File(dir, "ghost.peaks.json").apply { writeText("{}") } // WAV 已不存在

        // sidecar 计入删除文件数：orphan.wav + orphan sidecar + ghost sidecar = 3
        assertEquals(3, VoicePcmHelper.cleanupOrphanWav(dir, listOf(keptWav.absolutePath)))
        assertFalse(orphanWav.exists())
        assertFalse(orphanSidecar.exists())
        assertFalse(staleSidecar.exists())
        assertTrue("被引用 WAV 的 sidecar 必须保留（缓存有效）", keptSidecar.exists())
        assertTrue(keptWav.exists())
    }
}
