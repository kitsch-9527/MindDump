package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarGestureTrackerTest {
    private val density = 2f

    private fun tracker() = SidebarGestureTracker(density = density)

    @Test
    fun tap_opens() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.Open, t.onUp(0f, 0f, 200L))
    }

    @Test
    fun smallJitter_stillTaps() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.None, t.onMove(5f, 5f))
        assertEquals(SidebarGestureResult.Open, t.onUp(5f, 5f, 120L))
    }

    @Test
    fun longPress_resets_andUpDoesNotOpen() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.Reset, t.onLongPress())
        assertEquals(SidebarGestureResult.None, t.onUp(0f, 0f, 700L))
    }

    @Test
    fun rightSwipe_opens() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.None, t.onMove(60f, 0f))
        assertEquals(SidebarGestureResult.Open, t.onUp(60f, 0f, 80L))
    }

    @Test
    fun leftSwipe_doesNotOpen() {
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
    fun movementBeyondTapTolerance_butBelowThresholds_doesNotOpenOrReset() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.None, t.onMove(20f, 0f))
        assertEquals(SidebarGestureResult.None, t.onUp(20f, 0f, 100L))
        assertEquals(SidebarGestureResult.None, t.onLongPress())
    }

    @Test
    fun cancel_endsDragWithoutOpen() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertEquals(SidebarGestureResult.DragStart, t.onMove(0f, 40f))
        assertEquals(SidebarGestureResult.DragEnd, t.onCancel())
        assertEquals(SidebarGestureResult.None, t.onUp(0f, 40f, 100L))
    }

    @Test
    fun shouldCancelLongPress_usesTapTolerance() {
        val t = tracker()
        t.onDown(0f, 0f, 0L)
        assertFalse(t.shouldCancelLongPress(4f, 0f))
        assertTrue(t.shouldCancelLongPress(20f, 0f))
    }
}
