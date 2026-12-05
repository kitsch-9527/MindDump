package com.minddump.core.trigger.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeGestureDetectorTest {

    private var now = 0L
    private var timerDelay: Long? = null
    private val events = mutableListOf<VolumeGestureEvent>()
    private val haptics = mutableListOf<VolumeHaptic>()

    private fun fireTimer() {
        val d = timerDelay ?: error("no timer scheduled")
        now += d
        timerDelay = null
        detector.onTimer(now)
    }

    private val detector = VolumeGestureDetector(
        nowMs = { now },
        postTimer = { delay -> timerDelay = if (delay > 0) delay else null },
        onEvent = { events.add(it) },
        onHaptic = { haptics.add(it) },
    )

    private fun keyDown() = detector.onKeyDown(now)
    private fun keyUp() = detector.onKeyUp(now)

    @Test
    fun `short press replays volume and emits nothing`() {
        keyDown()
        now += 100
        keyUp()
        assertTrue(detector.consumeShortPressReplay())
        assertTrue(events.isEmpty())
        assertEquals(listOf(VolumeHaptic.DOWN), haptics)
    }

    @Test
    fun `release inside keyboard zone triggers keyboard mode`() {
        keyDown()
        fireTimer() // → T_kb 微震 + KeyboardArmed
        assertTrue(events.first() is VolumeGestureEvent.KeyboardArmed)
        assertTrue(haptics.contains(VolumeHaptic.KEYBOARD_ZONE))
        now += 30
        keyUp()
        val last = events.last()
        assertTrue(last is VolumeGestureEvent.Triggered)
        assertFalse((last as VolumeGestureEvent.Triggered).voice)
    }

    @Test
    fun `hold past trigger starts voice session`() {
        keyDown()
        fireTimer() // T_kb
        fireTimer() // T_trigger
        val last = events.last()
        assertTrue(last is VolumeGestureEvent.Triggered)
        assertTrue((last as VolumeGestureEvent.Triggered).voice)
        assertEquals(VolumeGestureDetector.DEFAULT_T_TRIGGER_MS, last.holdMs)
        assertTrue(haptics.contains(VolumeHaptic.TRIGGER))
    }

    @Test
    fun `hold past latch emits latched and key up keeps recording`() {
        detector.updateThresholds(220, 650, 800)
        keyDown()
        fireTimer() // T_kb
        fireTimer() // T_trigger
        events.clear()
        fireTimer() // T_latch
        val last = events.single()
        assertTrue(last is VolumeGestureEvent.Latched)
        assertTrue(haptics.contains(VolumeHaptic.LATCH))
        assertTrue(detector.isSessionLatched())

        now += 100
        keyUp()
        val up = events.last()
        assertTrue(up is VolumeGestureEvent.KeyUp)
        assertTrue((up as VolumeGestureEvent.KeyUp).latched)
        // 手势状态机随松手回到 IDLE（录音继续由会话语义保证：KeyUp(latched) 被会话侧忽略）
        assertFalse(detector.isSessionLatched())
    }

    @Test
    fun `latch disabled keeps hold-to-talk semantics`() {
        detector.updateThresholds(220, 650, 0)
        keyDown()
        fireTimer() // T_kb
        fireTimer() // T_trigger
        events.clear()
        // 不再有 latch 定时
        now += 5_000
        keyUp()
        val up = events.single()
        assertTrue(up is VolumeGestureEvent.KeyUp && !up.latched)
    }

    @Test
    fun `short tap while latched stops session`() {
        detector.updateThresholds(220, 650, 800)
        keyDown()
        fireTimer(); fireTimer(); fireTimer() // → LATCHED
        events.clear()
        keyDown()
        now += 100
        keyUp()
        assertTrue(events.single() is VolumeGestureEvent.StopTap)
        assertFalse(detector.isSessionLatched())
    }

    @Test
    fun `long hold while latched restarts new voice session`() {
        detector.updateThresholds(220, 650, 800)
        keyDown(); fireTimer(); fireTimer(); fireTimer() // → LATCHED
        val oldTraceId = events.filterIsInstance<VolumeGestureEvent.Triggered>().first().traceId
        events.clear()
        keyDown()
        fireTimer() // tapStart + T_trigger → 停旧（保留文本）+ 新一轮按下
        assertEquals(1, events.size)
        val up = events[0]
        assertTrue(up is VolumeGestureEvent.KeyUp && up.latched)
        assertEquals(oldTraceId, up.traceId)
        fireTimer(); fireTimer() // 新手势链：T_kb → T_trigger
        val trig = events.last()
        assertTrue(trig is VolumeGestureEvent.Triggered && trig.voice)
    }

    @Test
    fun `threshold update clamps values`() {
        detector.updateThresholds(50, 5_000, -1)
        // T_kb 低于下限 → clamp 到 150：按下 149ms 内松手仍是短按
        keyDown()
        now += 149
        keyUp()
        assertTrue(detector.consumeShortPressReplay())
    }

    @Test
    fun `cancel resets state without events`() {
        keyDown()
        detector.cancelCurrentPress()
        assertTrue(events.isEmpty())
        keyDown() // 可重新开始
        now += 100
        keyUp()
        assertTrue(detector.consumeShortPressReplay())
    }
}
