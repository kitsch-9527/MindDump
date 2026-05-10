package com.minddump.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.minddump.core.data.local.ReminderDao
import com.minddump.core.data.local.ReminderStatusValues
import com.minddump.service.a11y.recovery.BootRecoveryCoordinator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * [AUTO] After reboot, reschedule ACTIVE reminders whose fire time is still in the future.
 * [OUT] AlarmManager pending intents restored for each due reminder.
 */
@AndroidEntryPoint
class BootCompletedReceiver : BroadcastReceiver() {

    @Inject lateinit var reminderDao: ReminderDao
    @Inject lateinit var bootRecoveryCoordinator: BootRecoveryCoordinator

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val app = context.applicationContext
        val scheduler = ReminderScheduler(app)
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val active = withContext(Dispatchers.IO) {
                    reminderDao.listByStatusSync(ReminderStatusValues.ACTIVE)
                }
                val now = System.currentTimeMillis()
                for (r in active) {
                    if (r.remindAtMillis > now) {
                        scheduler.schedule(r.id, r.remindAtMillis)
                    }
                }
                // Check A11y service health on boot; only sends notification if unhealthy
                bootRecoveryCoordinator.onBootCompleted(app)
            } catch (t: Throwable) {
                Log.e(TAG, "boot_restore_failed", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
