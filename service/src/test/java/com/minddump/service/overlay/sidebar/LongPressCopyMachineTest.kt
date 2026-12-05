package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 展开卡「复制」钮长按 = 截图（27 号 Q16）：600ms 达阈触发长按、提前松手 = 短按复制、
 * 移出钮面取消。进度 0→1 由 UI 帧驱动 tick 重算。纯逻辑：时钟注入，无 Android 依赖。
 */
class LongPressCopyMachineTest {

    private class Harness {
        var now = 0L
        val longPresses = mutableListOf<Long>()
        val shortPresses = mutableListOf<Long>()
        val progress = mutableListOf<Float>()
        val haptics = mutableListOf<Int>()
        val machine = LongPressCopyMachine(
            nowMs = { now },
            onLongPress = { longPresses += now },
            onShortPress = { shortPresses += now },
            onProgress = { progress += it },
            onPressStartHaptic = { haptics += now.toInt() },
        )
    }

    @Test
    fun `holding past threshold fires long press exactly once`() {
        val h = Harness()
        h.machine.onDown()
        h.now = LongPressCopyMachine.HOLD_THRESHOLD_MS
        h.machine.tick()
        h.now += 100
        h.machine.tick() // 达阈后继续 tick 不得重复触发

        assertEquals(1, h.longPresses.size)
        assertEquals(LongPressCopyMachine.HOLD_THRESHOLD_MS, h.longPresses[0])
    }

    @Test
    fun `progress ramps from zero to one and haptic fires once on down`() {
        val h = Harness()
        h.machine.onDown()
        h.now = 300
        h.machine.tick()
        h.now = LongPressCopyMachine.HOLD_THRESHOLD_MS
        h.machine.tick()

        assertEquals(listOf(0f, 0.5f, 1f), h.progress)
        assertEquals(1, h.haptics.size) // 轻震一次，不随 tick 重复
    }

    @Test
    fun `early release is a short press and resets the hold`() {
        val h = Harness()
        h.machine.onDown()
        h.now = 300
        h.machine.tick()
        h.machine.onUp()

        assertEquals(1, h.shortPresses.size)
        assertEquals(0, h.longPresses.size)
        assertFalse(h.machine.holding)
        assertEquals(0f, h.progress.last())
    }

    @Test
    fun `release after long press fired does not short press`() {
        val h = Harness()
        h.machine.onDown()
        h.now = LongPressCopyMachine.HOLD_THRESHOLD_MS + 50
        h.machine.tick()
        h.machine.onUp()

        assertEquals(1, h.longPresses.size)
        assertEquals(0, h.shortPresses.size)
    }

    @Test
    fun `pointer leave cancels without any press action`() {
        val h = Harness()
        h.machine.onDown()
        h.now = 300
        h.machine.tick()
        h.machine.onLeave()

        assertEquals(0, h.shortPresses.size)
        assertEquals(0, h.longPresses.size)
        assertFalse(h.machine.holding)
    }

    @Test
    fun `re-arms after cancel for a fresh hold`() {
        val h = Harness()
        h.machine.onDown()
        h.machine.onLeave()
        h.machine.onDown()
        h.now = LongPressCopyMachine.HOLD_THRESHOLD_MS
        h.machine.tick()

        assertEquals(1, h.longPresses.size)
        assertTrue(h.machine.holding)
    }
}
