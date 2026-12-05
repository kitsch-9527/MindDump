package com.minddump.core.voice

import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService

// ============================================================================
// Windowed Stream Decoder（语音流式转写一期）
// ============================================================================

/**
 * 确认切点探测器：在给定波形里从尾部回搜低能量静音间隙，返回**间隙末端索引**（相对
 * [samples]，即响声恢复处）；找不到间隙返回 `samples.size`（硬切=窗尾）。
 *
 * 纯函数契约：不修改入参、不持有状态，可独立单测。替换实现（如 VAD）只需换注入点。
 */
interface SilenceCutDetector {
    fun findCutIndex(samples: FloatArray, sampleRate: Int): Int
}

/**
 * 默认切点探测：20ms 帧 RMS + 峰值相对阈值。
 *
 * 阈值 = 本窗内最大帧 RMS × [WindowedStreamDecoder.SILENCE_RMS_FACTOR]（相对峰值，
 * 自适应增益差异）；从尾部回搜找连续 ≥ [WindowedStreamDecoder.GAP_FRAMES] 帧
 * （150ms）低于阈值的间隙，返回间隙末端。全程响/全静音 → 硬切兜底（窗尾）。
 */
class DefaultSilenceCutDetector : SilenceCutDetector {
    override fun findCutIndex(samples: FloatArray, sampleRate: Int): Int {
        if (samples.isEmpty()) return 0
        val frameCount = (samples.size + FRAME_SAMPLES - 1) / FRAME_SAMPLES
        val frameRms = FloatArray(frameCount)
        var peak = 0f
        for (f in 0 until frameCount) {
            val start = f * FRAME_SAMPLES
            val end = minOf(start + FRAME_SAMPLES, samples.size)
            var sum = 0.0
            for (i in start until end) {
                val s = samples[i].toDouble()
                sum += s * s
            }
            val rms = kotlin.math.sqrt(sum / (end - start)).toFloat()
            frameRms[f] = rms
            if (rms > peak) peak = rms
        }
        val threshold = peak * SILENCE_RMS_FACTOR
        if (threshold <= 0f) return samples.size // 全静音窗：峰值 0 无有效阈值 → 硬切
        // 尾部回搜：找到的第一个（即最靠后的）足长间隙即切点；过短的毛刺间隙跳过继续向前
        var i = frameCount - 1
        while (i >= 0) {
            if (frameRms[i] < threshold) {
                var j = i
                while (j >= 0 && frameRms[j] < threshold) j--
                if (i - j >= GAP_FRAMES) {
                    // 间隙 = 帧 (j+1..i)，末端 = 响声恢复处 = 帧 i+1 起点
                    return ((i + 1) * FRAME_SAMPLES).coerceAtMost(samples.size)
                }
                i = j
            } else {
                i--
            }
        }
        return samples.size
    }

    private companion object {
        /** 20ms 帧 @16 kHz。 */
        private const val FRAME_SAMPLES = 320
        /** 间隙最少帧数（7 帧 = 150ms）。 */
        private const val GAP_FRAMES = 7
        /** 静音阈值 = 峰值帧 RMS × 0.15。 */
        private const val SILENCE_RMS_FACTOR = 0.15f
    }
}

/**
 * 分窗流式解码调度器（语音流式转写一期核心）。
 *
 * 职责：把拾音线程持续累积的绝对坐标波形切成「partial 尾窗」与「确认块」两类解码任务，
 * 投给单线程 [executor] 串行执行，使显示流（partial）与内存占用（确认压缩）解耦于拾音线程。
 *
 * 设计取舍：
 * - **partial = 全量快照（replace 语义）**：partial 文本 = 已确认前缀 confirmedText + 当前尾窗
 *   解码结果，覆盖式下发（冻结契约 `voicePartial{text,seq,engine}`），消费端整体替换显示，
 *   不做增量拼接。
 * - **AI 两阶段引擎替换走 [decode] 注入缝**：本类不感知具体 ASR 引擎；引擎未就绪由 decode
 *   返回 null 表达（静默跳过、不计失败、锚点不动，下个 tick 重试），引擎替换/预热无需改动本类。
 * - **快照取于调用线程**：[tick]/[finish] 的 snapshot 闭包在调用（拾音）线程同步执行——acc 正被
 *   拾音线程并发写入，快照只能取于该线程；捕获的 FloatArray 不可变，安全跨越线程边界。
 * - **异常隔离**：单帧解码异常计连败，≥ [MAX_CONSECUTIVE_FAILURES] 次置 degraded——此后
 *   [tick] 不再投 partial（确认任务保留作内存兜底）；[finish] 始终工作。
 * - **内存压缩**：确认任务推进锚点后更新 [compactFrom]，拾音线程据此在下一 tick 左移丢弃
 *   已确认样本；确认任务即使解码失败也推进锚点（该段文本放弃，换内存有界）。
 *
 * 坐标系统：调用方持有绝对样本坐标（自会话起点累计；内存压缩后由调用方维护 baseOffset，
 * snapshot 闭包负责绝对→相对映射并 clamp）。decoder 内部只用绝对坐标。
 *
 * @param sampleRate 采样率（默认 16 kHz）。
 * @param executor 单线程执行器，任务 FIFO；测试可注入同步执行器。
 * @param decode 解码缝：null = 引擎未就绪（静默跳过，不计失败）；抛异常 = 本帧失败。
 * @param onPartial partial 显示文本回调（全量快照 replace 语义；在解码执行器线程回调，
 *   Android 侧自行 mainHandler.post）。
 * @param silenceCut 确认切点探测器。
 */
