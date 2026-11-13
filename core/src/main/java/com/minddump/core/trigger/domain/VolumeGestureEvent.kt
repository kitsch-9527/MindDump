package com.minddump.core.trigger.domain

/** 触觉语言（P4）；服务端映射到 Vibrator 波形。 */
enum class VolumeHaptic {
    /** 按下即震（手势启动确认）。 */
    DOWN,

    /** 跨过键盘阈值 T_kb：此刻松手 = 键盘输入模式。 */
    KEYBOARD_ZONE,

    /** 跨过长按阈值 T_trigger：开始录音（双短震）。 */
    TRIGGER,

    /** 跨过锁定阈值 T_latch：锁定持续录音（长震，松手不停）。 */
    LATCH,
}

/** 音量键四级手势事件协议（06 号文档 §4.2）。所有事件携带会话 traceId。 */
sealed interface VolumeGestureEvent {
    val traceId: String

    /** 按住 ≥ T_kb（微震）：从此刻起松手 = 键盘输入模式；继续按住则进入录音。 */
    data class KeyboardArmed(override val traceId: String) : VolumeGestureEvent

    /**
     * 触发一次录入会话。
     * [voice] = true：hold-to-talk 语音会话（≥ T_trigger）；
     * [voice] = false：键盘输入模式（键盘区内松手，文字优先）。
     */
    data class Triggered(
        override val traceId: String,
        val holdMs: Long,
        val voice: Boolean,
    ) : VolumeGestureEvent

    /** 录音中持续按住 ≥ T_latch：锁定持续录音（此后松手不停）。 */
    data class Latched(override val traceId: String) : VolumeGestureEvent

    /** 松手。[latched] = true → 录音继续（忽略）；false → 录音定稿。 */
    data class KeyUp(
        override val traceId: String,
        val totalHoldMs: Long,
        val latched: Boolean,
    ) : VolumeGestureEvent

    /** 锁定状态下短按（< T_kb）：停止当前会话并定稿。 */
    data class StopTap(override val traceId: String) : VolumeGestureEvent
}
