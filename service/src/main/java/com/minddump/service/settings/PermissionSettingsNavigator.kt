package com.minddump.service.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log

/**
 * 权限设置跳转的统一入口（06 号计划 A3）。
 *
 * 所有特殊权限页面都做 `resolveActivity` + 应用详情回退；不向调用方抛出
 * ActivityNotFoundException，由调用方以 `settings_unavailable` 表达。
 */
class PermissionSettingsNavigator(private val context: Context) {

    fun open(id: PermissionId): Boolean {
        val intent = when (id) {
            PermissionId.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            PermissionId.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            PermissionId.EXACT_ALARM -> exactAlarmIntent()
            PermissionId.FULL_SCREEN_INTENT -> fullScreenIntentIntent()
            PermissionId.OVERLAY -> Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                packageUri(),
            )
            PermissionId.AUTOSTART -> {
                // 厂商自启动页由既有 helper 负责；失败时它会回退应用详情。
                if (AutostartPermissionHelper.openAutostartSettings(context)) return true
                return openAppDetails()
            }
            PermissionId.MICROPHONE,
            PermissionId.CAMERA -> appDetailsIntent()
        }
        return startResolved(intent)
    }

    private fun exactAlarmIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri())
        } else {
            appDetailsIntent()
        }

    private fun fullScreenIntentIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri())
        } else {
            appDetailsIntent()
        }

    private fun startResolved(intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val resolve = runCatching { intent.resolveActivity(context.packageManager) }.getOrNull()
        if (resolve == null) {
            return openAppDetails()
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            openAppDetails()
        } catch (t: Throwable) {
            Log.w(TAG, "open permission settings failed: ${intent.action}", t)
            openAppDetails()
        }
    }

    private fun openAppDetails(): Boolean {
        val intent = appDetailsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "open app details failed", t)
            false
        }
    }

    private fun appDetailsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri())

    private fun packageUri(): Uri = Uri.parse("package:${context.packageName}")

    private companion object {
        const val TAG = "PermissionSettingsNavigator"
    }
}
