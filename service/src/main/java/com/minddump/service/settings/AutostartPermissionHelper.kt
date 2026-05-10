package com.minddump.service.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

enum class AutostartPermissionStatus {
    LIKELY_ALLOWED,
    NEEDS_ATTENTION,
}

data class AutostartCheckResult(
    val status: AutostartPermissionStatus,
    val canOpenAutostartSettings: Boolean,
)

object AutostartPermissionHelper {

    fun check(context: Context): AutostartCheckResult {
        val hasKnownSettingsEntry = resolveAutostartIntent(context) != null
        val ignoringBatteryOptimizations = isIgnoringBatteryOptimizations(context)
        val status = if (hasKnownSettingsEntry && !ignoringBatteryOptimizations) {
            AutostartPermissionStatus.NEEDS_ATTENTION
        } else {
            AutostartPermissionStatus.LIKELY_ALLOWED
        }
        return AutostartCheckResult(
            status = status,
            canOpenAutostartSettings = hasKnownSettingsEntry,
        )
    }

    fun openAutostartSettings(context: Context): Boolean {
        val packageManager = context.packageManager
        val targetIntent = resolveAutostartIntent(context)
            ?: Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        return try {
            context.startActivity(
                targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (_: Exception) {
            val fallback = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try {
                if (fallback.resolveActivity(packageManager) != null) {
                    context.startActivity(fallback)
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun resolveAutostartIntent(context: Context): Intent? {
        val packageManager = context.packageManager
        return candidateAutostartIntents().firstOrNull { intent ->
            intent.resolveActivity(packageManager) != null
        }
    }

    private fun candidateAutostartIntents(): List<Intent> {
        return listOf(
            explicitIntent(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
            ),
            explicitIntent(
                "com.miui.securitycenter",
                "com.miui.powercenter.PowerSettings",
            ),
            explicitIntent(
                "com.coloros.safecenter",
                "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            ),
            explicitIntent(
                "com.oplus.safecenter",
                "com.oplus.safecenter.startupapp.StartupAppListActivity",
            ),
            explicitIntent(
                "com.vivo.permissionmanager",
                "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            ),
            explicitIntent(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            ),
            explicitIntent(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.optimize.process.ProtectActivity",
            ),
            explicitIntent(
                "com.hihonor.systemmanager",
                "com.hihonor.systemmanager.optimize.process.ProtectActivity",
            ),
            explicitIntent(
                "com.samsung.android.lool",
                "com.samsung.android.sm.ui.battery.BatteryActivity",
            ),
            explicitIntent(
                "com.meizu.safe",
                "com.meizu.safe.permission.SmartBGActivity",
            ),
        )
    }

    private fun explicitIntent(packageName: String, className: String): Intent {
        return Intent().apply {
            component = ComponentName(packageName, className)
        }
    }
}
