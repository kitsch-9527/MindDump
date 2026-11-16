package com.minddump.service.settings

/**
 * 用户可见权限的统一状态模型（08 号 §4 / 06 号计划 §3）。
 *
 * 设计约束：
 * - 不在模型层读取 Android `Build`，由 [PermissionProbes.apiLevel] 注入，便于 JVM 测试。
 * - `wireName` 是桥/SPA 的稳定契约，新增项只能追加。
 */
enum class PermissionId(val wireName: String) {
    ACCESSIBILITY("accessibility"),
    MICROPHONE("microphone"),
    CAMERA("camera"),
    NOTIFICATIONS("notifications"),
    EXACT_ALARM("exact_alarm"),
    FULL_SCREEN_INTENT("full_screen_intent"),
    OVERLAY("overlay"),
    AUTOSTART("autostart"),
    ;

    companion object {
        fun fromWire(value: String): PermissionId? =
            entries.firstOrNull { it.wireName == value }
    }
}

enum class PermissionState(val wireName: String) {
    GRANTED("granted"),
    DENIED("denied"),
    PERMANENTLY_DENIED("permanently_denied"),
    DISABLED("disabled"),
    NEEDS_ATTENTION("needs_attention"),
    NOT_APPLICABLE("not_applicable"),
    UNKNOWN("unknown"),
}

enum class PermissionAction(val wireName: String) {
    REQUEST("request"),
    OPEN_SETTINGS("open_settings"),
    NONE("none"),
}

/** `settingsAction` 的稳定取值；与 [PermissionSettingsNavigator] 一一对应。 */
object PermissionSettingsAction {
    const val ACCESSIBILITY = "accessibility"
    const val NOTIFICATION = "notification"
    const val EXACT_ALARM = "exact_alarm"
    const val FULL_SCREEN_INTENT = "full_screen_intent"
    const val OVERLAY = "overlay"
    const val AUTOSTART = "autostart"
    const val APP_DETAILS = "app_details"
}

/** `detail` 的稳定取值；SPA 负责映射文案。 */
object PermissionDetail {
    const val A11Y_SERVICE_DISABLED = "a11y_service_disabled"
    const val A11Y_KEY_FILTER_MISSING = "a11y_key_filter_missing"
    const val MICROPHONE_DENIED = "microphone_denied"
    const val CAMERA_DENIED = "camera_denied"
    const val NOTIFICATIONS_RUNTIME_DENIED = "notifications_runtime_denied"
    const val NOTIFICATIONS_APP_DISABLED = "notifications_app_disabled"
    const val NOTIFICATION_CHANNEL_BLOCKED = "notification_channel_blocked"
    const val EXACT_ALARM_DENIED = "exact_alarm_denied"
    const val FULL_SCREEN_INTENT_DENIED = "full_screen_intent_denied"
    const val OVERLAY_DENIED = "overlay_denied"
    const val VENDOR_AUTOSTART_UNKNOWN = "vendor_autostart_unknown"
    const val VENDOR_SETTINGS_UNAVAILABLE = "vendor_settings_unavailable"
}

data class PermissionStatus(
    val id: PermissionId,
    val state: PermissionState,
    val action: PermissionAction = PermissionAction.NONE,
    val settingsAction: String? = null,
    val detail: String? = null,
    val apiLevel: Int,
) {
    /** `not_applicable` 视为“无需授权”，供摘要/预检使用。 */
    val granted: Boolean
        get() = state == PermissionState.GRANTED || state == PermissionState.NOT_APPLICABLE
}

data class PermissionSnapshot(
    val checkedAt: Long,
    val items: List<PermissionStatus>,
)
