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

const val DEFAULT_LONG_PRESS_THRESHOLD_MS = 250L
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

/** 外观组（D-05 基建 / ui 统一方案 §4）：玻璃透明度滑块 0.30–1.00，默认 0.78。 */
const val DEFAULT_GLASS_ALPHA = 0.78f
const val MIN_GLASS_ALPHA = 0.30f
const val MAX_GLASS_ALPHA = 1.00f

/** 外观组：主题（跟随系统 auto / 浅色 light / 深色 dark）。 */
const val DEFAULT_THEME = "auto"

/** 外观组：新建胶囊默认类型（五色语义单源 = CapsuleTypeValues）。 */
const val DEFAULT_CAPSULE_TYPE = "BLUE"

/** 智能侧边栏布局（21 号 §3.4）：侧边（left|right）+ 把手垂直位置；面板宽高自适应，不持久化。 */
const val DEFAULT_SMART_SIDEBAR_SIDE = "right"
const val DEFAULT_SMART_SIDEBAR_HANDLE_Y_PCT = 0.5f

/** 把手外观（23 号 §12.10：参考 ColorOS 浮标设置）——显示模式 / 大小缩放 / 透明度。 */
const val HANDLE_DISPLAY_ALWAYS = "always"
const val HANDLE_DISPLAY_AUTO_HIDE = "auto_hide"
const val DEFAULT_HANDLE_DISPLAY_MODE = HANDLE_DISPLAY_ALWAYS
const val DEFAULT_HANDLE_SIZE_SCALE = 1.00f
const val MIN_HANDLE_SIZE_SCALE = 0.80f
const val MAX_HANDLE_SIZE_SCALE = 1.40f
const val DEFAULT_HANDLE_OPACITY = 0.45f
const val MIN_HANDLE_OPACITY = 0.00f
const val MAX_HANDLE_OPACITY = 1.00f

/** 智能侧边栏侧 coerce：仅 left/right 合法，其余回 right。 */
fun coerceSmartSidebarSide(raw: String?): String =
    if (raw in setOf("left", "right")) raw!! else DEFAULT_SMART_SIDEBAR_SIDE

/** 把手垂直位置 coerce：视口高度百分比 [0.08, 0.92]，NaN 回 0.5。 */
fun coerceSmartSidebarHandleYPct(raw: Float): Float =
    if (raw.isNaN()) DEFAULT_SMART_SIDEBAR_HANDLE_Y_PCT
    else raw.coerceIn(0.08f, 0.92f)

/** 把手显示模式 coerce：仅 always/auto_hide 合法，其余回 always。 */
fun coerceHandleDisplayMode(raw: String?): String =
    if (raw in setOf(HANDLE_DISPLAY_ALWAYS, HANDLE_DISPLAY_AUTO_HIDE)) {
        raw!!
    } else {
        DEFAULT_HANDLE_DISPLAY_MODE
    }

/** 把手大小缩放 coerce：越界钳制到 [0.80, 1.40]，NaN 回 1.00。 */
fun coerceHandleSizeScale(raw: Float): Float =
    if (raw.isNaN()) DEFAULT_HANDLE_SIZE_SCALE
    else raw.coerceIn(MIN_HANDLE_SIZE_SCALE, MAX_HANDLE_SIZE_SCALE)

/** 把手透明度 coerce：越界钳制到 [0.30, 1.00]，NaN 回 0.72。 */
fun coerceHandleOpacity(raw: Float): Float =
    if (raw.isNaN()) DEFAULT_HANDLE_OPACITY
    else raw.coerceIn(MIN_HANDLE_OPACITY, MAX_HANDLE_OPACITY)

/** 玻璃透明度 coerce：越界钳制到 [0.30, 1.00]，NaN 回默认 0.78。 */
fun coerceGlassAlpha(raw: Float): Float =
    if (raw.isNaN()) DEFAULT_GLASS_ALPHA else raw.coerceIn(MIN_GLASS_ALPHA, MAX_GLASS_ALPHA)

/** 主题 coerce：仅 auto/light/dark 合法，其余回 auto。 */
fun coerceTheme(raw: String?): String =
    if (raw in setOf("auto", "light", "dark")) raw!! else DEFAULT_THEME

/** 默认胶囊类型 coerce：仅五色语义合法（与持久化值域一致），其余回 BLUE。 */
fun coerceDefaultCapsuleType(raw: String?): String {
    val values = com.minddump.core.data.local.CapsuleTypeValues
    val valid = setOf(values.RED, values.ORANGE, values.YELLOW, values.GREEN, values.BLUE)
    return if (raw in valid) raw!! else DEFAULT_CAPSULE_TYPE
}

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
    /** 全局边缘把手（M05/21 号）总开关；需要无障碍服务。 */
    val showSmartSidebarHandle: Boolean = false,
    /** 智能侧边栏布局（21 号 §3.4）：侧边 left|right。 */
    val smartSidebarSide: String = DEFAULT_SMART_SIDEBAR_SIDE,
    /** 智能侧边栏布局：把手垂直位置，视口高度百分比 0.08–0.92。 */
    val smartSidebarHandleYPct: Float = DEFAULT_SMART_SIDEBAR_HANDLE_Y_PCT,
    /** 把手显示模式（23 号 §12.10）：always 常驻 | auto_hide 自动隐藏（无交互 8s 淡出，触摸恢复）。 */
    val handleDisplayMode: String = DEFAULT_HANDLE_DISPLAY_MODE,
    /** 把手大小缩放 0.80–1.40（仅视觉胶囊，热区窗口不变，对齐 ColorOS 浮标「大小」）。 */
    val handleSizeScale: Float = DEFAULT_HANDLE_SIZE_SCALE,
    /** 把手透明度 0.30–1.00（默认 0.72 = 历史 HANDLE_ALPHA，对齐 ColorOS 浮标「透明度」）。 */
    val handleOpacity: Float = DEFAULT_HANDLE_OPACITY,
    /** 外观：全局玻璃透明度（0.30–1.00，文字恒 100%，R-07 单源）。 */
    val glassAlpha: Float = DEFAULT_GLASS_ALPHA,
    /** 外观：主题（auto|light|dark）。 */
    val theme: String = DEFAULT_THEME,
    /** 外观：新建胶囊默认类型（五色语义）。 */
    val defaultCapsuleType: String = DEFAULT_CAPSULE_TYPE,
)
