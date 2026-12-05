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

    @Query("SELECT uri FROM capsule_media_items")
    fun listAllUrisSync(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(items: List<CapsuleMediaItemEntity>): List<Long>

    @Query("DELETE FROM capsule_media_items WHERE capsuleId = :capsuleId")
    fun deleteByCapsuleId(capsuleId: String): Int

    @Query("DELETE FROM capsule_media_items WHERE id = :id")
    fun deleteById(id: Long): Int

    /** 图注写路径（27 号 Q19）：extensions 前向兼容 JSON 的 caption 键读改写落点。 */
    @Query("UPDATE capsule_media_items SET extensions = :extensions, updatedAt = :now WHERE id = :id")
    fun updateExtensions(id: Long, extensions: String?, now: Long): Int

    @Query(
        """
        SELECT m.capsuleId AS capsuleId, m.uri AS uri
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
        SELECT m.capsuleId AS capsuleId, m.id AS mediaId, m.uri AS uri, m.mimeType AS mimeType
        FROM capsule_media_items m
        INNER JOIN flash_capsules c ON c.id = m.capsuleId
        WHERE c.deletedAt IS NULL
        ORDER BY m.capsuleId ASC, m.sortOrder ASC, m.id ASC
        """,
    )
    fun observeMediaForActiveCapsules(): Flow<List<CapsuleActiveMediaRow>>

    /** 活跃胶囊的全量媒体行（27 号：面板图片标/图注/查看层共用一张 map；entity 含 extensions）。 */
    @Query(
        """
        SELECT m.* FROM capsule_media_items m
        INNER JOIN flash_capsules c ON c.id = m.capsuleId
        WHERE c.deletedAt IS NULL
        ORDER BY m.capsuleId ASC, m.sortOrder ASC, m.id ASC
        """,
    )
    fun observeAllMediaForActiveCapsules(): Flow<List<CapsuleMediaItemEntity>>
}
