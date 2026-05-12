package com.minddump.core.data.local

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
    fun getById(id: String): FlashCapsuleEntity?

    @Query("UPDATE flash_capsules SET syncStatus = :syncStatus WHERE id = :id")
    fun updateSyncStatusById(id: String, syncStatus: String): Int

    @Query(
        """
        UPDATE flash_capsules
        SET syncStatus = :syncStatus
        WHERE id = :id AND updatedAt = :expectedUpdatedAt
        """,
    )
    fun updateSyncStatusByIdIfUpdatedAt(id: String, syncStatus: String, expectedUpdatedAt: Long): Int

    @Query(
        """
        SELECT * FROM flash_capsules
        WHERE deletedAt IS NULL
        ORDER BY isPinned DESC, createdAt DESC
        """,
    )
    fun observeActiveDesc(): Flow<List<FlashCapsuleEntity>>

    @Query(
        """
        SELECT * FROM flash_capsules
        WHERE deletedAt IS NULL AND isFavorite = 1
        ORDER BY isPinned DESC, updatedAt DESC
        """,
    )
    fun observeActiveFavoritesDesc(): Flow<List<FlashCapsuleEntity>>

    @Query("SELECT * FROM flash_capsules WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeDeletedDesc(): Flow<List<FlashCapsuleEntity>>

    @Query(
        """
        UPDATE flash_capsules
        SET deletedAt = NULL, updatedAt = :updatedAt
        WHERE id = :id AND deletedAt IS NOT NULL
        """,
    )
    fun restore(id: String, updatedAt: Long): Int

    @Query("DELETE FROM flash_capsules WHERE deletedAt IS NOT NULL AND deletedAt < :cutoffMillis")
    fun purgeSoftDeletedBefore(cutoffMillis: Long): Int

    @Query("SELECT id FROM flash_capsules WHERE deletedAt IS NOT NULL AND deletedAt < :cutoffMillis")
    fun listIdsSoftDeletedBefore(cutoffMillis: Long): List<String>

    @Query(
        """
        UPDATE flash_capsules
        SET deletedAt = :deletedAt, updatedAt = :updatedAt
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long): Int

    /** Hard delete; child reminders are removed via ON DELETE CASCADE. */
    @Query("DELETE FROM flash_capsules WHERE id = :id")
    fun deleteById(id: String): Int

    @Query(
        """
        UPDATE flash_capsules
        SET voiceRecordingPath = :path, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun updateVoiceRecordingPath(id: String, path: String?, updatedAt: Long): Int

    @Query(
        """
        UPDATE flash_capsules
        SET isPinned = :pinned, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun setPinned(id: String, pinned: Boolean, updatedAt: Long): Int

    @Query(
        """
        UPDATE flash_capsules
        SET isFavorite = :favorite, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun setFavorite(id: String, favorite: Boolean, updatedAt: Long): Int

    @Query(
        """
        SELECT * FROM flash_capsules
        WHERE contentMode = :noteMode
          AND syncStatus IN (:pendingStatuses)
        ORDER BY updatedAt ASC
        """,
    )
    fun listPendingPushNotes(noteMode: String, pendingStatuses: List<String>): List<FlashCapsuleEntity>

    @Query("UPDATE flash_capsules SET attributionSource = :source WHERE id = :id")
    fun updateAttributionSource(id: String, source: String?): Int
}
