package com.example.minddump.feature.notification

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import com.example.minddump.R
import com.example.minddump.di.RepositoryModule
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ReminderStatusValues
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class CapsuleReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val reminderId = intent?.getLongExtra(ReminderExtras.REMINDER_ID, -1L) ?: -1L
        if (reminderId < 0L) return
        val app = context.applicationContext
        when (intent?.action) {
            ReminderActions.FIRE -> handleFire(app, reminderId)
            ReminderActions.SNOOZE -> handleSnooze(app, reminderId)
            ReminderActions.COMPLETE -> handleComplete(app, reminderId)
        }
    }

    private fun handleFire(app: Context, reminderId: Long) {
        runBlocking {
            val reminderDao = RepositoryModule.provideReminderDao(app)
            val capsuleDao = RepositoryModule.provideFlashCapsuleDao(app)
            val entity = withContext(Dispatchers.IO) { reminderDao.getById(reminderId) } ?: return@runBlocking
            if (entity.status != ReminderStatusValues.ACTIVE) return@runBlocking
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                reminderDao.updateStatus(reminderId, ReminderStatusValues.TRIGGERED, now)
            }
            val capsule = withContext(Dispatchers.IO) { capsuleDao.getById(entity.capsuleId) }
            val title = app.getString(R.string.reminder_notification_title)
            val body = capsule?.content?.trim()?.take(200)
                ?: app.getString(R.string.reminder_notification_body_fallback)
            val useRedChannel = capsule?.capsuleType == CapsuleTypeValues.RED ||
                ReminderDndHelper.shouldUseRedPriorityChannel(app, capsule?.capsuleType ?: "")
            if (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                ReminderNotificationHelper.showReminder(
                    context = app,
                    reminderId = reminderId,
                    capsuleId = entity.capsuleId,
                    title = title,
                    body = body,
                    useRedChannel = useRedChannel,
                )
            }
        }
    }

    private fun handleSnooze(app: Context, reminderId: Long) {
        val scheduler = ReminderScheduler(app)
        runBlocking {
            val reminderDao = RepositoryModule.provideReminderDao(app)
            val row = withContext(Dispatchers.IO) { reminderDao.getById(reminderId) } ?: return@runBlocking
            if (row.status != ReminderStatusValues.ACTIVE && row.status != ReminderStatusValues.TRIGGERED) {
                return@runBlocking
            }
            val next = System.currentTimeMillis() + SNOOZE_MS
            val now = System.currentTimeMillis()
            scheduler.cancel(reminderId)
            withContext(Dispatchers.IO) {
                reminderDao.updateRemindTimeAndStatus(
                    id = reminderId,
                    remindAtMillis = next,
                    status = ReminderStatusValues.ACTIVE,
                    updatedAt = now,
                )
            }
            scheduler.schedule(reminderId, next)
        }
    }

    private fun handleComplete(app: Context, reminderId: Long) {
        runBlocking {
            val scheduler = ReminderScheduler(app)
            val reminderDao = RepositoryModule.provideReminderDao(app)
            scheduler.cancel(reminderId)
            withContext(Dispatchers.IO) {
                reminderDao.updateStatus(
                    reminderId,
                    ReminderStatusValues.INACTIVE,
                    System.currentTimeMillis(),
                )
            }
        }
    }

    private companion object {
        private const val SNOOZE_MS = 10 * 60 * 1000L
    }
}
