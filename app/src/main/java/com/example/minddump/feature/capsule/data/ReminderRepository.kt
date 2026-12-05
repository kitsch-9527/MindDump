package com.example.minddump.feature.capsule.data

import com.example.minddump.feature.capsule.data.local.FlashCapsuleDao
import com.example.minddump.feature.capsule.data.local.ReminderDao
import com.example.minddump.feature.capsule.data.local.ReminderEntity
import com.example.minddump.feature.capsule.data.local.ReminderStatusValues
import com.example.minddump.feature.notification.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class ReminderRepository(
    private val reminderDao: ReminderDao,
    private val flashCapsuleDao: FlashCapsuleDao,
    private val scheduler: ReminderScheduler,
) {
    fun observeByCapsule(capsuleId: Long): Flow<List<ReminderEntity>> =
        reminderDao.observeByCapsuleId(capsuleId)

    fun observeActiveUpcoming(nowMillis: Long): Flow<List<ReminderEntity>> =
        reminderDao.observeActiveUpcoming(ReminderStatusValues.ACTIVE, nowMillis)

    suspend fun scheduleReminder(
        capsuleId: Long,
        remindAtMillis: Long,
        timezoneId: String,
    ): Result<Long> = withContext(Dispatchers.IO) {
        val cap = flashCapsuleDao.getById(capsuleId)
            ?: return@withContext Result.failure(IllegalStateException("capsule_missing"))
        if (cap.deletedAt != null) {
            return@withContext Result.failure(IllegalStateException("capsule_deleted"))
        }
        val minAt = System.currentTimeMillis() + 60_000L
        if (remindAtMillis < minAt) {
            return@withContext Result.failure(IllegalArgumentException("time_too_soon"))
        }
        val now = System.currentTimeMillis()
        val entity = ReminderEntity(
            id = 0,
            capsuleId = capsuleId,
            remindAtMillis = remindAtMillis,
            timezoneId = timezoneId,
            status = ReminderStatusValues.ACTIVE,
            createdAt = now,
            updatedAt = now,
        )
        val id = reminderDao.insert(entity)
        scheduler.schedule(id, remindAtMillis)
        Result.success(id)
    }

    suspend fun cancelAllForCapsule(capsuleId: Long) = withContext(Dispatchers.IO) {
        for (r in reminderDao.listByCapsuleIdSync(capsuleId)) {
            scheduler.cancel(r.id)
            reminderDao.updateStatus(
                r.id,
                ReminderStatusValues.INACTIVE,
                System.currentTimeMillis(),
            )
        }
    }

    suspend fun cancelReminder(reminderId: Long) = withContext(Dispatchers.IO) {
        scheduler.cancel(reminderId)
        reminderDao.updateStatus(
            reminderId,
            ReminderStatusValues.INACTIVE,
            System.currentTimeMillis(),
        )
    }
}
