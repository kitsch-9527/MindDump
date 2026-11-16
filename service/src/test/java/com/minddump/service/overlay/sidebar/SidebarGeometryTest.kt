package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Test

class SidebarGeometryTest {
    private val density = 2.75f

    @Test
    fun edgeGap_hasMinimum16dp_withoutGestureInset() {
        val metrics = SidebarScreenMetrics(widthPx = 1080, heightPx = 2400)
        assertEquals(44, SidebarGeometry.edgeGapPx(metrics, SidebarSide.RIGHT, density))
    }

    @Test
    fun edgeGap_followsSystemGestureInset() {
        val metrics = SidebarScreenMetrics(
            widthPx = 1080,
            heightPx = 2400,
            leftGestureInsetPx = 30,
            rightGestureInsetPx = 60,
        )
        assertEquals(77, SidebarGeometry.edgeGapPx(metrics, SidebarSide.RIGHT, density))
        assertEquals(47, SidebarGeometry.edgeGapPx(metrics, SidebarSide.LEFT, density))
    }

    @Test
    fun handleCenter_clampsToSafeArea() {
        val metrics = SidebarScreenMetrics(
            widthPx = 1080,
            heightPx = 2400,
            topInsetPx = 80,
            bottomInsetPx = 60,
        )
        val windowH = (96 * density).toInt() // 264
        assertEquals(
            234,
            SidebarGeometry.handleCenterYPx(metrics, 0.08f, windowH, density),
        )
        assertEquals(
            1200,
            SidebarGeometry.handleCenterYPx(metrics, 0.5f, windowH, density),
        )
        assertEquals(
            2186,
            SidebarGeometry.handleCenterYPx(metrics, 0.92f, windowH, density),
        )
    }

    @Test
    fun handleYOffset_matchesCenter() {
        val metrics = SidebarScreenMetrics(widthPx = 1080, heightPx = 2400)
        val windowH = (96 * density).toInt()
        assertEquals(0, SidebarGeometry.handleWindowYOffsetPx(metrics, 0.5f, windowH, density))
        assertEquals(
            SidebarGeometry.handleCenterYPx(metrics, 0.08f, windowH, density) - 1200,
            SidebarGeometry.handleWindowYOffsetPx(metrics, 0.08f, windowH, density),
        )
    }

    @Test
    fun handlePctFromOffset_roundTrips() {
        val metrics = SidebarScreenMetrics(widthPx = 1080, heightPx = 2400)
        assertEquals(0.5f, SidebarGeometry.handleYPctFromWindowYOffset(metrics, 0), 0.0001f)
        assertEquals(
            0.08f,
            SidebarGeometry.handleYPctFromWindowYOffset(metrics, -1200),
            0.0001f,
        )
        assertEquals(
            0.9167f,
            SidebarGeometry.handleYPctFromWindowYOffset(metrics, 1000),
            0.0001f,
        )
    }

    @Test
    fun panelWidth_isAdaptive() {
        val wide = SidebarScreenMetrics(widthPx = 1080, heightPx = 2400)
        assertEquals(825, SidebarGeometry.panelWidthPx(wide, SidebarSide.RIGHT, density))

        val narrow = SidebarScreenMetrics(widthPx = 700, heightPx = 2400)
        assertEquals(612, SidebarGeometry.panelWidthPx(narrow, SidebarSide.RIGHT, density))
    }

    @Test
    fun panelTop_followsHandleAndClamps() {
        val metrics = SidebarScreenMetrics(
            widthPx = 1080,
            heightPx = 2400,
            topInsetPx = 80,
            bottomInsetPx = 60,
        )
        val panelH = 800
        assertEquals(
            800,
            SidebarGeometry.panelTopPx(metrics, 0.5f, panelH, density),
        )
        assertEquals(
            124,
            SidebarGeometry.panelTopPx(metrics, 0.08f, panelH, density),
        )
        assertEquals(
            1496,
            SidebarGeometry.panelTopPx(metrics, 0.92f, panelH, density),
        )
    }

    @Test
    fun panelMaxHeight_excludesSystemBarsAndGaps() {
        val metrics = SidebarScreenMetrics(
            widthPx = 1080,
            heightPx = 2400,
            topInsetPx = 80,
            bottomInsetPx = 60,
        )
        assertEquals(2172, SidebarGeometry.panelMaxHeightPx(metrics, density))
    }
}
