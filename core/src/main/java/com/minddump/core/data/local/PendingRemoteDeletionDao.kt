package com.minddump.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface PendingRemoteDeletionDao {
    @Query("SELECT * FROM pending_remote_deletions ORDER BY createdAt ASC")
    fun listAll(): List<PendingRemoteDeletionEntity>

    @Insert
    fun insert(entity: PendingRemoteDeletionEntity): Long

    @Query("DELETE FROM pending_remote_deletions WHERE id = :id")
    fun deleteById(id: Long): Int
}
