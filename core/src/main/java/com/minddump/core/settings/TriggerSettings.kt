package com.minddump.core.settings

enum class VolumeTriggerKey(
    val dbValue: String,
) {
    VOLUME_DOWN("volume_down"),
    VOLUME_UP("volume_up");

    fun toKeyCode(): Int =
        when (this) {
            VOLUME_DOWN -> android.view.KeyEvent.KEYCODE_VOLUME_DOWN
            VOLUME_UP -> android.view.KeyEvent.KEYCODE_VOLUME_UP
        }

    companion object {
        fun fromDbValue(value: String?): VolumeTriggerKey =
            entries.firstOrNull { it.dbValue == value } ?: VOLUME_DOWN
    }
}

const val DEFAULT_LONG_PRESS_THRESHOLD_MS = 650L
const val MIN_LONG_PRESS_THRESHOLD_MS = 50L
const val MAX_LONG_PRESS_THRESHOLD_MS = 2_000L

/** Fixed idle auto-save delay for volume-key overlay quick capture. */
const val DEFAULT_VOLUME_IDLE_AUTOSAVE_MS = 180_000L

const val DEFAULT_VOLUME_HOLD_AUTORECORD_ARM_MS = 0L
const val MAX_VOLUME_HOLD_AUTORECORD_ARM_MS = 3_000L

/** 键盘输入模式阈值（音量键四级手势 T_kb）。 */
const val DEFAULT_VOLUME_KEY_KEYBOARD_THRESHOLD_MS = 220L
const val MIN_VOLUME_KEY_KEYBOARD_THRESHOLD_MS = 150L
const val MAX_VOLUME_KEY_KEYBOARD_THRESHOLD_MS = 400L

/**
 * 单例设置（DB v24 对齐主仓字段集；anzhuo 存 DataStore，无 trigger_settings 表）。
 * FNS 设置组随同步模块删除（19 号 T9 / §1 设计原则 6）。
 * Flow 热更新：无障碍服务 collect 后即时生效（阈值/键位/arm/把手开关）。
 */
data class TriggerSettings(
    val isVolumeTriggerEnabled: Boolean = false,
    val longPressThresholdMs: Long = DEFAULT_LONG_PRESS_THRESHOLD_MS,
    val volumeTriggerKey: VolumeTriggerKey = VolumeTriggerKey.VOLUME_DOWN,
    /** T_latch：锁定持续录音阈值；0 = 关闭。 */
    val volumeHoldAutorecordArmMs: Long = DEFAULT_VOLUME_HOLD_AUTORECORD_ARM_MS,
    /** 键盘输入模式阈值 T_kb（ms）：按住跨过后松手 = 键盘输入；此前松手 = 音量原义。 */
    val volumeKeyKeyboardThresholdMs: Long = DEFAULT_VOLUME_KEY_KEYBOARD_THRESHOLD_MS,
    /** If true, unreferenced local image files under app attachments are deleted automatically. */
    val autoCleanupImages: Boolean = true,
    /** EdgeHandle（M05）总开关；Phase 1 期间暂无消费者。 */
    val showSmartSidebarHandle: Boolean = false,
)
