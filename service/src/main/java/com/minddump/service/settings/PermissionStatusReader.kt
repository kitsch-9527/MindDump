package com.minddump.service.settings

import android.Manifest
import android.os.Build

/**
 * 聚合 8 项用户可见权限状态（08 号 §4 / 06 号计划 §3）。
 *
 * 读取只做查询，不申请权限、不创建通知渠道、不跳转设置。
 * 版本分支通过 [PermissionProbes.apiLevel] 注入，便于纯 JVM 测试。
 */
class PermissionStatusReader(
    private val probes: PermissionProbes,
    private val history: RuntimePermissionHistory = NoopRuntimePermissionHistory,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {

    fun read(id: PermissionId): PermissionStatus = when (id) {
        PermissionId.ACCESSIBILITY -> accessibility()
        PermissionId.MICROPHONE -> runtimePermission(
            id = id,
            permission = Manifest.permission.RECORD_AUDIO,
            deniedDetail = PermissionDetail.MICROPHONE_DENIED,
        )
        PermissionId.CAMERA -> runtimePermission(
            id = id,
            permission = Manifest.permission.CAMERA,
            deniedDetail = PermissionDetail.CAMERA_DENIED,
        )
        PermissionId.NOTIFICATIONS -> notifications()
        PermissionId.EXACT_ALARM -> exactAlarm()
        PermissionId.FULL_SCREEN_INTENT -> fullScreenIntent()
        PermissionId.OVERLAY -> overlay()
        PermissionId.AUTOSTART -> autostart()
    }

    fun read(ids: List<PermissionId> = PermissionId.entries.toList()): PermissionSnapshot =
        PermissionSnapshot(
            checkedAt = nowMillis(),
            items = ids.map(::read),
        )

    private fun accessibility(): PermissionStatus {
        val snapshot = probes.accessibilitySnapshot()
        return when {
            !snapshot.accessibilityGlobalEnabled || !snapshot.serviceEnabled ->
                status(
                    PermissionId.ACCESSIBILITY,
                    PermissionState.DENIED,
                    action = PermissionAction.OPEN_SETTINGS,
                    settingsAction = PermissionSettingsAction.ACCESSIBILITY,
                    detail = PermissionDetail.A11Y_SERVICE_DISABLED,
                )

            !snapshot.canFilterKeyEvents ->
                status(
                    PermissionId.ACCESSIBILITY,
                    PermissionState.NEEDS_ATTENTION,
                    action = PermissionAction.OPEN_SETTINGS,
                    settingsAction = PermissionSettingsAction.ACCESSIBILITY,
                    detail = PermissionDetail.A11Y_KEY_FILTER_MISSING,
                )

            else -> granted(PermissionId.ACCESSIBILITY)
        }
    }

    private fun runtimePermission(
        id: PermissionId,
        permission: String,
        deniedDetail: String,
    ): PermissionStatus {
        if (probes.hasPermission(permission)) return granted(id)
        return if (history.isPermanentlyDenied(id)) {
            permanentlyDenied(id, deniedDetail)
        } else {
            status(
                id,
                PermissionState.DENIED,
                action = PermissionAction.REQUEST,
                detail = deniedDetail,
            )
        }
    }

    private fun notifications(): PermissionStatus {
        // API 33 以下无 POST_NOTIFICATIONS 运行时权限，只受应用级通知开关影响。
        val runtimeGranted = probes.apiLevel < Build.VERSION_CODES.TIRAMISU ||
            probes.hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        if (!runtimeGranted) {
            return if (history.isPermanentlyDenied(PermissionId.NOTIFICATIONS)) {
                permanentlyDenied(
                    PermissionId.NOTIFICATIONS,
                    PermissionDetail.NOTIFICATIONS_RUNTIME_DENIED,
                )
            } else {
                status(
                    PermissionId.NOTIFICATIONS,
                    PermissionState.DENIED,
                    action = PermissionAction.REQUEST,
                    detail = PermissionDetail.NOTIFICATIONS_RUNTIME_DENIED,
                )
            }
        }
        if (!probes.areNotificationsEnabled()) {
            return status(
                PermissionId.NOTIFICATIONS,
                PermissionState.DISABLED,
                action = PermissionAction.OPEN_SETTINGS,
                settingsAction = PermissionSettingsAction.NOTIFICATION,
                detail = PermissionDetail.NOTIFICATIONS_APP_DISABLED,
            )
        }
        if (probes.notificationChannelBlocked() == true) {
            return status(
                PermissionId.NOTIFICATIONS,
                PermissionState.DISABLED,
                action = PermissionAction.OPEN_SETTINGS,
                settingsAction = PermissionSettingsAction.NOTIFICATION,
                detail = PermissionDetail.NOTIFICATION_CHANNEL_BLOCKED,
            )
        }
        return granted(PermissionId.NOTIFICATIONS)
    }

    private fun exactAlarm(): PermissionStatus {
        if (probes.apiLevel < Build.VERSION_CODES.S) {
            return notApplicable(PermissionId.EXACT_ALARM)
        }
        return if (probes.canScheduleExactAlarms()) {
            granted(PermissionId.EXACT_ALARM)
        } else {
            status(
                PermissionId.EXACT_ALARM,
                PermissionState.DENIED,
                action = PermissionAction.OPEN_SETTINGS,
                settingsAction = PermissionSettingsAction.EXACT_ALARM,
                detail = PermissionDetail.EXACT_ALARM_DENIED,
            )
        }
    }

    private fun fullScreenIntent(): PermissionStatus {
        if (probes.apiLevel < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return notApplicable(PermissionId.FULL_SCREEN_INTENT)
        }
        return if (probes.canUseFullScreenIntent()) {
            granted(PermissionId.FULL_SCREEN_INTENT)
        } else {
            status(
                PermissionId.FULL_SCREEN_INTENT,
                PermissionState.DENIED,
                action = PermissionAction.OPEN_SETTINGS,
                settingsAction = PermissionSettingsAction.FULL_SCREEN_INTENT,
                detail = PermissionDetail.FULL_SCREEN_INTENT_DENIED,
            )
        }
    }

    private fun overlay(): PermissionStatus {
        return if (probes.canDrawOverlays()) {
            granted(PermissionId.OVERLAY)
        } else {
            status(
                PermissionId.OVERLAY,
                PermissionState.DENIED,
                action = PermissionAction.OPEN_SETTINGS,
                settingsAction = PermissionSettingsAction.OVERLAY,
                detail = PermissionDetail.OVERLAY_DENIED,
            )
        }
    }

    private fun autostart(): PermissionStatus {
        val result = probes.autostart()
        return when (result.status) {
            AutostartPermissionStatus.NEEDS_ATTENTION -> status(
                PermissionId.AUTOSTART,
                PermissionState.NEEDS_ATTENTION,
                action = PermissionAction.OPEN_SETTINGS,
                settingsAction = PermissionSettingsAction.AUTOSTART,
                detail = PermissionDetail.VENDOR_AUTOSTART_UNKNOWN,
            )

            AutostartPermissionStatus.LIKELY_ALLOWED -> status(
                PermissionId.AUTOSTART,
                PermissionState.UNKNOWN,
                action = PermissionAction.OPEN_SETTINGS,
                settingsAction = PermissionSettingsAction.AUTOSTART,
                detail = PermissionDetail.VENDOR_AUTOSTART_UNKNOWN,
            )
        }
    }

    private fun granted(id: PermissionId): PermissionStatus =
        status(id, PermissionState.GRANTED)

    private fun notApplicable(id: PermissionId): PermissionStatus =
        status(id, PermissionState.NOT_APPLICABLE)

    private fun permanentlyDenied(id: PermissionId, detail: String): PermissionStatus =
        status(
            id,
            PermissionState.PERMANENTLY_DENIED,
            action = PermissionAction.OPEN_SETTINGS,
            settingsAction = PermissionSettingsAction.APP_DETAILS,
            detail = detail,
        )

    private fun status(
        id: PermissionId,
        state: PermissionState,
        action: PermissionAction = PermissionAction.NONE,
        settingsAction: String? = null,
        detail: String? = null,
    ): PermissionStatus = PermissionStatus(
        id = id,
        state = state,
        action = action,
        settingsAction = settingsAction,
        detail = detail,
        apiLevel = probes.apiLevel,
    )
}
