package com.minddump.core.voice

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 波形峰值纯逻辑单测（波形条设计稿 §2.5 算法规格 + §2.1 sidecar 规格）：
 * 分桶精确性、全局归一化、pow 压缩、底高、全静音、短录音、流式与一次性等价、
 * sidecar JSON 往返与版本/结构防御。
 */
class WaveformPeaksTest {

    private fun pcm16Bytes(samples: ShortArray): ByteArray {
        val bytes = ByteArray(samples.size * 2)
        samples.forEachIndexed { i, s ->
            bytes[i * 2] = (s.toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = (s.toInt() shr 8).toByte()
        }
        return bytes
    }

    @Test
    fun `buckets take max abs value per bucket`() {
        // 96 桶 × 每桶 2 样本：前半 1000，后半 500
        val samples = ShortArray(192) { if (it < 96) 1000 else 500 }
        val peaks = WaveformPeaks.compute(pcm16Bytes(samples))
        assertEquals(96, peaks.size)
        assertTrue("前半桶峰值应为 1.0（全局最大）", peaks[0] == 1.0 && peaks[47] == 1.0)
        // 500/1000 = 0.5 → 0.5^0.6 ≈ 0.660
        assertEquals(0.5.pow0p6(), peaks[48], 0.02)
        assertEquals(0.5.pow0p6(), peaks[95], 0.02)
    }

    @Test
    fun `all silence maps to uniform floor`() {
        val peaks = WaveformPeaks.compute(pcm16Bytes(ShortArray(9600)))
        assertEquals(96, peaks.size)
        peaks.forEach { assertEquals(WaveformPeaks.FLOOR, it, 1e-9) }
    }

    @Test
    fun `short recording under bars count does not throw and stays in range`() {
        val peaks = WaveformPeaks.compute(pcm16Bytes(ShortArray(50) { 3000 }))
        assertEquals(96, peaks.size)
        peaks.forEach {
            assertTrue(it >= WaveformPeaks.FLOOR && it <= 1.0)
        }
        // 有信号的桶保持 1.0（全局归一化），空桶落底高
        assertEquals(1.0, peaks[0], 1e-9)
    }

    @Test
    fun `accumulator streaming equals one-shot compute`() {
        val samples = ShortArray(9600) { ((it * 37) % 2000 - 1000).toShort() }
        val bytes = pcm16Bytes(samples)
        val streamed = WaveformPeaks.Accumulator(samples.size.toLong()).apply {
            // 分块喂入（模拟转换循环的 64KB 块读）
            var off = 0
            while (off < bytes.size) {
                val n = minOf(700, bytes.size - off)
                feed(bytes, off, n)
                off += n
            }
        }.result()
        val oneShot = WaveformPeaks.compute(bytes)
        assertEquals(oneShot.size, streamed.size)
        streamed.indices.forEach { assertEquals(oneShot[it], streamed[it], 1e-12) }
    }

    @Test
    fun `negative samples use absolute value`() {
        // 全部为 -32768 量级的负样本：峰值按 |s| 计
        val peaks = WaveformPeaks.compute(pcm16Bytes(ShortArray(960) { -12000 }))
        assertEquals(1.0, peaks[0], 1e-9)
    }

    // ---- sidecar JSON ----

    @Test
    fun `sidecar json roundtrip preserves fields`() {
        val peaks = WaveformPeaks.compute(pcm16Bytes(ShortArray(9600) { ((it % 40) * 300).toShort() }))
        val sidecar = WaveformPeaks.Sidecar(16_000, WaveformPeaks.BARS, 600L, peaks)
        val parsed = WaveformPeaks.Sidecar.fromJson(sidecar.toJson().toString())
        assertTrue(sidecar.matches(parsed))
    }

    @Test
    fun `sidecar rejects wrong version`() {
        val json = WaveformPeaks.Sidecar(16_000, 96, 1L, DoubleArray(96) { 0.5 }).toJson()
            .put("v", 99)
        assertNull(WaveformPeaks.Sidecar.fromJson(json.toString()))
    }

    @Test
    fun `sidecar rejects malformed and size-mismatched payloads`() {
        assertNull(WaveformPeaks.Sidecar.fromJson("not json at all"))
        assertNull(WaveformPeaks.Sidecar.fromJson("""{"v":1,"sr":16000,"bars":96,"durMs":1,"peaks":[0.5]}"""))
        assertNull(
            WaveformPeaks.Sidecar.fromJson(
                """{"v":1,"sr":16000,"bars":2,"durMs":1,"peaks":[0.5,0.5]}""", // bars 非 96 视为另版本产物
            ),
        )
    }

    @Test
    fun `sidecarFileFor pairs with wav stem`() {
        val wav = File("/data/voice_captures/web_123.wav")
        assertEquals("/data/voice_captures/web_123.peaks.json", WaveformPeaks.sidecarFileFor(wav).path)
        assertFalse(WaveformPeaks.sidecarFileFor(wav).path.endsWith(".wav"))
    }

    @Test
    fun `peaks json is compact two-decimal serialization`() {
        val sidecar = WaveformPeaks.Sidecar(16_000, 4, 250L, doubleArrayOf(1.0, 0.0612, 0.5, 0.12345))
        val arr = sidecar.toJson().optJSONArray("peaks")!!
        assertEquals(1.0, arr.optDouble(0), 1e-9)
        assertEquals(0.06, arr.optDouble(1), 1e-9) // 2 位小数
        assertEquals(0.12, arr.optDouble(3), 1e-9)
    }

    private fun Double.pow0p6(): Double = Math.pow(this, WaveformPeaks.POW).coerceIn(WaveformPeaks.FLOOR, 1.0)
}
