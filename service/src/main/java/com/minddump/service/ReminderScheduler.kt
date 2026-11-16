package com.minddump.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Schedules exact-ish alarms for capsule reminders.
 *
 * [AUTO] OS fires alarm at [triggerAtMillis].
 * [OUT] [CapsuleReminderReceiver] receives FIRE intent with [ReminderExtras.REMINDER_ID].
 */
class ReminderScheduler(private val appContext: Context) {

    private val alarmManager: AlarmManager
        get() = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun schedule(reminderId: Long, triggerAtMillis: Long): AlarmStrategy {
        val pi = pendingIntentFor(reminderId, ReminderActions.FIRE)
        val strategy = ExactAlarmPolicy.choose(
            apiLevel = Build.VERSION.SDK_INT,
            canScheduleExact = canScheduleExactAlarms(),
        )
        when (strategy) {
            AlarmStrategy.EXACT -> alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pi,
            )

            AlarmStrategy.INEXACT_WINDOW -> alarmManager.setWindow(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                INEXACT_WINDOW_MS,
                pi,
            )
        }
        return strategy
    }

    private fun canScheduleExactAlarms(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun cancel(reminderId: Long) {
        alarmManager.cancel(pendingIntentFor(reminderId, ReminderActions.FIRE))
    }

    private fun pendingIntentFor(reminderId: Long, action: String): PendingIntent {
        val intent = Intent(appContext, CapsuleReminderReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderExtras.REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            appContext,
            requestCodeFor(reminderId, action),
            intent,
            pendingFlags(),
        )
    }

    private fun pendingFlags(): Int =
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun requestCodeFor(reminderId: Long, action: String): Int {
        var h = reminderId.hashCode() xor action.hashCode()
        if (h == 0) h = 1
        return h
    }

    private companion object {
        /** 非精确降级窗口；Android 12+ 小于 10 分钟会被系统钳制到 10 分钟。 */
        private const val INEXACT_WINDOW_MS = 10 * 60 * 1000L
    }
}
