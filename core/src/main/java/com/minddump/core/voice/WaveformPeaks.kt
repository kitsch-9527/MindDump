package com.minddump.core.voice

import java.io.File
import kotlin.math.abs
import kotlin.math.pow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 录音波形峰值纯逻辑（ui/编辑页录音波形条-生成逻辑与交互设计.html §2.5）：
 * PCM16LE 采样流 → 桶内 max|s| → 全局峰值归一化 → pow 压缩 + 底高钳制。
 *
 * 桶内取峰值（非 RMS）：语音包络轮廓感强、实现最廉；全局归一化让每条录音
 * 占满振幅、视觉一致（轮廓语义 ≠ 响度表）；pow 压缩让弱音节可见；底高让
 * 静音段不留零高条。无 Android 依赖（对齐 MediaCaptionJson 风格），可单测。
 */
object WaveformPeaks {

    /** 桶数定案：编辑页内容宽 ≈296dp → ≈3px/条（含 gap）。 */
    const val BARS = 96

    /** 底高：静音段/极弱段 clamp 下限。 */
    const val FLOOR = 0.06

    /** 动态范围压缩指数：语音动态范围大，压缩后弱音节可见。 */
    const val POW = 0.6

    /** sidecar 格式版本；算法参数调整时升版本，旧缓存自动失效重建。 */
    const val SIDECAR_VERSION = 1

    /** sidecar 文件约定：与 WAV 同目录同名（`<stem>.peaks.json`），由 voiceRecordingPath 一跳派生。 */
    fun sidecarFileFor(wavFile: File): File =
        File(wavFile.parentFile, wavFile.nameWithoutExtension + ".peaks.json")

    /**
     * 顺序采样累加器：喂 PCM16LE 字节流，结束时产出归一化峰值。
     *
     * 桶边界按 [idx * bars / totalSamples] 精确均分（余数摊到全部分桶，不集中末桶）；
     * 喂入总量超出 [totalSamples] 时余量并入末桶（防御位）。两条产出路径共用：
     * T1 转换顺带（totalSamples = PCM 长度/2，转换前已知）与 T2 懒计算（totalSamples =
     * WAV data 块长度/2，读头即知）——单遍流式扫描，无全量驻留。
     */
    class Accumulator(totalSamples: Long, bars: Int = BARS) {
        init {
            require(bars > 0) { "bars must be positive" }
        }

        private val barsCount = bars
        private val total = totalSamples.coerceAtLeast(1)
        private val raw = DoubleArray(bars)
        private var idx = 0L
        private var cur = 0

        // 依赖 barsCount/total 已初始化——属性按声明顺序初始化，必须排在它们之后
        private var curEnd = bucketEnd(0)

        /** 桶 b 的右开边界 = ceil((b+1)·total/bars)：与成员函数 floor(idx·bars/total) 精确互逆。 */
        private fun bucketEnd(bucket: Int): Long = ((bucket + 1).toLong() * total + barsCount - 1) / barsCount

        /** 喂一段 PCM16LE 小端字节（整段须为偶数长度对齐，转换流天然满足）。 */
        fun feed(buf: ByteArray, offset: Int, count: Int) {
            var i = offset
            val end = offset + count
            while (i + 1 < end) {
                val lo = buf[i].toInt() and 0xFF
                val hi = buf[i + 1].toInt()
                feedSample(abs((hi shl 8) or lo))
                i += 2
            }
        }

        private fun feedSample(sampleAbs: Int) {
            if (idx >= curEnd && cur < barsCount - 1) {
                cur++
                curEnd = bucketEnd(cur)
            }
            val v = sampleAbs.toDouble()
            if (v > raw[cur]) raw[cur] = v
            idx++
        }

        /** 结束扫描：归一化并返回 [bars] 个峰值（0~1）。 */
        fun result(): DoubleArray = normalize(raw)
    }

    /** 便捷入口（单测/小文件）：完整 PCM16LE 字节 → 归一化峰值。 */
    fun compute(pcm16Bytes: ByteArray, bars: Int = BARS): DoubleArray {
        val acc = Accumulator(pcm16Bytes.size / 2L, bars)
        acc.feed(pcm16Bytes, 0, pcm16Bytes.size)
        return acc.result()
    }

    /**
     * 归一化（§2.5 定案）：全局峰值除法（每条录音占满振幅）+ pow 压缩 + 底高钳制；
     * 全静音（峰值全 0）→ 统一底高。空桶（totalSamples < bars 时）自然落底高。
     */
    fun normalize(raw: DoubleArray): DoubleArray {
        val g = raw.max()
        if (g <= 0.0) return DoubleArray(raw.size) { FLOOR }
        return DoubleArray(raw.size) { raw[it].div(g).pow(POW).coerceIn(FLOOR, 1.0) }
    }

    /**
     * sidecar 载荷（§2.1 规格）：
     * `{"v":1,"sr":16000,"bars":96,"durMs":42080,"peaks":[0.12,…]}`（peaks 保留 2 位小数，
     * 整文件 ≈700B）。`durMs` 让 UI 免去再读 WAV 头取时长。
     */
    class Sidecar(
        val sampleRate: Int,
        val bars: Int,
        val durationMs: Long,
        val peaks: DoubleArray,
    ) {
        fun toJson(): JSONObject {
            val arr = JSONArray()
            peaks.forEach { arr.put(Math.round(it * 100.0) / 100.0) }
            return JSONObject()
                .put("v", SIDECAR_VERSION)
                .put("sr", sampleRate)
                .put("bars", bars)
                .put("durMs", durationMs)
                .put("peaks", arr)
        }

        fun matches(other: Sidecar?): Boolean =
            other != null &&
                sampleRate == other.sampleRate &&
                bars == other.bars &&
                durationMs == other.durationMs &&
                peaks.size == other.peaks.size &&
                peaks.indices.all { Math.abs(peaks[it] - other.peaks[it]) < 0.01 }

        companion object {
            /** 解析；版本不符/bars 不符/结构损坏 → null（调用方视同无缓存走懒算）。 */
            fun fromJson(text: String): Sidecar? = runCatching {
                val o = JSONObject(text)
                if (o.optInt("v", -1) != SIDECAR_VERSION) return null
                val sr = o.optInt("sr", 0)
                val bars = o.optInt("bars", 0)
                if (sr <= 0 || bars != BARS) return null
                val arr = o.optJSONArray("peaks") ?: return null
                if (arr.length() != bars) return null
                val peaks = DoubleArray(bars) { arr.optDouble(it, FLOOR).coerceIn(0.0, 1.0) }
                Sidecar(sr, bars, o.optLong("durMs", 0L), peaks)
            }.getOrNull()
        }
    }
}