class WindowedStreamDecoder(
    private val sampleRate: Int = 16_000,
    private val executor: Executor,
    private val decode: (FloatArray) -> String?,
    private val onPartial: (String) -> Unit,
    private val silenceCut: SilenceCutDetector = DefaultSilenceCutDetector(),
) {

    /**
     * 确认任务推进锚点后的新锚点（绝对坐标）：拾音线程据此在下一 tick 左移丢弃已确认样本。
     * 写：解码执行器线程；读：拾音线程。
     */
    @Volatile
    var compactFrom: Int = 0
        private set

    /** 确认锚点（绝对坐标）。写：执行器线程（确认任务）；读：拾音线程（tick/finish）。 */
    @Volatile
    private var anchorOffset: Int = 0

    /** 已确认前缀文本。仅解码执行器线程读写（单线程 FIFO 保证序）。 */
    private val confirmedText = StringBuilder()

    /** 背压门闩：true = 有任务在执行/排队，tick 直接返回（队列 ≤ 1）。 */
    @Volatile
    private var busy = false

    /** 连续解码失败计数（仅执行器线程写）。 */
    private var consecutiveFailures = 0

    /** 连败 ≥ [MAX_CONSECUTIVE_FAILURES] 置位：tick 不再投 partial，finish 仍工作。 */
    @Volatile
    private var degraded = false

    /** 是否已降级（连续解码失败过多）。 */
    fun isDegraded(): Boolean = degraded

    // ------------------------------------------------------------------
    // Public API（tick/finish 均为拾音线程调用）
    // ------------------------------------------------------------------

    /**
     * 拾音线程每 ~450ms 调一次。snapshot 必须在 tick 调用线程同步执行（见类 KDoc）。
     *
     * 分窗：pending = absoluteLen - anchorOffset；< [MIN_PENDING_SAMPLES] 跳过（碎片不解）；
     * ≥ [CONFIRM_CHUNK_SAMPLES] 投确认任务（推进锚点+压缩内存），否则投 partial 任务
     * （只刷新显示，不推进锚点）。busy 期间直接返回（队列 ≤ 1，背压）。
     */
    fun tick(absoluteLen: Int, snapshot: (from: Int, to: Int) -> FloatArray) {
        if (busy) return
        val from = anchorOffset
        val pending = absoluteLen - from
        if (pending < MIN_PENDING_SAMPLES) return
        val confirm = pending >= CONFIRM_CHUNK_SAMPLES
        if (degraded && !confirm) return // 降级后不再投 partial；确认任务保留作内存兜底
        val window = snapshot(from, absoluteLen)
        enqueue {
            runTask(enqueuedFrom = from, window = window, confirm = confirm)
        }
    }

    /**
     * 投定稿任务（FIFO 排在已入队任务之后，不受 busy 门闩——定稿必须发生）。
     * 结果 = confirmedText + 尾段（[anchorOffset, absoluteLen)）解码；onFinal 在解码
     * 执行器线程回调。降级/异常时尾段尽力而为：返回已确认前缀。
     */
    fun finish(absoluteLen: Int, snapshot: (from: Int, to: Int) -> FloatArray, onFinal: (String) -> Unit) {
        val from = anchorOffset
        val window = if (absoluteLen > from) snapshot(from, absoluteLen) else FloatArray(0)
        enqueue {
            try {
                // 尾段修剪：入队后若有确认任务先行执行，已被确认覆盖的头部不再重复解码
                val effFrom = maxOf(from, anchorOffset)
                val headTrim = effFrom - from
                val tail = if (headTrim < window.size) window.copyOfRange(headTrim, window.size) else FloatArray(0)
                val tailText = (decodeSafely(tail) as? Decoded.Ok)?.text ?: ""
                onFinal(confirmedText.toString() + tailText)
            } catch (t: Throwable) {
                // 任务级兜底（decode 内部已隔离，此处防御闭包外异常）：至少交还已确认前缀
                countFailure()
                onFinal(confirmedText.toString())
            }
        }
    }

    /** 关停解码执行器（ExecutorService 才有 shutdown 语义；在途任务自然跑完）。 */
    fun release() {
        (executor as? ExecutorService)?.shutdown()
    }

    // ------------------------------------------------------------------
    // 任务执行（仅解码执行器线程）
    // ------------------------------------------------------------------

    private fun runTask(enqueuedFrom: Int, window: FloatArray, confirm: Boolean) {
        try {
            // effFrom：修剪被先行确认任务覆盖的头部（stale 任务防御；finish 不经 busy 门闩，
            // 会与确认任务同队，入队后锚点可能已前移）。整帧被覆盖 → 跳过。
            val effFrom = maxOf(enqueuedFrom, anchorOffset)
            val headTrim = effFrom - enqueuedFrom
            if (headTrim >= window.size) return
            val usable = if (headTrim > 0) window.copyOfRange(headTrim, window.size) else window
            if (confirm) runConfirm(effFrom, usable) else runPartial(usable)
        } catch (t: Throwable) {
            countFailure()
        }
    }

    /**
     * 确认任务：先在窗尾 ≤1.5s 回搜静音切点定 cutTo（间隙末端；找不到硬切=窗尾），
     * 解码 [effFrom, cutTo) 追加进确认前缀，推进锚点与 [compactFrom]，回调全量快照 partial。
     * 引擎未就绪 → 整帧跳过（锚点不动，下个 tick 重试）；解码失败 → 文本放弃但锚点仍推进
     * （内存有界优先）。
     */
    private fun runConfirm(effFrom: Int, window: FloatArray) {
        val searchFrom = (window.size - SILENCE_SEARCH_SAMPLES).coerceAtLeast(0)
        val tail = if (searchFrom > 0) window.copyOfRange(searchFrom, window.size) else window
        val cutRel = (searchFrom + silenceCut.findCutIndex(tail, sampleRate))
            .coerceIn(0, window.size)
        when (val outcome = decodeSafely(window.copyOfRange(0, cutRel))) {
            Decoded.NotReady -> Unit
            Decoded.Failed -> advanceAnchor(effFrom + cutRel)
            is Decoded.Ok -> {
                confirmedText.append(outcome.text)
                advanceAnchor(effFrom + cutRel)
                onPartial(confirmedText.toString())
            }
        }
    }

    /** partial 任务：解码当前尾窗，显示 = 确认前缀 + 结果（全量快照 replace 语义），不推进锚点。 */
    private fun runPartial(window: FloatArray) {
        when (val outcome = decodeSafely(window)) {
            Decoded.NotReady -> Unit
            Decoded.Failed -> Unit
            is Decoded.Ok -> onPartial(confirmedText.toString() + outcome.text)
        }
    }

    /** 推进确认锚点并发布压缩点（拾音线程下一 tick 据此左移丢弃样本）。 */
    private fun advanceAnchor(to: Int) {
        anchorOffset = to
        compactFrom = to
    }

    /** 解码缝的异常隔离包装：空窗不解；null=引擎未就绪；异常计连败并降级判定。 */
    private fun decodeSafely(samples: FloatArray): Decoded {
        if (samples.isEmpty()) {
            consecutiveFailures = 0
            return Decoded.Ok("")
        }
        return try {
            val text = decode(samples)
            when {
                text == null -> Decoded.NotReady
                else -> {
                    consecutiveFailures = 0
                    Decoded.Ok(text)
                }
            }
        } catch (t: Throwable) {
            countFailure()
            Decoded.Failed
        }
    }

    private fun countFailure() {
        consecutiveFailures++
        if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) degraded = true
    }

    /** 入队并置门闩；任务 finally 复位门闩。执行器已 shutdown（release 竞态）则放弃任务并复位。 */
    private fun enqueue(task: () -> Unit) {
        busy = true
        try {
            executor.execute {
                try {
                    task()
                } catch (t: Throwable) {
                    countFailure()
                } finally {
                    busy = false
                }
            }
        } catch (t: Throwable) {
            busy = false
        }
    }

    private sealed interface Decoded {
        data class Ok(val text: String) : Decoded
        data object NotReady : Decoded
        data object Failed : Decoded
    }

    companion object {
        /** 确认块阈值：pending ≥ 6s（96_000 @16 kHz）触发确认任务。 */
        const val CONFIRM_CHUNK_SAMPLES = 96_000

        /** partial 最小 pending：0.5s（8_000），避免碎片解码。 */
        const val MIN_PENDING_SAMPLES = 8_000

        /** 确认任务尾部静音回搜窗：1.5s（24_000）。 */
        const val SILENCE_SEARCH_SAMPLES = 24_000

        /** 能量帧长：20ms（320 @16 kHz）。 */
        const val FRAME_SAMPLES = 320

        /** 静音间隙最少帧数：7 帧 = 150ms。 */
        const val GAP_FRAMES = 7

        /** 静音阈值系数：帧 RMS < 窗内峰值 RMS × 0.15 视为低能量。 */
        const val SILENCE_RMS_FACTOR = 0.15f

        /** 连续解码失败降级阈值。 */
        const val MAX_CONSECUTIVE_FAILURES = 3
    }
}
