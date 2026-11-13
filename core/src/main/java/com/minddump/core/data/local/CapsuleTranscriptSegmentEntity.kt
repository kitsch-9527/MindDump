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
 * 会议转写分段（19 号 T5）：会议定稿时整批替换（与待办同模式）。
 */
@Entity(
    tableName = "capsule_transcript_segments",
    foreignKeys = [
        ForeignKey(
            entity = FlashCapsuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["capsuleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["capsuleId", "sortOrder"]),
    ],
)
data class CapsuleTranscriptSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val capsuleId: String,
    val sortOrder: Int,
    /** 录音内偏移（毫秒）。 */
    val offsetMs: Long,
    /** 发言人标签（A/B…，可手改）。 */
    val speaker: String,
    val text: String,
)

@Dao
interface CapsuleTranscriptSegmentDao {
    @Query("SELECT * FROM capsule_transcript_segments WHERE capsuleId = :capsuleId ORDER BY sortOrder ASC, id ASC")
    fun observeByCapsuleId(capsuleId: String): Flow<List<CapsuleTranscriptSegmentEntity>>

    @Query("SELECT * FROM capsule_transcript_segments WHERE capsuleId = :capsuleId ORDER BY sortOrder ASC, id ASC")
    fun listByCapsuleIdSync(capsuleId: String): List<CapsuleTranscriptSegmentEntity>

    @Insert
    fun insertAll(segments: List<CapsuleTranscriptSegmentEntity>): List<Long>

    @Query("DELETE FROM capsule_transcript_segments WHERE capsuleId = :capsuleId")
    fun deleteByCapsuleId(capsuleId: String): Int

    /** 会议定稿：整批替换。 */
    @Query("DELETE FROM capsule_transcript_segments WHERE capsuleId = :capsuleId")
    fun clearForReplace(capsuleId: String)
}
