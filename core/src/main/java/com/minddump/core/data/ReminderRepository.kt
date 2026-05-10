package com.minddump.core.data

import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.ReminderDao
import com.minddump.core.data.local.ReminderEntity
import com.minddump.core.data.local.ReminderStatusValues
import com.minddump.core.domain.Reminder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class ReminderRepository @Inject constructor(
    private val reminderDao: ReminderDao,
    private val flashCapsuleDao: FlashCapsuleDao,
) {
    fun observeByCapsule(capsuleId: String): Flow<List<Reminder>> =
        reminderDao.observeByCapsuleId(capsuleId).map { list -> list.map { it.toDomain() } }

    fun observeActiveUpcoming(nowMillis: Long): Flow<List<Reminder>> =
        reminderDao.observeActiveUpcoming(ReminderStatusValues.ACTIVE, nowMillis).map { list -> list.map { it.toDomain() } }

    suspend fun listByCapsuleSync(capsuleId: String): List<Reminder> =
        withContext(Dispatchers.IO) {
            reminderDao.listByCapsuleIdSync(capsuleId).map { it.toDomain() }
        }

    suspend fun scheduleReminder(
        capsuleId: String,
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
        Result.success(id)
    }

    suspend fun cancelAllForCapsule(capsuleId: String) = withContext(Dispatchers.IO) {
        for (r in reminderDao.listByCapsuleIdSync(capsuleId)) {
            reminderDao.updateStatus(r.id, ReminderStatusValues.INACTIVE, System.currentTimeMillis())
        }
    }

    suspend fun cancelReminder(reminderId: Long) = withContext(Dispatchers.IO) {
        reminderDao.updateStatus(reminderId, ReminderStatusValues.INACTIVE, System.currentTimeMillis())
    }

    private fun ReminderEntity.toDomain(): Reminder = Reminder(
        id = id,
        capsuleId = capsuleId,
        remindAt = remindAtMillis,
        remindStatus = status,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    suspend fun listByStatusSync(status: String): List<Reminder> = withContext(Dispatchers.IO) {
        reminderDao.listByStatusSync(status).map { it.toDomain() }
    }

    suspend fun updateRemindTimeAndStatus(
        id: Long,
        remindAtMillis: Long,
        status: String,
    ) = withContext(Dispatchers.IO) {
        reminderDao.updateRemindTimeAndStatus(id, remindAtMillis, status, System.currentTimeMillis())
    }
}
