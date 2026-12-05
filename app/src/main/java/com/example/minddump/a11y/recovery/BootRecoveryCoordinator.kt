package com.example.minddump.a11y.recovery

import android.content.Context
import android.util.Log
import com.example.minddump.a11y.recovery.model.RecoveryState
import com.example.minddump.settings.AccessibilityStatusChecker
import com.example.minddump.trigger.service.TriggerNotificationEntry
import com.example.minddump.trigger.service.TriggerNotificationEntry.NotificationPostResult

class BootRecoveryCoordinator(
    private val checker: AccessibilityStatusChecker,
    private val store: BootRecoveryStateStore
) {
    suspend fun onBootCompleted(context: Context) {
        evaluateAndPersist(context = context.applicationContext, reason = "boot")
    }

    suspend fun onAppForeground(context: Context) {
        evaluateAndPersist(context = context.applicationContext, reason = "foreground")
    }

    suspend fun dismissCurrentRecoveryPrompt() {
        store.setPendingInAppPrompt(false)
    }

    private suspend fun evaluateAndPersist(context: Context, reason: String) {
        Log.d(TAG, "boot_recovery_check_started reason=$reason")
        val snapshot = checker.snapshot()
        val evaluatedState = when {
            !snapshot.serviceEnabled -> RecoveryState.A11Y_DISABLED
            snapshot.serviceEnabled && !snapshot.canFilterKeyEvents ->
                RecoveryState.A11Y_ENABLED_BUT_NO_KEY_FILTER
            else -> RecoveryState.HEALTHY
        }
        Log.d(TAG, "boot_recovery_state_evaluated reason=$reason state=${evaluatedState.name}")

        if (evaluatedState == RecoveryState.HEALTHY) {
            store.update { current ->
                current.copy(
                    lastBootCheckAt = snapshot.evaluatedAtMillis,
                    lastRecoveryState = RecoveryState.HEALTHY,
                    pendingInAppPrompt = false,
                    lastNotificationPostResult = ""
                )
            }
            return
        }

        val postResult = TriggerNotificationEntry.showBootRecovery(context)
        when (postResult) {
            NotificationPostResult.POSTED -> {
                Log.d(TAG, "boot_recovery_notification_posted reason=$reason")
                store.update { current ->
                    current.copy(
                        lastBootCheckAt = snapshot.evaluatedAtMillis,
                        lastRecoveryState = evaluatedState,
                        pendingInAppPrompt = false,
                        lastNotificationPostResult = postResult.name
                    )
                }
            }

            NotificationPostResult.BLOCKED_PERMISSION,
            NotificationPostResult.FAILED_EXCEPTION -> {
                Log.d(TAG, "boot_recovery_notification_blocked reason=$reason result=${postResult.name}")
                store.update { current ->
                    current.copy(
                        lastBootCheckAt = snapshot.evaluatedAtMillis,
                        lastRecoveryState = RecoveryState.NOTIFICATION_BLOCKED,
                        pendingInAppPrompt = true,
                        lastNotificationPostResult = postResult.name
                    )
                }
            }
        }
    }

    private companion object {
        const val TAG = "BootRecoveryCoordinator"
    }
}
