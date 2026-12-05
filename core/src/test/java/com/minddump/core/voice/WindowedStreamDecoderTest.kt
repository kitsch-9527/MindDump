package com.minddump.core.voice

import java.util.concurrent.Executor
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 440 Hz 正弦样本（振幅 0.5 = 均匀「响」，无静音间隙）。顶层供嵌套 Harness 复用。 */
private fun sineAt(index: Int): Float = (0.5 * sin(2.0 * PI * 440.0 * index / 16_000.0)).toFloat()

/**
 * 语音流式转写一期：[WindowedStreamDecoder] 纯 JVM 行为单测（不依赖 Android）。
 *
 * 覆盖：背压（队列 ≤ 1）、分窗（0.5s partial / 6s 确认）、锚点推进与全量快照 replace 语义、
 * stale 任务头部修剪/整帧跳过、异常隔离与降级、引擎未就绪（decode=null）静默跳过、
 * 静音切点（默认探测器 + decoder 集成）、compactFrom 压缩锚点、finish 权威定稿。
 *
 * 执行器双形态：手动队列（解码慢于拾音的真实节奏）+ 同步直执行。
 */
class WindowedStreamDecoderTest {

    /** 手动队列执行器：收集 Runnable，测试显式 [runAll] 推进。 */
    private class ManualExecutor : Executor {
        val queue = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) {
            queue.addLast(command)
        }

