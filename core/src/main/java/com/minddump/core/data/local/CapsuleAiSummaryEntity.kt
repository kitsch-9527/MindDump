package com.minddump.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * AI 总结（19 号 T7）：最新一条 = 当前生效总结；历史保留可回看。
 * [contentJson] 结构：`{"points":[],"decisions":[],"actions":[{"text":"","done":false}]}`。
 */
@Entity(
    tableName = "capsule_ai_summaries",
    foreignKeys = [
        ForeignKey(
            entity = FlashCapsuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["capsuleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["capsuleId", "createdAt"]),
    ],
)
data class CapsuleAiSummaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val capsuleId: String,
    /** 如 `gpt-4o-mini`。 */
    val model: String,
    /** prompt 模板版本（可回溯）。 */
    val promptVersion: String,
    /** 上传字符数（隐私披露用）。 */
    val charsUploaded: Int,
    val contentJson: String,
    /** One of [AiSummaryStatusValues]. */
    val status: String,
    val createdAt: Long,
)

object AiSummaryStatusValues {
    const val GENERATING = "GENERATING"
    const val READY = "READY"
    const val FAILED = "FAILED"
}

@Dao
interface CapsuleAiSummaryDao {
    /** 最新一条 = 当前生效总结。 */
    @Query("SELECT * FROM capsule_ai_summaries WHERE capsuleId = :capsuleId ORDER BY createdAt DESC, id DESC LIMIT 1")
    fun observeLatestByCapsuleId(capsuleId: String): Flow<CapsuleAiSummaryEntity?>

    @Query("SELECT * FROM capsule_ai_summaries WHERE capsuleId = :capsuleId ORDER BY createdAt DESC, id DESC")
    fun listByCapsuleIdSync(capsuleId: String): List<CapsuleAiSummaryEntity>

    @Insert
    fun insert(summary: CapsuleAiSummaryEntity): Long

    @Query("UPDATE capsule_ai_summaries SET status = :status, contentJson = :contentJson WHERE id = :id")
    fun updateStatusAndContent(id: Long, status: String, contentJson: String): Int

    @Query("DELETE FROM capsule_ai_summaries WHERE capsuleId = :capsuleId")
    fun deleteByCapsuleId(capsuleId: String): Int
}
