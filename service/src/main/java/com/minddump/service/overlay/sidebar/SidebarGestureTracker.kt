package com.minddump.service.overlay.sidebar

import kotlin.math.abs
import kotlin.math.hypot

/** 把手手势的纯分类结果；View/Controller 只负责执行。 */
sealed interface SidebarGestureResult {
    data object None : SidebarGestureResult

    /** 内滑意图锁定（横向主导，≥[SidebarGestureTracker.swipeLockMinDp]）→ 面板开始跟手。 */
    data object SwipeStart : SidebarGestureResult

    /** 内滑进行中；dxPx 为相对按下点的累计横向位移，驱动面板滑出比例。 */
    data class SwipeMove(val dxPx: Float) : SidebarGestureResult

    /** 松手提交：位移或速度达标 → 面板定格展开。 */
    data object SwipeCommit : SidebarGestureResult

    /** 松手回弹：未达标 → 面板收回。 */
    data object SwipeCancel : SidebarGestureResult

    data object DragStart : SidebarGestureResult
    data class DragMove(val dyPx: Float) : SidebarGestureResult
    data object DragEnd : SidebarGestureResult
    data object Reset : SidebarGestureResult
}

/**
 * 把手手势判定（对齐 ColorOS 原生：内滑是连续手势，轻点不触发）：
 * - 内滑：横向主导且内滑分量 ≥6dp 锁定意图 → 之后每次 MOVE 上报累计内滑位移（面板跟手）；
 *   松手时位移 ≥40dp 或速度 ≥0.8dp/ms 提交，否则回弹
 * - 纵向位移 ≥12dp 且纵向主导 → 拖拽
 * - 轻点：不触发任何动作（原生把手轻点不开门；无障碍激活走 View.performClick）
 * - 长按 600ms（由 View 定时器触发）→ 重置
 *
 * [inwardSign] 把 view-local 的 x 位移换算成"内滑为正"：
 * 左侧把手内滑 = x 增大（+1），右侧把手内滑 = x 减小（-1）。
 * 纯 Kotlin，无 Android 依赖，便于 JVM 单测。
 */
class SidebarGestureTracker(
    private val density: Float,
    var inwardSign: Float = 1f,
    private val swipeLockMinDp: Float = 6f,
    private val commitDxMinDp: Float = 40f,
    private val flingMinVelocityDpPerMs: Float = 0.8f,
    private val tapMaxMoveDp: Float = 8f,
    private val dragMinDp: Float = 12f,
) {
    private enum class Mode { UNDECIDED, DRAG, SWIPE, CONSUMED }

    private var mode = Mode.UNDECIDED
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var lastY = 0f

    private val swipeLockMinPx = swipeLockMinDp * density
    private val commitDxMinPx = commitDxMinDp * density
    private val flingMinVelocityPxPerMs = flingMinVelocityDpPerMs * density
    private val tapMaxMovePx = tapMaxMoveDp * density
    private val dragMinPx = dragMinDp * density

    fun onDown(x: Float, y: Float, timeMs: Long) {
        mode = Mode.UNDECIDED
        downX = x
        downY = y
        lastY = y
        downTimeMs = timeMs
    }

    fun onMove(x: Float, y: Float): SidebarGestureResult {
        val inwardDx = (x - downX) * inwardSign
        val dy = y - downY
        return when (mode) {
            Mode.UNDECIDED -> when {
                abs(dy) >= dragMinPx && abs(dy) > abs(inwardDx) -> {
                    mode = Mode.DRAG
                    lastY = y
                    SidebarGestureResult.DragStart
                }

                // 内滑意图锁定：少量内滑位移即跟随（对齐原生小位移即开的手感）。
                inwardDx >= swipeLockMinPx && abs(inwardDx) > abs(dy) -> {
                    mode = Mode.SWIPE
                    SidebarGestureResult.SwipeStart
                }

                else -> SidebarGestureResult.None
            }

            Mode.DRAG -> {
                val delta = y - lastY
                lastY = y
                SidebarGestureResult.DragMove(delta)
            }

            Mode.SWIPE -> SidebarGestureResult.SwipeMove(inwardDx)
            Mode.CONSUMED -> SidebarGestureResult.None
        }
    }

    fun onUp(x: Float, y: Float, timeMs: Long): SidebarGestureResult {
        val result = when (mode) {
            Mode.DRAG -> SidebarGestureResult.DragEnd
            Mode.SWIPE -> {
                val inwardDx = (x - downX) * inwardSign
                val dtMs = (timeMs - downTimeMs).coerceAtLeast(1L)
                val velocityPxPerMs = inwardDx / dtMs
                if (inwardDx >= commitDxMinPx || velocityPxPerMs >= flingMinVelocityPxPerMs) {
                    SidebarGestureResult.SwipeCommit
                } else {
                    SidebarGestureResult.SwipeCancel
                }
            }

            Mode.UNDECIDED -> SidebarGestureResult.None
            Mode.CONSUMED -> SidebarGestureResult.None
        }
        mode = Mode.CONSUMED
        return result
    }

    /** 长按定时器到点；只有尚未判定为拖拽/内滑时才重置。重置后本次触摸不再产生动作。 */
    fun onLongPress(): SidebarGestureResult {
        if (mode != Mode.UNDECIDED) return SidebarGestureResult.None
        mode = Mode.CONSUMED
        return SidebarGestureResult.Reset
    }

    fun onCancel(): SidebarGestureResult {
        val result = when (mode) {
            Mode.DRAG -> SidebarGestureResult.DragEnd
            Mode.SWIPE -> SidebarGestureResult.SwipeCancel
            else -> SidebarGestureResult.None
        }
        mode = Mode.CONSUMED
        return result
    }

    /** View 在移动超过轻点容差时取消长按定时器。 */
    fun shouldCancelLongPress(x: Float, y: Float): Boolean {
        return hypot(x - downX, y - downY) > tapMaxMovePx
    }
}
