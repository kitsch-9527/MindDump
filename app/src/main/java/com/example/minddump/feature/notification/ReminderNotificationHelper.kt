package com.example.minddump.feature.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.minddump.MainActivity
import com.example.minddump.R

object ReminderNotificationHelper {

    private const val TAG = "ReminderNotificationHelper"

    const val CHANNEL_ID_DEFAULT = "capsule_reminders"
    const val CHANNEL_ID_RED = "capsule_reminders_red"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val defaultCh = NotificationChannel(
            CHANNEL_ID_DEFAULT,
            context.getString(R.string.reminder_channel_default_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.reminder_channel_default_desc) }
        val redCh = NotificationChannel(
            CHANNEL_ID_RED,
            context.getString(R.string.reminder_channel_red_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.reminder_channel_red_desc)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setBypassDnd(true)
            }
        }
        nm.createNotificationChannel(defaultCh)
        nm.createNotificationChannel(redCh)
    }

    fun showReminder(
        context: Context,
        reminderId: Long,
        capsuleId: Long,
        title: String,
        body: String,
        useRedChannel: Boolean,
    ) {
        ensureChannels(context.applicationContext)
        val channelId = if (useRedChannel) CHANNEL_ID_RED else CHANNEL_ID_DEFAULT
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_CAPSULE_DETAIL_ID, capsuleId)
        }
        val openPi = PendingIntent.getActivity(
            context,
            (reminderId xor capsuleId).toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozePi = actionPendingIntent(context, reminderId, ReminderActions.SNOOZE, 1)
        val completePi = actionPendingIntent(context, reminderId, ReminderActions.COMPLETE, 2)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setPriority(
                if (useRedChannel) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT,
            )
            .addAction(0, context.getString(R.string.reminder_action_snooze), snoozePi)
            .addAction(0, context.getString(R.string.reminder_action_complete), completePi)
            .build()

        val nm = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            if (!nm.areNotificationsEnabled()) return
        }
        try {
            nm.notify(reminderId.toInt(), notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "notify blocked (permission revoked or policy)", e)
        }
    }

    private fun actionPendingIntent(
        context: Context,
        reminderId: Long,
        action: String,
        salt: Int,
    ): PendingIntent {
        val intent = Intent(context, CapsuleReminderReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderExtras.REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            (reminderId.hashCode() xor salt),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
