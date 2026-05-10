package com.minddump.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CapsuleMediaItemDao {
    @Query("SELECT * FROM capsule_media_items WHERE capsuleId = :capsuleId ORDER BY sortOrder ASC, id ASC")
    fun observeByCapsuleId(capsuleId: String): Flow<List<CapsuleMediaItemEntity>>

    @Query("SELECT * FROM capsule_media_items WHERE capsuleId = :capsuleId ORDER BY sortOrder ASC, id ASC")
    fun listByCapsuleIdSync(capsuleId: String): List<CapsuleMediaItemEntity>

    @Query("SELECT * FROM capsule_media_items WHERE id = :id")
    fun getById(id: Long): CapsuleMediaItemEntity?

    @Query("SELECT COUNT(*) FROM capsule_media_items WHERE uri = :uri")
    fun countByUri(uri: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(items: List<CapsuleMediaItemEntity>): List<Long>

    @Query("DELETE FROM capsule_media_items WHERE capsuleId = :capsuleId")
    fun deleteByCapsuleId(capsuleId: String): Int

    @Query("DELETE FROM capsule_media_items WHERE id = :id")
    fun deleteById(id: Long): Int

    @Query(
        "UPDATE capsule_media_items SET remotePath = :remotePath, updatedAt = :updatedAt WHERE id = :id",
    )
    fun updateRemotePathWithTimestamp(id: Long, remotePath: String, updatedAt: Long): Int

    @Query("UPDATE capsule_media_items SET remotePath = :remotePath WHERE id = :id")
    fun updateRemotePath(id: Long, remotePath: String): Int

    @Query("SELECT * FROM capsule_media_items WHERE remotePath IS NOT NULL")
    fun listAllWithRemotePath(): List<CapsuleMediaItemEntity>

    @Query(
        "SELECT * FROM capsule_media_items WHERE remotePath = :remotePath AND capsuleId = :capsuleId",
    )
    fun getByRemotePath(capsuleId: String, remotePath: String): CapsuleMediaItemEntity?

    @Query(
        """
        UPDATE capsule_media_items
        SET uri = :uri, mimeType = :mimeType, width = :width,
            height = :height, sizeBytes = :sizeBytes, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun updateDownloadedMedia(
        id: Long,
        uri: String,
        mimeType: String,
        width: Int?,
        height: Int?,
        sizeBytes: Long?,
        updatedAt: Long,
    ): Int

    @Query(
        """
        SELECT m.capsuleId AS capsuleId, m.uri AS uri, m.remotePath AS remotePath
        FROM capsule_media_items m
        INNER JOIN flash_capsules c ON c.id = m.capsuleId
        WHERE c.deletedAt IS NULL
          AND m.sortOrder = (
            SELECT MIN(m2.sortOrder)
            FROM capsule_media_items m2
            WHERE m2.capsuleId = m.capsuleId
          )
        """,
    )
    fun observeFirstMediaForActiveCapsules(): Flow<List<CapsuleFirstMediaRow>>

    @Query(
        """
        SELECT m.capsuleId AS capsuleId, m.id AS mediaId, m.uri AS uri, m.mimeType AS mimeType,
               m.remotePath AS remotePath
        FROM capsule_media_items m
        INNER JOIN flash_capsules c ON c.id = m.capsuleId
        WHERE c.deletedAt IS NULL
        ORDER BY m.capsuleId ASC, m.sortOrder ASC, m.id ASC
        """,
    )
    fun observeMediaForActiveCapsules(): Flow<List<CapsuleActiveMediaRow>>
}
