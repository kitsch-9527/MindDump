package com.minddump.service.overlay.sidebar

import com.minddump.core.settings.HANDLE_DISPLAY_AUTO_HIDE

/**
 * 把手自动隐藏状态机（23 号 §12.10：参考 ColorOS 浮标「自动隐藏」）。
 *
 * 行为：`auto_hide` 模式下每次把手交互（触摸/面板关闭）立即恢复显示并重置 8s 定时；
 * 到点回调 [onHidden]（把手淡出至近隐形，热区保留可再触摸）。`always` 模式恒显示，定时器不动。
 * 纯逻辑：模式/时长/定时器注入，无 Android 依赖（VolumeGestureDetector 同款模式）。
 */
class HandleAutoHideMachine(
    private val displayMode: () -> String,
    private val autoHideDelayMs: () -> Long,
    private val scheduleTimer: (delayMs: Long) -> Unit,
    private val cancelTimer: () -> Unit,
    private val onHidden: () -> Unit,
) {
    private var pending = false

    /** 把手被触摸 / 面板关闭等「用户在用」事件：恢复显示 + 重置定时。 */
    fun onInteraction() {
        if (displayMode() != HANDLE_DISPLAY_AUTO_HIDE) return
        cancelTimer()
        pending = true
        scheduleTimer(autoHideDelayMs())
    }

    /** 定时器到点（由外部定时设施回调）。 */
    fun onTimeout() {
        if (!pending) return
        pending = false
        onHidden()
    }

    /** 服务停止 / 模式切换：清定时不再淡出。 */
    fun stop() {
        pending = false
        cancelTimer()
    }
}
