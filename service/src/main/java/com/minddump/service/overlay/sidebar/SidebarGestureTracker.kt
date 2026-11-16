package com.minddump.service.overlay.sidebar

import kotlin.math.abs
import kotlin.math.hypot

/** 把手手势的纯分类结果；View/Controller 只负责执行。 */
sealed interface SidebarGestureResult {
    data object None : SidebarGestureResult
    data object DragStart : SidebarGestureResult
    data class DragMove(val dyPx: Float) : SidebarGestureResult
    data object DragEnd : SidebarGestureResult
    data object Open : SidebarGestureResult
    data object Reset : SidebarGestureResult
}

/**
 * 把手手势判定（21 号 §3.3）：
 * - 轻点 <250ms 且位移 <8dp → 打开
 * - 右滑 dx ≥24dp 且横向主导 → 打开
 * - 纵向位移 ≥12dp 且纵向主导 → 拖拽
 * - 长按 600ms（由 View 定时器触发）→ 重置
 *
 * 纯 Kotlin，无 Android 依赖，便于 JVM 单测。
 */
class SidebarGestureTracker(
    private val density: Float,
    private val tapMaxMs: Long = 250L,
    private val tapMaxMoveDp: Float = 8f,
    private val rightSwipeMinDp: Float = 24f,
    private val dragMinDp: Float = 12f,
) {
    private enum class Mode { UNDECIDED, DRAG, SWIPE, CONSUMED }

    private var mode = Mode.UNDECIDED
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var lastY = 0f

    private val tapMaxMovePx = tapMaxMoveDp * density
    private val rightSwipeMinPx = rightSwipeMinDp * density
    private val dragMinPx = dragMinDp * density

    fun onDown(x: Float, y: Float, timeMs: Long) {
        mode = Mode.UNDECIDED
        downX = x
        downY = y
        lastY = y
        downTimeMs = timeMs
    }

    fun onMove(x: Float, y: Float): SidebarGestureResult {
        val dx = x - downX
        val dy = y - downY
        when (mode) {
            Mode.UNDECIDED -> {
                if (abs(dy) >= dragMinPx && abs(dy) > abs(dx)) {
                    mode = Mode.DRAG
                    lastY = y
                    return SidebarGestureResult.DragStart
                }
                if (dx >= rightSwipeMinPx && dx > abs(dy)) {
                    mode = Mode.SWIPE
                    return SidebarGestureResult.None
                }
                if (hypot(dx, dy) > tapMaxMovePx) {
                    // 超过轻点容差但未达到拖拽/右滑阈值：不再触发轻点/长按。
                    mode = Mode.CONSUMED
                }
                return SidebarGestureResult.None
            }

            Mode.DRAG -> {
                val delta = y - lastY
                lastY = y
                return SidebarGestureResult.DragMove(delta)
            }

            Mode.SWIPE, Mode.CONSUMED -> return SidebarGestureResult.None
        }
    }

    fun onUp(x: Float, y: Float, timeMs: Long): SidebarGestureResult {
        val result = when (mode) {
            Mode.DRAG -> SidebarGestureResult.DragEnd
            Mode.SWIPE -> SidebarGestureResult.Open
            Mode.CONSUMED -> SidebarGestureResult.None
            Mode.UNDECIDED -> {
                val dx = x - downX
                val dy = y - downY
                val moved = hypot(dx, dy)
                when {
                    timeMs - downTimeMs <= tapMaxMs && moved <= tapMaxMovePx -> SidebarGestureResult.Open
                    dx >= rightSwipeMinPx && dx > abs(dy) -> SidebarGestureResult.Open
                    else -> SidebarGestureResult.None
                }
            }
        }
        mode = Mode.CONSUMED
        return result
    }

    /** 长按定时器到点；只有尚未判定为拖拽/右滑/超距时才重置。 */
    fun onLongPress(): SidebarGestureResult {
        if (mode != Mode.UNDECIDED) return SidebarGestureResult.None
        mode = Mode.CONSUMED
        return SidebarGestureResult.Reset
    }

    fun onCancel(): SidebarGestureResult {
        val result = if (mode == Mode.DRAG) SidebarGestureResult.DragEnd else SidebarGestureResult.None
        mode = Mode.CONSUMED
        return result
    }

    /** View 在移动超过轻点容差时取消长按定时器。 */
    fun shouldCancelLongPress(x: Float, y: Float): Boolean {
        return hypot(x - downX, y - downY) > tapMaxMovePx
    }
}
