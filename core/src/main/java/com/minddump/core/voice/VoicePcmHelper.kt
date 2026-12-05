package com.minddump.core.voice

import java.io.File
import java.io.FileInputStream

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
     * 波形 sidecar（T1 转换顺带，波形条设计稿 §2.3）：转换成功即同步写
     * `<同名>.peaks.json`（转换循环内零成本顺带产出，此处只落盘）。sidecar 写失败
     * 不影响转换结果（纯派生缓存，可由 [getOrComputePeaks] 懒算重建）。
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
        return VoiceRecordingPcmToWav.convertPcm16MonoToWav(
            pcmFile,
            wavFile,
            sampleRate,
            onPeaks = { peaks -> runCatching { writePeaksSidecar(wavFile, peaks, sampleRate) } },
        ).fold(
            onSuccess = { wavFile.absolutePath },
            onFailure = { pcmFile.delete(); null },
        )
    }

    // ── 波形 sidecar（§2.1/§2.3/§2.7）：纯派生缓存，WAV 是唯一真相 ──────────────

    /** 写 sidecar；返回是否成功。 */
    fun writePeaksSidecar(wavFile: File, peaks: DoubleArray, sampleRate: Int): Boolean {
        val durationMs = wavFile.length().let { len ->
            if (len <= 44L) 0L else (len - 44L) / 2 * 1000L / sampleRate
        }
        val sidecar = WaveformPeaks.Sidecar(sampleRate, WaveformPeaks.BARS, durationMs, peaks)
        return runCatching {
            WaveformPeaks.sidecarFileFor(wavFile).writeText(sidecar.toJson().toString())
        }.isSuccess
    }

    /**
     * 读 sidecar（缓存直读路径）。以下任一情形返回 null（调用方走懒算）：
     * 文件缺失 / JSON 解析失败 / 版本不符（§2.1）/ peaks 大小不符 /
     * WAV 比缓存新（T3 mtime 失效，防手改或工具重写 WAV 后读到陈旧轮廓）。
     */
    fun readPeaksSidecar(wavFile: File): WaveformPeaks.Sidecar? {
        val sidecarFile = WaveformPeaks.sidecarFileFor(wavFile)
        if (!sidecarFile.isFile) return null
        val parsed = WaveformPeaks.Sidecar.fromJson(sidecarFile.readText()) ?: return null
        if (wavFile.isFile && wavFile.lastModified() > sidecarFile.lastModified()) return null
        return parsed
    }

    /**
     * 从 WAV 计算 96 桶峰值（T2 懒算路径）：跳 44B 头后流式扫全量 PCM16 样本。
     * 非 44B 头 WAV / 空数据返回 null。
     */
    fun computePeaksForWav(wavFile: File, sampleRate: Int = 16_000): WaveformPeaks.Sidecar? =
        runCatching {
            val dataBytes = wavFile.length() - 44L
            if (dataBytes < 2L) return null
            val totalSamples = dataBytes / 2
            val acc = WaveformPeaks.Accumulator(totalSamples)
            java.io.DataInputStream(java.io.BufferedInputStream(FileInputStream(wavFile))).use { inp ->
                var skipped = 0L
                while (skipped < 44L) {
                    val s = inp.skip(44L - skipped)
                    if (s <= 0L) return null
                    skipped += s
                }
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = inp.read(buf)
                    if (n <= 0) break
                    acc.feed(buf, 0, n)
                }
            }
            WaveformPeaks.Sidecar(
                sampleRate,
                WaveformPeaks.BARS,
                totalSamples * 1000L / sampleRate,
                acc.result(),
            )
        }.getOrNull()

    /**
     * 波形条 RPC 数据源（§5 getVoiceWaveform）：sidecar 命中 → `(sidecar, "cached")`；
     * 缺失/失效 → 懒算并补写缓存 → `(sidecar, "computed")`；WAV 不可读 → null。
     */
    fun getOrComputePeaks(wavFile: File, sampleRate: Int = 16_000): Pair<WaveformPeaks.Sidecar, String>? {
        if (!wavFile.isFile) return null
        readPeaksSidecar(wavFile)?.let { return it to "cached" }
        val computed = computePeaksForWav(wavFile, sampleRate) ?: return null
        runCatching { writePeaksSidecar(wavFile, computed.peaks, sampleRate) }
        return computed to "computed"
    }

    /**
     * 清理孤儿 PCM：PCM 是瞬时文件（转 WAV 成功即删），任何在清理时刻仍存在的 `.pcm`
     * 都是异常残留（进程被杀、宿主强退导致 finalize/discard 未跑），一律删除。
     *
     * 新会话开录前调用（残留只会串挂语义错误，不会误删活动会话——活动会话的 PCM
     * 此时还没创建）。返回删除文件数。
     */
    fun cleanupOrphanPcm(voiceDir: File): Int {
        if (!voiceDir.isDirectory) return 0
        val children = voiceDir.listFiles() ?: return 0
        var removed = 0
        for (f in children) {
            if (f.isFile && f.extension.lowercase() == "pcm" && f.delete()) removed++
        }
        return removed
    }

    /**
     * 清理孤儿 WAV：未被任何胶囊引用的 `.wav`（宿主强退/进程被杀导致「未保存关闭即删」
     * 语义未执行的兜底）。被引用的（含回收站行）一律保留。
     *
     * 波形 sidecar 随同清理（§2.7）：孤儿 WAV 删除时连带删同名 `.peaks.json`；
     * WAV 已不存在的残留 sidecar 一并删除（WAV 是唯一真相，无 WAV 的缓存无存在价值）。
     *
     * 仅在**进程启动**（桥 init）时调用：此刻本进程无活动会话、无 pending WAV，
     * 所有未引用 WAV 均为孤儿。返回删除文件数（含 sidecar）。
     */
    fun cleanupOrphanWav(voiceDir: File, referencedWavPaths: Collection<String>): Int {
        if (!voiceDir.isDirectory) return 0
        val referenced = referencedWavPaths.map { File(it).absolutePath }.toSet()
        val children = voiceDir.listFiles() ?: return 0
        var removed = 0
        for (f in children) {
            if (f.isFile && f.extension.lowercase() == "wav" && f.absolutePath !in referenced && f.delete()) {
                removed++
                val sidecar = WaveformPeaks.sidecarFileFor(f)
                if (sidecar.isFile && sidecar.delete()) removed++
            }
        }
        // WAV 已不存在的残留 sidecar（上次删除未遂/手工删 WAV 等）
        for (f in children) {
            if (!f.isFile || !f.name.endsWith(".peaks.json")) continue
            val wav = File(f.parentFile, f.name.removeSuffix(".peaks.json") + ".wav")
            if (!wav.isFile && f.delete()) removed++
        }
        return removed
    }
}
