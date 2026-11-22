package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

class SidebarGeometryTest {
    private val density = 2.75f

    @Test
    fun panelEdgeMargin_isFixed24dp() {
        assertEquals((24 * density).roundToInt(), SidebarGeometry.panelEdgeMarginPx(density))
    }

    @Test
    fun handleHotWidth_isInsetPlusPillPlusCatch() {
        // 2dp 贴边 + 5dp 胶囊 + 21dp 内侧捕获区 = 28dp 触发条。
        assertEquals((28 * density).roundToInt(), SidebarGeometry.handleHotWidthPx(density))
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
    fun panelWidth_capsAt146dp_andShrinksOnNarrowScreens() {
        val wide = SidebarScreenMetrics(widthPx = 1080, heightPx = 2400)
        assertEquals((146 * density).roundToInt(), SidebarGeometry.panelWidthPx(wide, density))

        // 500px 屏：扣除左右 24dp 后不足 146dp 上限，随留白收敛。
        val narrow = SidebarScreenMetrics(widthPx = 500, heightPx = 2400)
        assertEquals(500 - 2 * (24 * density).roundToInt(), SidebarGeometry.panelWidthPx(narrow, density))
    }

    @Test
    fun panelTop_centersOnScreen_andClampsToSafeArea() {
        val metrics = SidebarScreenMetrics(
            widthPx = 1080,
            heightPx = 2400,
            topInsetPx = 80,
            bottomInsetPx = 60,
        )
        // 面板 800 高：屏幕居中 = (2400-800)/2 = 800，且在安全区范围内。
        assertEquals(800, SidebarGeometry.panelTopPx(metrics, 800, density))

        // 面板过高时钳制到状态栏 + 16dp 间隙。
        assertEquals(124, SidebarGeometry.panelTopPx(metrics, 2200, density))
        assertEquals(124, SidebarGeometry.panelTopPx(metrics, 2400, density))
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
