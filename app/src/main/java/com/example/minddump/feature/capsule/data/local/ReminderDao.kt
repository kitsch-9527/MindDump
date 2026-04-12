package com.example.minddump.feature.capsule.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Insert
    fun insert(entity: ReminderEntity): Long

    @Update
    fun update(entity: ReminderEntity): Int

    @Query("SELECT * FROM capsule_reminders WHERE id = :id")
    fun getById(id: Long): ReminderEntity?

    @Query("SELECT * FROM capsule_reminders WHERE capsuleId = :capsuleId ORDER BY remindAtMillis ASC")
    fun observeByCapsuleId(capsuleId: Long): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM capsule_reminders WHERE capsuleId = :capsuleId")
    fun listByCapsuleIdSync(capsuleId: Long): List<ReminderEntity>

    @Query("SELECT * FROM capsule_reminders WHERE status = :status ORDER BY remindAtMillis ASC")
    fun listByStatusSync(status: String): List<ReminderEntity>

    /**
     * Active reminders whose fire time is still in the future (relative to [nowMillis]),
     * earliest first. Used for overlay / feed aggregation.
     */
    @Query(
        """
        SELECT * FROM capsule_reminders
        WHERE status = :status AND remindAtMillis >= :nowMillis
        ORDER BY remindAtMillis ASC
        """,
    )
    fun observeActiveUpcoming(status: String, nowMillis: Long): Flow<List<ReminderEntity>>

    @Query(
        """
        UPDATE capsule_reminders
        SET status = :status, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun updateStatus(id: Long, status: String, updatedAt: Long): Int

    @Query(
        """
        UPDATE capsule_reminders
        SET remindAtMillis = :remindAtMillis, status = :status, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun updateRemindTimeAndStatus(
        id: Long,
        remindAtMillis: Long,
        status: String,
        updatedAt: Long,
    ): Int
}
