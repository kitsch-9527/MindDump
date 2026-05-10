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

    fun schedule(reminderId: Long, triggerAtMillis: Long) {
        val pi = pendingIntentFor(reminderId, ReminderActions.FIRE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!alarmManager.canScheduleExactAlarms()) {
                val launchIntent = appContext.packageManager
                    .getLaunchIntentForPackage(appContext.packageName) ?: Intent()
                val show = PendingIntent.getActivity(
                    appContext,
                    ALARM_CLOCK_SHOW_RC,
                    launchIntent,
                    pendingFlags(),
                )
                val info = AlarmManager.AlarmClockInfo(triggerAtMillis, show)
                alarmManager.setAlarmClock(info, pi)
                return
            }
        }
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pi,
        )
    }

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
        private const val ALARM_CLOCK_SHOW_RC = 9_001
    }
}
