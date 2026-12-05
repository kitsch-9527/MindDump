package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Test

class PanelDismissTrackerTest {
    private val density = 2f

    private fun tracker(side: SidebarSide) = PanelDismissTracker(density = density, side = side)

    // ── 外滑符号随侧别翻转：右停靠外滑 = x 增大，左停靠 = x 减小 ─────────────────

    @Test
    fun outwardSign_mirrorsBySide() {
        assertEquals(1f, PanelDismissTracker.outwardSign(SidebarSide.RIGHT))
        assertEquals(-1f, PanelDismissTracker.outwardSign(SidebarSide.LEFT))
    }

    @Test
    fun rightSide_outwardSwipeFollowsFingerAndCommitsByDistance() {
        val t = tracker(SidebarSide.RIGHT)
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.SwipeStart, t.onMove(16f, 0f)) // 8dp ≥ 6dp 锁定
        assertEquals(SidebarGestureResult.SwipeMove(100f), t.onMove(100f, 0f))
        // dx=50dp ≥ 40dp → 提交关门
        assertEquals(SidebarGestureResult.SwipeCommit, t.onUp(100f, 0f, 300L))
    }

    @Test
    fun leftSide_outwardSwipeFollowsFingerAndCommitsByDistance() {
        val t = tracker(SidebarSide.LEFT)
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.SwipeStart, t.onMove(-16f, 0f))
        // dx 恒为正（外滑量），符号差异已在 inwardSign 内消化（与把手侧别约定一致）。
        assertEquals(SidebarGestureResult.SwipeMove(100f), t.onMove(-100f, 0f))
        assertEquals(SidebarGestureResult.SwipeCommit, t.onUp(-100f, 0f, 300L))
    }

    @Test
    fun shortSlowSwipe_bouncesBack() {
        val t = tracker(SidebarSide.RIGHT)
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.SwipeStart, t.onMove(16f, 0f))
        assertEquals(SidebarGestureResult.SwipeMove(60f), t.onMove(60f, 0f))
        // dx=30dp < 40dp，300ms 慢速 → 回弹复开
        assertEquals(SidebarGestureResult.SwipeCancel, t.onUp(60f, 0f, 300L))
    }

    @Test
    fun inwardSwipe_doesNothing() {
        // 向屏幕内侧滑（右停靠 = x 减小）不是关门手势。
        val t = tracker(SidebarSide.RIGHT)
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.None, t.onMove(-60f, 0f))
        assertEquals(SidebarGestureResult.None, t.onUp(-60f, 0f, 80L))
    }

    @Test
    fun verticalDrag_winsOverSwipe() {
        val t = tracker(SidebarSide.RIGHT)
        t.onDown(0f, 0f, 0L)
        // 纵向主导：滚动列表不触发关门（tracker 进 DRAG 态，上报由调用方忽略）。
        assertEquals(SidebarGestureResult.DragStart, t.onMove(4f, 40f))
        assertEquals(SidebarGestureResult.DragEnd, t.onUp(4f, 80f, 300L))
    }

    @Test
    fun cancel_bouncesBack() {
        val t = tracker(SidebarSide.RIGHT)
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.SwipeStart, t.onMove(16f, 0f))
        assertEquals(SidebarGestureResult.SwipeCancel, t.onCancel())
    }

    // ── 跟手曲线：reveal = 1 - dx / span，钳制 [0,1] ────────────────────────────

    @Test
    fun revealFor_followsCurveAndClamps() {
        assertEquals(1f, PanelDismissTracker.revealFor(0f, spanPx = 200f))
        assertEquals(0.5f, PanelDismissTracker.revealFor(100f, spanPx = 200f))
        assertEquals(0f, PanelDismissTracker.revealFor(200f, spanPx = 200f))
        // 超出跨度 / 反向位移钳边。
        assertEquals(0f, PanelDismissTracker.revealFor(300f, spanPx = 200f))
        assertEquals(1f, PanelDismissTracker.revealFor(-50f, spanPx = 200f))
        // span 退化钳到 1px：不除零，dx≫span 按全滑出处理。
        assertEquals(0f, PanelDismissTracker.revealFor(100f, spanPx = 0f))
    }
}