        fun runAll() {
            while (queue.isNotEmpty()) queue.removeFirst().run()
        }
    }

    /** 同步直执行器：execute 即内联运行（验证 tick 线程内同步完成任务的形态）。 */
    private class DirectExecutor : Executor {
        override fun execute(command: Runnable) {
            command.run()
        }
    }

    /** 测试夹具：记录解码输入长度与 partial 显示流；decode 缝可配置抛异常 / 返回 null。 */
    private class Harness(private val executor: Executor) {
        val partials = mutableListOf<String>()
        val decodedSizes = mutableListOf<Int>()
        var throwNext = 0
        var nullMode = false
        var backing: FloatArray? = null
        lateinit var decoder: WindowedStreamDecoder

        fun create(): Harness {
            decoder = WindowedStreamDecoder(
                executor = executor,
                decode = { samples ->
                    decodedSizes += samples.size
                    when {
                        throwNext > 0 -> {
                            throwNext -= 1
                            throw IllegalStateException("engine boom")
                        }
                        nullMode -> null
                        else -> "D0-${samples.size}"
                    }
                },
                onPartial = { partials += it },
            )
            return this
        }

        /** 拾音线程快照缝：绝对→相对映射并 clamp（对齐真实接入点的闭包语义）。 */
        fun snap(from: Int, to: Int): FloatArray {
            val back = backing
            return if (back != null) {
                back.copyOfRange(from.coerceAtLeast(0), to.coerceAtMost(back.size))
            } else {
                val n = (to - from).coerceAtLeast(0)
                FloatArray(n) { i -> sineAt(from + i) } // 均匀正弦 = 全程响，无静音间隙
            }
        }
    }

    // ── 波形合成（正弦=响 / 零=静音，段长按 320 样本帧对齐） ──────────────────

    private fun sine(samples: Int, offset: Int = 0): FloatArray = FloatArray(samples) { i -> sineAt(offset + i) }

    private fun silence(samples: Int): FloatArray = FloatArray(samples)

    private fun concat(vararg parts: FloatArray): FloatArray {
        val out = FloatArray(parts.sumOf { it.size })
        var pos = 0
        for (p in parts) {
            p.copyInto(out, pos)
            pos += p.size
        }
        return out
    }

    // ── 1. 分窗门控：pending < 0.5s 不出 partial；≥ 0.5s 出且显示 = 解码结果 ──

    @Test
    fun `small pending produces no partial and half second produces full snapshot`() {
        val ex = ManualExecutor()
        val h = Harness(ex).create()
        h.decoder.tick(4_000, h::snap) // 0.25s < MIN_PENDING_SAMPLES
        assertTrue(h.partials.isEmpty())
        assertTrue(h.decodedSizes.isEmpty())
        assertEquals(0, ex.queue.size)
        h.decoder.tick(9_000, h::snap) // 0.5625s ≥ 0.5s
        assertEquals(1, ex.queue.size)
        ex.runAll()
        assertEquals(listOf(9_000), h.decodedSizes)
        assertEquals(listOf("D0-9000"), h.partials) // 确认前缀为空 → 显示 = 解码结果
        assertFalse(h.decoder.isDegraded())
    }

    // ── 2. partial 不推进锚点：下个 tick 仍从头全量覆盖（replace 语义） ──────

    @Test
    fun `partial does not advance anchor so next tick re-decodes same range`() {
        val ex = ManualExecutor()
        val h = Harness(ex).create()
        h.decoder.tick(9_000, h::snap)
        ex.runAll()
        h.decoder.tick(12_000, h::snap)
        ex.runAll()
        assertEquals(listOf(9_000, 12_000), h.decodedSizes) // 第二次仍解码 [0, 12k)
        assertEquals(listOf("D0-9000", "D0-12000"), h.partials)
        assertEquals(0, h.decoder.compactFrom)
    }

    // ── 3. 确认任务：推进锚点、confirmedText 累积、后续 partial = 确认 + 尾段 ──

    @Test
    fun `confirm advances anchor accumulates text and prefixes later partials`() {
        val ex = ManualExecutor()
        val h = Harness(ex).create()
        h.decoder.tick(96_000, h::snap) // ≥ 6s → 确认任务（全程响 → 硬切 = 窗尾）
        ex.runAll()
        assertEquals(96_000, h.decoder.compactFrom) // 锚点推进
        assertEquals(listOf("D0-96000"), h.partials) // 确认任务回调全量快照
        h.decoder.tick(105_000, h::snap) // pending 9k ≥ 0.5s → partial
        ex.runAll()
        assertEquals(listOf(9_000), h.decodedSizes.drop(1)) // 尾窗只解码新增段
        assertEquals(listOf("D0-96000", "D0-96000D0-9000"), h.partials) // 显示 = 确认 + 尾段
    }

    // ── 4. stale 任务：确认后执行被修剪（effFrom 推进）/ 整帧跳过 ────────────

    @Test
    fun `task queued behind a confirm is pruned at execution`() {
        val ex = ManualExecutor()
        val h = Harness(ex).create()
        h.decoder.tick(96_000, h::snap) // 确认任务入队（未执行，busy）
        val finals = mutableListOf<String>()
        // finish 不受 busy 门闩，FIFO 排在确认之后；执行时锚点已前移 → 头部被修剪
        h.decoder.finish(110_000, h::snap) { finals += it }
        ex.runAll()
        assertEquals(listOf(96_000, 14_000), h.decodedSizes) // 定稿只补解码尾段 [96k, 110k)
        assertEquals(listOf("D0-96000D0-14000"), finals)
    }

    @Test
    fun `fully covered stale frame is skipped entirely`() {
        val ex = ManualExecutor()
        val h = Harness(ex).create()
        h.decoder.tick(96_000, h::snap) // 确认任务入队
        val finals = mutableListOf<String>()
        h.decoder.finish(96_000, h::snap) { finals += it } // 窗 [0, 96k) 将被确认整帧覆盖
        ex.runAll()
        assertEquals(listOf(96_000), h.decodedSizes) // effFrom >= to → 整帧跳过，无重复解码
        assertEquals(listOf("D0-96000"), finals) // final = confirmedText
    }

    // ── 5. busy 背压：任务未执行时第二次 tick 不投新任务（队列 ≤ 1） ─────────

    @Test
    fun `busy latch drops subsequent ticks while a task is queued`() {
        val ex = ManualExecutor()
        val h = Harness(ex).create()
        h.decoder.tick(9_000, h::snap)
        h.decoder.tick(20_000, h::snap) // busy → 直接返回
        assertEquals(1, ex.queue.size)
        ex.runAll()
        assertEquals(listOf(9_000), h.decodedSizes)
        assertEquals(listOf("D0-9000"), h.partials)
    }

    // ── 6. 异常隔离：1 次失败后续恢复；连续 3 次降级（partial 停投，finish 仍工作）──

    @Test
    fun `single decode failure recovers while three consecutive degrade`() {
        val ex = ManualExecutor()
        val h = Harness(ex).create()
        h.throwNext = 1
        h.decoder.tick(9_000, h::snap)
        ex.runAll()
        assertTrue(h.partials.isEmpty())
        assertFalse(h.decoder.isDegraded())
        h.decoder.tick(9_500, h::snap)
        ex.runAll()
        assertEquals("D0-9500", h.partials.single()) // 成功清零连败计数 → 恢复

        val ex2 = ManualExecutor()
        val h2 = Harness(ex2).create()
        h2.throwNext = 3
        repeat(3) { i ->
            h2.decoder.tick(9_000 + i * 1_000, h2::snap)
            ex2.runAll()
        }
        assertTrue(h2.decoder.isDegraded())
        val sizesAfterDegrade = h2.decodedSizes.size
        h2.decoder.tick(20_000, h2::snap) // 降级：不再投 partial
        ex2.runAll()
        assertEquals(sizesAfterDegrade, h2.decodedSizes.size)
        val finals = mutableListOf<String>()
        h2.decoder.finish(30_000, h2::snap) { finals += it } // finish 仍工作
        ex2.runAll()
        assertEquals(listOf("D0-30000"), finals) // 确认前缀为空 + 尾段解码
    }

    // ── 7. decode 返回 null（引擎未就绪）：静默跳过，不计失败、不降级 ─────────

    @Test
    fun `null decode result is skipped silently and never degrades`() {
        val ex = ManualExecutor()
        val h = Harness(ex).create()
        h.nullMode = true
        repeat(5) { i ->
            h.decoder.tick(9_000 + i * 1_000, h::snap)
            ex.runAll()
        }
        assertTrue(h.partials.isEmpty())
        assertFalse(h.decoder.isDegraded())
        assertTrue(h.decodedSizes.isNotEmpty()) // decode 缝被反复探测
        h.nullMode = false
        h.decoder.tick(20_000, h::snap)
        ex.runAll()
        assertEquals("D0-20000", h.partials.single()) // 引擎就绪后正常出 partial
    }

    // ── 8. finish = confirmedText + 尾段解码 ─────────────────────────────────

    @Test
    fun `finish returns confirmed text plus tail decode`() {
        val ex = ManualExecutor()
        val h = Harness(ex).create()
        h.decoder.tick(96_000, h::snap)
        ex.runAll() // 确认 "D0-96000"，锚点 = 96k
        h.decoder.tick(105_000, h::snap)
        ex.runAll() // partial（不推进锚点）
        val finals = mutableListOf<String>()
        h.decoder.finish(110_000, h::snap) { finals += it }
        ex.runAll()
        assertEquals(listOf("D0-96000D0-14000"), finals) // 尾段 [96k, 110k)
        assertEquals(listOf(96_000, 9_000, 14_000), h.decodedSizes)
    }

    // ── 9. 静音切点：切点落在静音间隙末端；全程响 → 硬切兜底 ─────────────────

    @Test
    fun `silence cut lands at gap end and hard cuts when always loud`() {
        val detector = DefaultSilenceCutDetector()
        // 0.5s 响 + 0.3s 静音 + 0.5s 响：切点 = 间隙末端 = 0.8s = 12_800
        val withGap = concat(sine(8_000), silence(4_800), sine(8_000, offset = 12_800))
        assertEquals(12_800, detector.findCutIndex(withGap, 16_000))
        // 全程响：无间隙 → 硬切 = samples.size
        assertEquals(16_000, detector.findCutIndex(sine(16_000), 16_000))
        // 静音延伸到窗尾：间隙末端 = 窗尾
        val trailing = concat(sine(9_600), silence(6_400))
        assertEquals(16_000, detector.findCutIndex(trailing, 16_000))
        // 全静音窗：峰值为 0 无有效阈值 → 硬切兜底
        assertEquals(4_000, detector.findCutIndex(silence(4_000), 16_000))
    }

    // ── 9b/10. decoder 集成：确认切点停在间隙末端；compactFrom = 新锚点（直执行器形态）──

    @Test
    fun `confirm cut stops at silence gap and compactFrom mirrors new anchor`() {
        val h = Harness(DirectExecutor()).create()
        // 5.5s 响 + 0.4s 静音 + 1.1s 响 = 7s（112_000）；尾部 1.5s 回搜 → 切点 = 5.9s = 94_400
        h.backing = concat(sine(88_000), silence(6_400), sine(17_600, offset = 94_400))
        h.decoder.tick(112_000, h::snap)
        assertEquals(94_400, h.decoder.compactFrom) // 锚点停在静音间隙末端
        assertEquals(listOf(94_400), h.decodedSizes) // 只解码 [0, 94_400)
        assertEquals(listOf("D0-94400"), h.partials)
    }

    @Test
    fun `compactFrom equals new anchor after confirm executes`() {
        val h = Harness(DirectExecutor()).create()
        h.decoder.tick(96_000, h::snap) // 直执行器：入队即执行
        assertEquals(96_000, h.decoder.compactFrom)
        assertTrue(h.partials.isNotEmpty())
    }
}
