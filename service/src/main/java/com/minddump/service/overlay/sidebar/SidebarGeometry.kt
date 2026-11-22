package com.minddump.service.overlay.sidebar

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 当前屏幕与系统 insets 的纯快照（不依赖 Android View，便于 JVM 单测）。 */
data class SidebarScreenMetrics(
    val widthPx: Int,
    val heightPx: Int,
    val topInsetPx: Int = 0,
    val bottomInsetPx: Int = 0,
    val leftGestureInsetPx: Int = 0,
    val rightGestureInsetPx: Int = 0,
)

/**
 * 智能侧边栏 v2 几何（21 号 §3.2/§3.4；把手贴边参数对齐 ColorOS 原生智能侧边栏实测值）。
 *
 * 所有函数只做 Int/Float 数学；density 由调用方传入，便于单测覆盖不同屏幕。
 */
object SidebarGeometry {
    /**
     * 面板宽度：224dp，与功能条胶囊同宽（2026-11-29 用户定案：原 v4 300dp 太宽）。
     * 与 [TOOL_RAIL_WIDTH_DP] 同值——功能条正好撑满面板，待办/最近胶囊不再比功能条宽。
     */
    const val PANEL_MAX_WIDTH_DP = 224f
    const val PANEL_EDGE_MARGIN_DP = 24f
    const val PANEL_VERTICAL_GAP_DP = 16f

    /**
     * 展开态面板相对屏幕垂直中心的上移比例（2026-11-29 用户定案：上移 10% 屏高）。
     * 收起态仍对齐把手原位，不受此值影响。
     */
    const val PANEL_VERTICAL_RAISE_PCT = 0.10f
    const val HANDLE_EDGE_INSET_DP = 2f
    const val HANDLE_PILL_WIDTH_DP = 4f
    const val HANDLE_PILL_HEIGHT_DP = 76f
    const val HANDLE_HOT_EXTRA_DP = 21f
    const val HANDLE_EXTRA_SAFE_DP = 8f
    const val HANDLE_Y_MIN_PCT = 0.08f
    const val HANDLE_Y_MAX_PCT = 0.92f

    /**
     * 把手触发条宽度（= 把手窗口宽度）：贴边留白 + 视觉胶囊 + 内侧捕获区。
     * 原生触发条仅 ~8dp 宽但依赖系统级边缘检测；非系统应用取 ~28dp 近似等效手感。
     */
    fun handleHotWidthPx(density: Float): Int =
        ((HANDLE_EDGE_INSET_DP + HANDLE_PILL_WIDTH_DP + HANDLE_HOT_EXTRA_DP) * density)
            .roundToInt()

    /**
     * 把手窗口高度恒定（23 号 §12.10 用户定案）：把手只是触发入口，仅灰条——
     * 胶囊坞（mini）整体移除，v2 的 胶囊 76 + 20 余量，与任何内容无关。
     */
    fun handleWindowHeightPx(density: Float): Int =
        ((HANDLE_PILL_HEIGHT_DP + 20f) * density).roundToInt()

    /** 面板外缘距屏幕边缘：固定 24dp（对齐 ColorOS 原生面板实测边距）。 */
    fun panelEdgeMarginPx(density: Float): Int =
        (PANEL_EDGE_MARGIN_DP * density).roundToInt()

    /** 把手窗口中心 Y 的像素值（带安全区钳制）。 */
    fun handleCenterYPx(
        metrics: SidebarScreenMetrics,
        handleYPct: Float,
        windowHeightPx: Int,
        density: Float,
    ): Int {
        val pct = handleYPct.coerceIn(HANDLE_Y_MIN_PCT, HANDLE_Y_MAX_PCT)
        val safe = (HANDLE_EXTRA_SAFE_DP * density).roundToInt()
        val topLimit = metrics.topInsetPx + windowHeightPx / 2 + safe
        val bottomLimit = metrics.heightPx - metrics.bottomInsetPx - windowHeightPx / 2 - safe
        if (bottomLimit < topLimit) return metrics.heightPx / 2
        return (pct * metrics.heightPx).roundToInt().coerceIn(topLimit, bottomLimit)
    }

    /** WindowManager `CENTER_VERTICAL` 下的 y 偏移。 */
    fun handleWindowYOffsetPx(
        metrics: SidebarScreenMetrics,
        handleYPct: Float,
        windowHeightPx: Int,
        density: Float,
    ): Int {
        val center = handleCenterYPx(metrics, handleYPct, windowHeightPx, density)
        return center - metrics.heightPx / 2
    }

    /** 拖拽结束后回写 DataStore 的百分比。 */
    fun handleYPctFromWindowYOffset(
        metrics: SidebarScreenMetrics,
        windowYOffsetPx: Int,
    ): Float {
        if (metrics.heightPx <= 0) return 0.5f
        // gravity=CENTER_VERTICAL 时窗口中心 = 屏幕中心 + yOffset。
        val center = metrics.heightPx / 2 + windowYOffsetPx
        return (center.toFloat() / metrics.heightPx).coerceIn(HANDLE_Y_MIN_PCT, HANDLE_Y_MAX_PCT)
    }

