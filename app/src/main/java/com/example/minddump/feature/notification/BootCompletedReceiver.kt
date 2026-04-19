package com.example.minddump.feature.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.minddump.di.AppModule
import com.example.minddump.di.RepositoryModule
import com.example.minddump.feature.capsule.data.local.ReminderStatusValues
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * [AUTO] After reboot, reschedule ACTIVE reminders whose fire time is still in the future.
 * [OUT] AlarmManager pending intents restored for each due reminder.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext
        val scheduler = ReminderScheduler(app)
        runBlocking {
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
        }
    }
}
