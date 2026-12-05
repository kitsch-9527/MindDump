package com.minddump.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** 轻量列表 DTO（03 号 §10 目标演进 1）：全文仅 getCapsule 下发。 */
data class CapsuleListItemRow(
    val id: String,
    val content: String,
    val capsuleType: String,
    val inputMethod: String,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val contentMode: String,
    val voiceRecordingPath: String?,
    val isPinned: Boolean,
    val isFavorite: Boolean,
    val tags: String?,
    val attributionSource: String?,
    val relatedCapsuleId: String?,
    val todoTotalCount: Int,
    val todoCompletedCount: Int,
    val mediaCount: Int,
    val firstMediaUri: String?,
    /** 前 4 张附件 URI（'|' 分隔，按 sortOrder）；卡片微缩略图用。 */
    val mediaUrisCsv: String?,
    val hasVoice: Boolean,
)

/** 日期聚合行：活跃胶囊按本地日分组计数。 */
data class CapsuleDateCountRow(
    /** `YYYY-MM-DD`（本地时区，SQLite date(createdAt/1000,'unixepoch','localtime')）。 */
    val date: String,
    val count: Int,
)

@Dao
interface FlashCapsuleDao {
    @Insert
    fun insert(entity: FlashCapsuleEntity): Long

    @Update
    fun update(entity: FlashCapsuleEntity): Int

    @Query("SELECT * FROM flash_capsules WHERE id = :id")
    fun getById(id: String): FlashCapsuleEntity?

    /** 全量（含回收站）：启动期待办投影修复用（25 号 §10）。 */
    @Query("SELECT * FROM flash_capsules")
    fun listAllSync(): List<FlashCapsuleEntity>

    /** 附件 GC 判活：正文 markdown 内联引用（/media/<name>）也算引用；含回收站（恢复后须可用）。 */
    @Query("SELECT COUNT(*) FROM flash_capsules WHERE content LIKE '%' || :attachmentName || '%'")
    fun countContentRef(attachmentName: String): Int

