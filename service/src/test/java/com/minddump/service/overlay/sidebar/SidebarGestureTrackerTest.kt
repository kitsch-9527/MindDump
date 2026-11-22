package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarGestureTrackerTest {
    private val density = 2f

    private fun tracker() = SidebarGestureTracker(density = density)

    @Test
    fun tap_doesNothing() {
        // 对齐原生：轻点把手不开门（无障碍激活走 View.performClick）。
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.None, t.onUp(0f, 0f, 200L))
    }

    @Test
    fun smallJitter_doesNothing() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.None, t.onMove(5f, 5f))
        assertEquals(SidebarGestureResult.None, t.onUp(5f, 5f, 120L))
    }

    @Test
    fun longPress_resets_andConsumesGesture() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.Reset, t.onLongPress())
        assertEquals(SidebarGestureResult.None, t.onUp(0f, 0f, 700L))
        assertEquals(SidebarGestureResult.None, t.onMove(0f, 60f))
    }

    @Test
    fun inwardSwipe_followsFingerAndCommitsByDistance() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.SwipeStart, t.onMove(16f, 0f)) // 8dp 锁定
        assertEquals(SidebarGestureResult.SwipeMove(100f), t.onMove(100f, 0f))
        // dx=50dp ≥ 40dp → 提交
        assertEquals(SidebarGestureResult.SwipeCommit, t.onUp(100f, 0f, 300L))
    }

    @Test
    fun inwardSwipe_slowShortSwipe_bouncesBack() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.SwipeStart, t.onMove(16f, 0f))
        assertEquals(SidebarGestureResult.SwipeMove(30f), t.onMove(30f, 0f))
        // dx=15dp < 40dp，300ms 慢速 → 回弹
        assertEquals(SidebarGestureResult.SwipeCancel, t.onUp(30f, 0f, 300L))
    }

    @Test
    fun quickFlick_commitsByVelocity() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.SwipeStart, t.onMove(16f, 0f))
        assertEquals(SidebarGestureResult.SwipeMove(40f), t.onMove(40f, 0f))
        // 40px/20ms = 2px/ms ≥ flingMin 1.6px/ms(0.8dp/ms*density2) → 提交
        assertEquals(SidebarGestureResult.SwipeCommit, t.onUp(40f, 0f, 20L))
    }

    @Test
    fun leftSwipe_doesNothing() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.None, t.onMove(-60f, 0f))
        assertEquals(SidebarGestureResult.None, t.onUp(-60f, 0f, 80L))
    }

    @Test
    fun verticalDrag_winsOverSwipe() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.DragStart, t.onMove(0f, 40f))
        assertEquals(SidebarGestureResult.DragMove(20f), t.onMove(0f, 60f))
        assertEquals(SidebarGestureResult.DragEnd, t.onUp(0f, 60f, 200L))
    }

    @Test
    fun drag_staysDragEvenIfHorizontalMovementGrows() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.DragStart, t.onMove(0f, 40f))
        assertEquals(SidebarGestureResult.DragMove(30f), t.onMove(100f, 70f))
        assertEquals(SidebarGestureResult.DragEnd, t.onUp(100f, 70f, 300L))
    }

    @Test
    fun swipeLocked_staysSwipeEvenIfVerticalMovementGrows() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.SwipeStart, t.onMove(20f, 0f))
        assertEquals(SidebarGestureResult.SwipeMove(40f), t.onMove(40f, 80f))
        assertEquals(SidebarGestureResult.SwipeCancel, t.onUp(40f, 80f, 400L))
    }

    @Test
    fun cancel_endsDragAndSwipeWithoutAction() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.DragStart, t.onMove(0f, 40f))
        assertEquals(SidebarGestureResult.DragEnd, t.onCancel())
        assertEquals(SidebarGestureResult.None, t.onUp(0f, 40f, 100L))

        val s = tracker()
        s.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.SwipeStart, s.onMove(20f, 0f))
        assertEquals(SidebarGestureResult.SwipeCancel, s.onCancel())
    }

    @Test
    fun shouldCancelLongPress_usesTapTolerance() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertFalse(t.shouldCancelLongPress(4f, 0f))
        assertTrue(t.shouldCancelLongPress(20f, 0f))
    }
}
