package com.example.minddump.settings

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.example.minddump.a11y.recovery.model.AccessibilityHealthSnapshot
import com.example.minddump.trigger.service.VolumeKeyAccessibilityService

class AccessibilityStatusChecker(
    private val context: Context
) {
    fun isServiceEnabled(): Boolean {
        val expected = ComponentName(context, VolumeKeyAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':')
            .mapNotNull { ComponentName.unflattenFromString(it.trim()) }
            .any { it == expected }
    }

    fun isAccessibilityGloballyEnabled(): Boolean {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.isEnabled
    }

    fun canAccessKeyEvents(): Boolean {
        val expectedClassName = VolumeKeyAccessibilityService::class.java.name
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { serviceInfo ->
                serviceInfo.resolveInfo.serviceInfo.packageName == context.packageName &&
                    resolveServiceClassName(serviceInfo.resolveInfo.serviceInfo.name) == expectedClassName &&
                    serviceInfo.flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS != 0
            }
    }

    fun snapshot(nowMillis: Long = System.currentTimeMillis()): AccessibilityHealthSnapshot {
        return AccessibilityHealthSnapshot(
            serviceEnabled = isServiceEnabled(),
            canFilterKeyEvents = canAccessKeyEvents(),
            accessibilityGlobalEnabled = isAccessibilityGloballyEnabled(),
            evaluatedAtMillis = nowMillis
        )
    }

    private fun resolveServiceClassName(serviceName: String): String {
        return if (serviceName.startsWith(".")) {
            context.packageName + serviceName
        } else {
            serviceName
        }
    }
}