    @Query(
        """
        SELECT * FROM flash_capsules
        WHERE deletedAt IS NULL
        ORDER BY isPinned DESC, updatedAt DESC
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

    /** 全量语音 WAV 路径（含回收站行）：孤儿产物清理的「被引用」白名单。 */
    @Query("SELECT voiceRecordingPath FROM flash_capsules WHERE voiceRecordingPath IS NOT NULL")
    suspend fun listAllVoiceRecordingPaths(): List<String>

    @Query(
        """
        UPDATE flash_capsules
        SET inputMethod = :inputMethod, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun updateInputMethod(id: String, inputMethod: String, updatedAt: Long): Int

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

    @Query("UPDATE flash_capsules SET attributionSource = :source WHERE id = :id")
    fun updateAttributionSource(id: String, source: String?): Int

    // ── 日期聚合与按日分页（α2：DAO 日期聚合 + 按日分页 + 轻量 DTO） ──────────────

    /** 活跃胶囊按本地日聚合（列表首屏：日期组 + 计数，不再全表拉取）。 */
    @Query(
        """
        SELECT date(createdAt / 1000, 'unixepoch', 'localtime') AS date, COUNT(*) AS count
        FROM flash_capsules
        WHERE deletedAt IS NULL
        GROUP BY date
        ORDER BY date DESC
        """,
    )
    fun observeActiveDateCounts(): Flow<List<CapsuleDateCountRow>>

    /** 回收站日期聚合。 */
    @Query(
        """
        SELECT date(deletedAt / 1000, 'unixepoch', 'localtime') AS date, COUNT(*) AS count
        FROM flash_capsules
        WHERE deletedAt IS NOT NULL
        GROUP BY date
        ORDER BY date DESC
        """,
    )
    fun observeDeletedDateCounts(): Flow<List<CapsuleDateCountRow>>

    /**
     * 轻量列表 DTO：某日的活跃胶囊（本地日窗口），待办进度/媒体计数/首图/语音一次性聚合，
     * [limit] + offset 分页。
     */
    @Query(
        """
        SELECT c.id AS id, c.content AS content, c.capsuleType AS capsuleType,
               c.inputMethod AS inputMethod, c.source AS source,
               c.createdAt AS createdAt, c.updatedAt AS updatedAt,
               c.deletedAt AS deletedAt, c.contentMode AS contentMode,
               c.voiceRecordingPath AS voiceRecordingPath,
               c.isPinned AS isPinned, c.isFavorite AS isFavorite,
               c.tags AS tags, c.attributionSource AS attributionSource,
               c.relatedCapsuleId AS relatedCapsuleId,
               IFNULL(t.totalCount, 0) AS todoTotalCount,
               IFNULL(t.completedCount, 0) AS todoCompletedCount,
               IFNULL(mc.mediaCount, 0) AS mediaCount,
               fm.firstMediaUri AS firstMediaUri,
               (SELECT group_concat(uri, '|') FROM (
                   SELECT uri FROM capsule_media_items m4
                   WHERE m4.capsuleId = c.id
                   ORDER BY m4.sortOrder ASC, m4.id ASC
                   LIMIT 4
               )) AS mediaUrisCsv,
               (c.voiceRecordingPath IS NOT NULL) AS hasVoice
        FROM flash_capsules c
        LEFT JOIN (
            SELECT capsuleId, COUNT(*) AS totalCount, SUM(isDone) AS completedCount
            FROM capsule_todo_items GROUP BY capsuleId
        ) t ON t.capsuleId = c.id
        LEFT JOIN (
            SELECT capsuleId, COUNT(*) AS mediaCount
            FROM capsule_media_items GROUP BY capsuleId
        ) mc ON mc.capsuleId = c.id
        LEFT JOIN (
            SELECT mi.capsuleId AS capsuleId, mi.uri AS firstMediaUri
            FROM capsule_media_items mi
            JOIN (
                SELECT capsuleId, MIN(sortOrder) AS minOrder
                FROM capsule_media_items GROUP BY capsuleId
            ) mo ON mo.capsuleId = mi.capsuleId AND mi.sortOrder = mo.minOrder
            GROUP BY mi.capsuleId
        ) fm ON fm.capsuleId = c.id
        WHERE c.deletedAt IS NULL
          AND c.createdAt >= :dayStartMillis AND c.createdAt < :dayEndMillis
        ORDER BY c.isPinned DESC, c.updatedAt DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    fun listActiveItemsByDate(
        dayStartMillis: Long,
        dayEndMillis: Long,
        limit: Int,
        offset: Int,
    ): List<CapsuleListItemRow>

    /** 回收站轻量列表（按软删日窗口）。 */
    @Query(
        """
        SELECT c.id AS id, c.content AS content, c.capsuleType AS capsuleType,
               c.inputMethod AS inputMethod, c.source AS source,
               c.createdAt AS createdAt, c.updatedAt AS updatedAt,
               c.deletedAt AS deletedAt, c.contentMode AS contentMode,
               c.voiceRecordingPath AS voiceRecordingPath,
               c.isPinned AS isPinned, c.isFavorite AS isFavorite,
               c.tags AS tags, c.attributionSource AS attributionSource,
               c.relatedCapsuleId AS relatedCapsuleId,
               IFNULL(t.totalCount, 0) AS todoTotalCount,
               IFNULL(t.completedCount, 0) AS todoCompletedCount,
               IFNULL(mc.mediaCount, 0) AS mediaCount,
               fm.firstMediaUri AS firstMediaUri,
               (SELECT group_concat(uri, '|') FROM (
                   SELECT uri FROM capsule_media_items m4
                   WHERE m4.capsuleId = c.id
                   ORDER BY m4.sortOrder ASC, m4.id ASC
                   LIMIT 4
               )) AS mediaUrisCsv,
               (c.voiceRecordingPath IS NOT NULL) AS hasVoice
        FROM flash_capsules c
        LEFT JOIN (
            SELECT capsuleId, COUNT(*) AS totalCount, SUM(isDone) AS completedCount
            FROM capsule_todo_items GROUP BY capsuleId
        ) t ON t.capsuleId = c.id
        LEFT JOIN (
            SELECT capsuleId, COUNT(*) AS mediaCount
            FROM capsule_media_items GROUP BY capsuleId
        ) mc ON mc.capsuleId = c.id
        LEFT JOIN (
            SELECT mi.capsuleId AS capsuleId, mi.uri AS firstMediaUri
            FROM capsule_media_items mi
            JOIN (
                SELECT capsuleId, MIN(sortOrder) AS minOrder
                FROM capsule_media_items GROUP BY capsuleId
            ) mo ON mo.capsuleId = mi.capsuleId AND mi.sortOrder = mo.minOrder
            GROUP BY mi.capsuleId
        ) fm ON fm.capsuleId = c.id
        WHERE c.deletedAt IS NOT NULL
          AND c.deletedAt >= :dayStartMillis AND c.deletedAt < :dayEndMillis
        ORDER BY c.deletedAt DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    fun listDeletedItemsByDate(
        dayStartMillis: Long,
        dayEndMillis: Long,
        limit: Int,
        offset: Int,
    ): List<CapsuleListItemRow>

    // ── 全文搜索（19 号 T8；FTS 优先、LIKE 回落隔离在 Repository） ────────────────

    /** FTS MATCH 命中的胶囊 id（含软删；调用方过滤）。 */
    @Query("SELECT capsuleId FROM capsule_fts WHERE capsule_fts MATCH :query")
    fun searchCapsuleIdsByFts(query: String): List<String>

    /** LIKE 回落（中文分词不足时）。 */
    @Query("SELECT id FROM flash_capsules WHERE content LIKE '%' || :rawQuery || '%'")
    fun searchCapsuleIdsByLike(rawQuery: String): List<String>
}
