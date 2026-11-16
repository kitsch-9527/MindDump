package com.minddump.service

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.minddump.core.data.local.ReminderDao
import com.minddump.core.data.local.ReminderStatusValues
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 用户授予 SCHEDULE_EXACT_ALARM 后，系统发送
 * [AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED]。
 * 此时之前被降级为非精确调度的 ACTIVE 提醒需要重排为精确闹钟（06 号计划 A8）。
 */
@AndroidEntryPoint
class ExactAlarmPermissionReceiver : BroadcastReceiver() {

    @Inject lateinit var reminderDao: ReminderDao

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) {
            return
        }
        val pendingResult = goAsync()
        val app = context.applicationContext
        val scheduler = ReminderScheduler(app)
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val alarmManager = app.getSystemService(AlarmManager::class.java)
                if (alarmManager?.canScheduleExactAlarms() != true) {
                    // 用户授予后立刻撤销的边界：不要重排。
                    return@launch
                }
                val active = withContext(Dispatchers.IO) {
                    reminderDao.listByStatusSync(ReminderStatusValues.ACTIVE)
                }
                val now = System.currentTimeMillis()
                for (reminder in active) {
                    if (reminder.remindAtMillis > now) {
                        scheduler.schedule(reminder.id, reminder.remindAtMillis)
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "exact_alarm_reschedule_failed", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "ExactAlarmPermissionReceiver"
    }
}
