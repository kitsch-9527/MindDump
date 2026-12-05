package com.example.minddump.feature.notification

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues

/**
 * Red capsule reminders may use a higher-importance channel when policy access is granted,
 * so users can allow bypass in system settings (approximation of PRD “红色例外”).
 */
object ReminderDndHelper {

    fun shouldUseRedPriorityChannel(context: Context, capsuleType: String): Boolean {
        if (capsuleType != CapsuleTypeValues.RED) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        val filter = nm.currentInterruptionFilter
        return filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
    }
}