    /** 面板宽度：224dp（与功能条胶囊同宽，2026-11-29 定案），窄屏按左右留白收敛。 */
    fun panelWidthPx(
        metrics: SidebarScreenMetrics,
        density: Float,
    ): Int {
        val margin = panelEdgeMarginPx(density)
        val maxWidth = (PANEL_MAX_WIDTH_DP * density).roundToInt()
        return min(maxWidth, metrics.widthPx - 2 * margin).coerceAtLeast(0)
    }

    /** 面板最大高度：上下各 16dp + 系统栏安全区。 */
    fun panelMaxHeightPx(
        metrics: SidebarScreenMetrics,
        density: Float,
    ): Int {
        val gap = (PANEL_VERTICAL_GAP_DP * density).roundToInt()
        return (metrics.heightPx - metrics.topInsetPx - metrics.bottomInsetPx - 2 * gap)
            .coerceAtLeast(0)
    }

    /**
     * 面板顶部：屏幕垂直居中后整体上移 [verticalRaisePct] × 屏高
     * （对齐原生：面板位置与把手 Y 无关），仍受安全区钳制。
     */
    fun panelTopPx(
        metrics: SidebarScreenMetrics,
        panelHeightPx: Int,
        density: Float,
        verticalRaisePct: Float = 0f,
    ): Int {
        val gap = (PANEL_VERTICAL_GAP_DP * density).roundToInt()
        val topGap = metrics.topInsetPx + gap
        val maxTop = metrics.heightPx - metrics.bottomInsetPx - gap - panelHeightPx
        if (maxTop < topGap) return topGap
        val raisePx = (verticalRaisePct.coerceIn(0f, 1f) * metrics.heightPx).roundToInt()
        val desired = (metrics.heightPx - panelHeightPx) / 2 - raisePx
        return desired.coerceIn(topGap, maxTop)
    }

    /**
     * 胶囊行高（2026-11-28 用户定案「同高同形」）：功能条、待办胶囊、最近胶囊共用同一基准
     * （原功能条 56dp 收窄到与最近胶囊同高）。只放数值便于 JVM 单测，UI 侧按 dp 换算。
     */
    const val CAPSULE_HEIGHT_DP = 36f

    /**
     * 收起功能条态（v4 Q10）：面板收缩为只剩功能条胶囊（高 = [CAPSULE_HEIGHT_DP]），
     * 垂直对齐把手原位（中心 = handleCenterY）。展开态几何全部不动。
     */
    const val PANEL_COLLAPSED_HEIGHT_DP = CAPSULE_HEIGHT_DP

    fun panelCollapsedHeightPx(density: Float): Int =
        (PANEL_COLLAPSED_HEIGHT_DP * density).roundToInt()

    // ── 功能条胶囊宽度（2026-11-28 用户定案「缩短各功能间距」）──────────────────────
    // 原功能条撑满面板宽（300dp），5 钮被 SpaceEvenly 摊开、钮心距 ≈57dp；
    // 现按内容包紧：左右各 8dp + 5 钮 ×40dp + 钮间 2dp = 224dp，钮心距 ≈41dp。

    const val TOOL_RAIL_PADDING_DP = 8f
    const val TOOL_RAIL_GAP_DP = 2f
    const val TOOL_BUTTON_WIDTH_DP = 40f
    const val TOOL_BUTTON_COUNT = 5

    /** 功能条胶囊宽度（dp）：UI 侧定宽与收起态窗口宽度共用，保证窗口收缩后不多裁不少露。 */
    const val TOOL_RAIL_WIDTH_DP =
        TOOL_RAIL_PADDING_DP * 2 +
            TOOL_BUTTON_WIDTH_DP * TOOL_BUTTON_COUNT +
            TOOL_RAIL_GAP_DP * (TOOL_BUTTON_COUNT - 1)

    /** 功能条胶囊宽度（px），不超过面板宽（极窄屏随面板收敛）。 */
    fun toolRailWidthPx(
        metrics: SidebarScreenMetrics,
        density: Float,
    ): Int = (TOOL_RAIL_WIDTH_DP * density).roundToInt().coerceAtMost(panelWidthPx(metrics, density))

    /** 收起态顶部：把手中心 − 胶囊高/2，钳制到展开态同款安全区；矮屏退化 topGap。 */
    fun collapsedPanelTopPx(
        metrics: SidebarScreenMetrics,
        handleYPct: Float,
        density: Float,
    ): Int {
        val collapsedHeightPx = panelCollapsedHeightPx(density)
        val gap = (PANEL_VERTICAL_GAP_DP * density).roundToInt()
        val topGap = metrics.topInsetPx + gap
        val maxTop = metrics.heightPx - metrics.bottomInsetPx - gap - collapsedHeightPx
        if (maxTop < topGap) return topGap
        val desired = handleCenterYPx(metrics, handleYPct, handleWindowHeightPx(density), density) -
            collapsedHeightPx / 2
        return desired.coerceIn(topGap, maxTop)
    }
}
