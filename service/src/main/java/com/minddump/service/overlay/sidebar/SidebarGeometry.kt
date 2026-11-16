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
 * 智能侧边栏 v2 几何（21 号 §3.2/§3.4）。
 *
 * 所有函数只做 Int/Float 数学；density 由调用方传入，便于单测覆盖不同屏幕。
 */
object SidebarGeometry {
    const val EDGE_GAP_MIN_DP = 16f
    const val EDGE_GAP_EXTRA_DP = 6f
    const val PANEL_MAX_WIDTH_DP = 300f
    const val PANEL_VERTICAL_GAP_DP = 16f
    const val HANDLE_EXTRA_SAFE_DP = 8f
    const val HANDLE_Y_MIN_PCT = 0.08f
    const val HANDLE_Y_MAX_PCT = 0.92f

    /** 视觉胶囊外缘距屏幕边缘：至少 16dp；有系统返回手势 inset 时再让 6dp。 */
    fun edgeGapPx(
        metrics: SidebarScreenMetrics,
        side: SidebarSide,
        density: Float,
    ): Int {
        val gestureInset = when (side) {
            SidebarSide.LEFT -> metrics.leftGestureInsetPx
            SidebarSide.RIGHT -> metrics.rightGestureInsetPx
        }
        val minimum = (EDGE_GAP_MIN_DP * density).roundToInt()
        val safe = gestureInset + (EDGE_GAP_EXTRA_DP * density).roundToInt()
        return max(minimum, safe)
    }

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

    /** 面板宽度：默认 300dp，窄屏按左右留白收敛。 */
    fun panelWidthPx(
        metrics: SidebarScreenMetrics,
        side: SidebarSide,
        density: Float,
    ): Int {
        val gap = edgeGapPx(metrics, side, density)
        val maxWidth = (PANEL_MAX_WIDTH_DP * density).roundToInt()
        return min(maxWidth, metrics.widthPx - 2 * gap).coerceAtLeast(0)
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

    /** 面板顶部：贴近把手高度，但不越出上下安全区。 */
    fun panelTopPx(
        metrics: SidebarScreenMetrics,
        handleYPct: Float,
        panelHeightPx: Int,
        density: Float,
    ): Int {
        val gap = (PANEL_VERTICAL_GAP_DP * density).roundToInt()
        val topGap = metrics.topInsetPx + gap
        val bottomGap = metrics.bottomInsetPx + gap
        val maxTop = metrics.heightPx - bottomGap - panelHeightPx
        val desired = (handleYPct.coerceIn(HANDLE_Y_MIN_PCT, HANDLE_Y_MAX_PCT) * metrics.heightPx)
            .roundToInt() - panelHeightPx / 2
        if (maxTop < topGap) return topGap
        return desired.coerceIn(topGap, maxTop)
    }
}
