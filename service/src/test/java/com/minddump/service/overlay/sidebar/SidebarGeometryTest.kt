package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        // 2dp 贴边 + 4dp 胶囊（§12.10：视觉再收窄）+ 21dp 内侧捕获区 = 27dp 触发条。
        assertEquals((27 * density).roundToInt(), SidebarGeometry.handleHotWidthPx(density))
    }

    @Test
    fun handleWindowHeight_isV2Constant() {
        // 23 号 §12.10 用户定案：把手只是触发入口，只显示灰条——胶囊坞（mini）整体移除，
        // 窗口高度回归 v2 常量（76+20=96dp），与内容/待办彻底无关。
        assertEquals((96 * density).roundToInt(), SidebarGeometry.handleWindowHeightPx(density))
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
    fun panelWidth_capsAt224dp_andShrinksOnNarrowScreens() {
        // 2026-11-29 用户定案：面板宽收到与功能条同宽 224dp（原 v4 300dp 太宽）。
        val wide = SidebarScreenMetrics(widthPx = 1080, heightPx = 2400)
        assertEquals((224 * density).roundToInt(), SidebarGeometry.panelWidthPx(wide, density))
        assertEquals(SidebarGeometry.TOOL_RAIL_WIDTH_DP, SidebarGeometry.PANEL_MAX_WIDTH_DP)

        // 500px 屏：扣除左右 24dp 后不足 224dp 上限，随留白收敛 min(224, w−48dp)。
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
    fun panelTop_raisesByTenPercentOfScreenHeight() {
        val metrics = SidebarScreenMetrics(
            widthPx = 1080,
            heightPx = 2400,
            topInsetPx = 80,
            bottomInsetPx = 60,
        )
        // 2026-11-29 用户定案：展开态在居中基础上上移 10% 屏高（2400×10%=240）。
        // 居中 800 → 560；高度 2200 时上移会被 topGap 124 钳住。
        assertEquals(0.10f, SidebarGeometry.PANEL_VERTICAL_RAISE_PCT, 0f)
        assertEquals(560, SidebarGeometry.panelTopPx(metrics, 800, density, verticalRaisePct = 0.10f))
        assertEquals(124, SidebarGeometry.panelTopPx(metrics, 2200, density, verticalRaisePct = 0.10f))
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

    // ── v4 收起功能条态（24 号 §4.2/Q10）────────────────────────────────────────

    @Test
    fun capsuleHeight_isSharedByPillsAndCollapsedRail() {
        // 2026-11-28 用户定案「同高同形」：功能条 / 待办胶囊 / 最近胶囊共用 36dp 基准，
        // 收起态窗口高度直接取该值（原功能条独立 56dp）。
        assertEquals(36f, SidebarGeometry.CAPSULE_HEIGHT_DP, 0f)
        assertEquals(SidebarGeometry.CAPSULE_HEIGHT_DP, SidebarGeometry.PANEL_COLLAPSED_HEIGHT_DP, 0f)
        assertEquals((36 * density).roundToInt(), SidebarGeometry.panelCollapsedHeightPx(density))
    }

    // ── 功能条胶囊宽度（2026-11-28 用户定案「缩短各功能间距」）────────────────────

    @Test
    fun toolRailWidth_wrapsFiveButtonsTightly() {
        // 左右各 8dp + 5 钮 ×40dp + 钮间 2dp = 224dp（原撑满面板 300dp，钮被摊开）。
        val metrics = SidebarScreenMetrics(widthPx = 1080, heightPx = 2400)
        assertEquals(224f, SidebarGeometry.TOOL_RAIL_WIDTH_DP, 0f)
        assertEquals((224 * density).roundToInt(), SidebarGeometry.toolRailWidthPx(metrics, density))
    }

    @Test
    fun toolRailWidth_neverExceedsPanelWidth() {
        // 极窄屏：面板随左右留白收敛到 224dp 以下时，功能条跟着收敛、不超出面板。
        val narrow = SidebarScreenMetrics(widthPx = 500, heightPx = 2400)
        val panel = SidebarGeometry.panelWidthPx(narrow, density)
        assertTrue(panel < (224 * density).roundToInt())
        assertEquals(panel, SidebarGeometry.toolRailWidthPx(narrow, density))
    }

    @Test
    fun collapsedTop_verticallyAlignsHandleCenter() {
        val metrics = SidebarScreenMetrics(
            widthPx = 1080,
            heightPx = 2400,
            topInsetPx = 80,
            bottomInsetPx = 60,
        )
        val collapsedH = (36 * density).roundToInt() // 99
        // 收起态中心 = 把手中心：top = handleCenterY − 胶囊高/2。
        // handleCenterY(0.08)=234（既有钳制）→ 234−49=185。
        assertEquals(234 - collapsedH / 2, SidebarGeometry.collapsedPanelTopPx(metrics, 0.08f, density))
        assertEquals(1200 - collapsedH / 2, SidebarGeometry.collapsedPanelTopPx(metrics, 0.5f, density))
        assertEquals(2186 - collapsedH / 2, SidebarGeometry.collapsedPanelTopPx(metrics, 0.92f, density))
    }

    @Test
    fun collapsedTop_clampsToSafeArea() {
        val metrics = SidebarScreenMetrics(
            widthPx = 1080,
            heightPx = 2400,
            topInsetPx = 80,
            bottomInsetPx = 60,
        )
        val collapsedH = (36 * density).roundToInt()
        val gap = (16 * density).roundToInt()
        val topGap = 80 + gap // 124
        val maxTop = 2400 - 60 - gap - collapsedH // 2197
        // 极端把手位仍不出安全区（desired 钳制回 [topGap, maxTop]）。
        assertTrue(SidebarGeometry.collapsedPanelTopPx(metrics, 0.0f, density) >= topGap)
        assertTrue(SidebarGeometry.collapsedPanelTopPx(metrics, 1.0f, density) <= maxTop)

        // 矮屏：maxTop < topGap 时退化到 topGap（不崩、可见）。
        // 300px < topInset + bottomInset + 2×gap + 胶囊高（80+60+88+99），确实落进退化分支。
        val tiny = SidebarScreenMetrics(widthPx = 720, heightPx = 300, topInsetPx = 80, bottomInsetPx = 60)
        assertEquals(topGap, SidebarGeometry.collapsedPanelTopPx(tiny, 0.5f, density))
    }

    @Test
    fun expandedGeometry_unchangedByCollapsedAddition() {
        // 展开态几何回归：v3 基准 + 2026-11-29 上移 10% 屏高（居中 800 → 560）。
        val metrics = SidebarScreenMetrics(
            widthPx = 1080,
            heightPx = 2400,
            topInsetPx = 80,
            bottomInsetPx = 60,
        )
        assertEquals(
            560,
            SidebarGeometry.panelTopPx(
                metrics,
                800,
                density,
                SidebarGeometry.PANEL_VERTICAL_RAISE_PCT,
            ),
        )
        assertEquals((224 * density).roundToInt(), SidebarGeometry.panelWidthPx(metrics, density))
    }
}
