package com.example.minddump.trigger.service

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
import com.example.minddump.MainActivity
import com.example.minddump.R
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.example.minddump.app.navigation.TRIGGER_SOURCE_NOTIFICATION
import com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity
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
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_NOTIFICATION)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val settingsIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val settingsPendingIntent = PendingIntent.getActivity(
            context,
            1,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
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
        val overlayIntent = Intent(context, FlashNoteOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_NOTIFICATION)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId.ifBlank { UUID.randomUUID().toString() })
        }
        val fullScreenIntent = PendingIntent.getActivity(
            context,
            2,
            overlayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, WAKE_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.fallback_notification_title))
            .setContentText(context.getString(R.string.fallback_notification_content))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(fullScreenIntent)
            .setFullScreenIntent(fullScreenIntent, true)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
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
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_NOTIFICATION)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            3,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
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
