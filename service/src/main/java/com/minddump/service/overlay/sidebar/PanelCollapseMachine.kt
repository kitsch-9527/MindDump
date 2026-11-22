package com.minddump.service.overlay.sidebar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 收起功能条态的两段式状态机（24 号 Q10）。
 *
 * 实测教训（2026-11-28）：内容层按全屏窗口坐标摆位，窗口若先于内容收缩，功能条会被画到
 * 窗口外——「点收起后侧边栏整体消失，把手也不回来」。因此把 [contentCollapsed]（内容层目标态）
 * 与 [windowCollapsed]（窗口几何态）拆成两段：
 * - toggle 收起：只翻内容态；内容层把功能条滑到收起位后回调 [onCollapseSettled]，窗口才收缩。
 *   带兜底定时：落位回调未到（过渡被夺帧/中断）也按时收缩，不让全屏空窗口吞触摸。
 * - toggle 展开：先还原全屏窗口（内容层仍停在收起位），再翻内容态过渡回展开态。
 * - 面板关闭：[reset] 两态复位。
 * 纯逻辑：定时器/窗口几何回调注入，无 Android 依赖（HandleAutoHideMachine 同款模式）。
 */
class PanelCollapseMachine(
    private val scheduleSettleFallback: (delayMs: Long) -> Unit,
    private val cancelSettleFallback: () -> Unit,
    private val applyWindowGeometry: () -> Unit,
) {
    /** 内容层目标态：true = 只剩功能条（内容层据此做 280ms 过渡）。 */
    private val _contentCollapsed = MutableStateFlow(false)
    val contentCollapsed: StateFlow<Boolean> = _contentCollapsed.asStateFlow()

    /** 窗口几何态：true = 窗口已收缩为功能条胶囊大小。 */
    private val _windowCollapsed = MutableStateFlow(false)
    val windowCollapsed: StateFlow<Boolean> = _windowCollapsed.asStateFlow()

    /** ⌃⌄ 点击（仅在面板 OPEN 态调用，由调用方把关）。 */
    fun toggle() {
        val collapsing = !_contentCollapsed.value
        _contentCollapsed.value = collapsing
        if (collapsing) {
            scheduleSettleFallback(SETTLE_FALLBACK_DELAY_MS)
        } else {
            cancelSettleFallback()
            setWindowCollapsed(false)
        }
    }

    /** 收起过渡落位（内容层回调 / 兜底定时共用，幂等）：窗口收缩到功能条胶囊大小。 */
    fun onCollapseSettled() {
        cancelSettleFallback()
        if (!_contentCollapsed.value) return
        setWindowCollapsed(true)
    }

    /** 面板关闭：两态复位（窗口随之移除，不触发几何回调）。 */
    fun reset() {
        cancelSettleFallback()
        _contentCollapsed.value = false
        _windowCollapsed.value = false
    }

    private fun setWindowCollapsed(value: Boolean) {
        if (_windowCollapsed.value == value) return
        _windowCollapsed.value = value
        applyWindowGeometry()
    }

    companion object {
        /** 收起过渡 280ms 之后的收缩兜底时长（落位回调先到则提前收缩）。 */
        const val SETTLE_FALLBACK_DELAY_MS = 520L
    }
}
