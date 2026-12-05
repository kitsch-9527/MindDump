package com.example.minddump.feature.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.minddump.di.AppModule
import com.example.minddump.di.RepositoryModule
import com.example.minddump.feature.capsule.data.local.ReminderStatusValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [AUTO] After reboot, reschedule ACTIVE reminders whose fire time is still in the future.
 * [OUT] AlarmManager pending intents restored for each due reminder.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val app = context.applicationContext
        val scheduler = ReminderScheduler(app)
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val dao = RepositoryModule.provideReminderDao(app)
                val active = withContext(Dispatchers.IO) {
                    dao.listByStatusSync(ReminderStatusValues.ACTIVE)
                }
                val now = System.currentTimeMillis()
                for (r in active) {
                    if (r.remindAtMillis > now) {
                        scheduler.schedule(r.id, r.remindAtMillis)
                    }
                }
                AppModule.init(app)
                AppModule.bootRecoveryCoordinator.onBootCompleted(app)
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
