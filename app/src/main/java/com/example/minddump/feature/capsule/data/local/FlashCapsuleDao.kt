package com.example.minddump.feature.capsule.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FlashCapsuleDao {
    @Insert
    fun insert(entity: FlashCapsuleEntity): Long

    @Update
    fun update(entity: FlashCapsuleEntity): Int

    @Query("SELECT * FROM flash_capsules WHERE id = :id")
    fun getById(id: Long): FlashCapsuleEntity?

    @Query("SELECT * FROM flash_capsules WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeActiveDesc(): Flow<List<FlashCapsuleEntity>>

    @Query("SELECT * FROM flash_capsules WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeDeletedDesc(): Flow<List<FlashCapsuleEntity>>

    @Query(
        """
        UPDATE flash_capsules
        SET deletedAt = NULL, updatedAt = :updatedAt
        WHERE id = :id AND deletedAt IS NOT NULL
        """,
    )
    fun restore(id: Long, updatedAt: Long): Int

    @Query("DELETE FROM flash_capsules WHERE deletedAt IS NOT NULL AND deletedAt < :cutoffMillis")
    fun purgeSoftDeletedBefore(cutoffMillis: Long): Int

    @Query("SELECT id FROM flash_capsules WHERE deletedAt IS NOT NULL AND deletedAt < :cutoffMillis")
    fun listIdsSoftDeletedBefore(cutoffMillis: Long): List<Long>

    @Query(
        """
        UPDATE flash_capsules
        SET deletedAt = :deletedAt, updatedAt = :updatedAt
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    fun softDelete(id: Long, deletedAt: Long, updatedAt: Long): Int

    /** Hard delete; child reminders are removed via ON DELETE CASCADE. */
    @Query("DELETE FROM flash_capsules WHERE id = :id")
    fun deleteById(id: Long): Int

    @Query(
        """
        UPDATE flash_capsules
        SET voiceRecordingPath = :path, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun updateVoiceRecordingPath(id: Long, path: String?, updatedAt: Long): Int
}
