package com.minddump.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.UUID

object TriggerNotificationEntry {
    private const val CHANNEL_ID = "minddump_trigger_fallback"
    private const val WAKE_CHANNEL_ID = "minddump_trigger_wake_fallback"
    private const val NOTIFICATION_ID = 1001
    private const val WAKE_NOTIFICATION_ID = 1002

    enum class NotificationPostResult {
        POSTED,
        BLOCKED_PERMISSION,
        FAILED_EXCEPTION
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun show(context: Context): NotificationPostResult {
        if (!canPostNotifications(context)) return NotificationPostResult.BLOCKED_PERMISSION
        ensureChannel(context)
        val traceId = UUID.randomUUID().toString()
        val launchIntent = getLaunchIntent(context)?.apply {
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_NOTIFICATION)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId)
        } ?: return NotificationPostResult.FAILED_EXCEPTION

        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val settingsIntent = getLaunchIntent(context)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        } ?: return NotificationPostResult.FAILED_EXCEPTION
        val settingsPendingIntent = PendingIntent.getActivity(
            context,
            1,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.fallback_notification_title))
            .setContentText(context.getString(R.string.fallback_notification_content))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.fallback_notification_big_text))
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.action_record_now), pendingIntent)
            .addAction(0, context.getString(R.string.action_open_settings), settingsPendingIntent)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return try {
            manager.notify(NOTIFICATION_ID, notification)
            NotificationPostResult.POSTED
        } catch (_: Exception) {
            NotificationPostResult.FAILED_EXCEPTION
        }
    }

    fun showWakeFallback(context: Context, traceId: String): NotificationPostResult {
        if (!canPostNotifications(context)) return NotificationPostResult.BLOCKED_PERMISSION
        ensureWakeChannel(context)
        val overlayIntent = getLaunchIntent(context)?.apply {
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_NOTIFICATION)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId.ifBlank { UUID.randomUUID().toString() })
        } ?: return NotificationPostResult.FAILED_EXCEPTION

        val fullScreenIntent = PendingIntent.getActivity(
            context,
            2,
            overlayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val canUseFullScreenIntent =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                manager.canUseFullScreenIntent()
        val builder = NotificationCompat.Builder(context, WAKE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.fallback_notification_title))
            .setContentText(context.getString(R.string.fallback_notification_content))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(fullScreenIntent)
        if (canUseFullScreenIntent) {
            // 34+ 用户可撤销 USE_FULL_SCREEN_INTENT；被拒时降级为普通 heads-up。
            builder.setFullScreenIntent(fullScreenIntent, true)
        }
        val notification = builder.build()
        return try {
            manager.notify(WAKE_NOTIFICATION_ID, notification)
            NotificationPostResult.POSTED
        } catch (_: Exception) {
            NotificationPostResult.FAILED_EXCEPTION
        }
    }

    fun showBootRecovery(context: Context): NotificationPostResult {
        if (!canPostNotifications(context)) return NotificationPostResult.BLOCKED_PERMISSION
        ensureChannel(context)
        val traceId = UUID.randomUUID().toString()
        val launchIntent = getLaunchIntent(context)?.apply {
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_NOTIFICATION)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId)
        } ?: return NotificationPostResult.FAILED_EXCEPTION

        val pendingIntent = PendingIntent.getActivity(
            context,
            3,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.boot_recovery_notification_title))
            .setContentText(context.getString(R.string.boot_recovery_notification_content))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.boot_recovery_notification_big_text))
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return try {
            manager.notify(NOTIFICATION_ID, notification)
            NotificationPostResult.POSTED
        } catch (_: Exception) {
            NotificationPostResult.FAILED_EXCEPTION
        }
    }

    private fun getLaunchIntent(context: Context): Intent? {
        return context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.fallback_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)
    }

    private fun ensureWakeChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            WAKE_CHANNEL_ID,
            context.getString(R.string.fallback_notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }
}
