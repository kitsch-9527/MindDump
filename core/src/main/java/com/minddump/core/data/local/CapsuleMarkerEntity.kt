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
 * 会议时间点标记（19 号 T6，📌 / Q10）：AI 总结 prompt 的分段锚点。
 */
@Entity(
    tableName = "capsule_markers",
    foreignKeys = [
        ForeignKey(
            entity = FlashCapsuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["capsuleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["capsuleId", "offsetMs"]),
    ],
)
data class CapsuleMarkerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val capsuleId: String,
    /** 📌 时间点（录音内偏移毫秒）。 */
    val offsetMs: Long,
    /** 标签（默认"标记 n"）。 */
    val label: String,
)

@Dao
interface CapsuleMarkerDao {
    @Query("SELECT * FROM capsule_markers WHERE capsuleId = :capsuleId ORDER BY offsetMs ASC, id ASC")
    fun observeByCapsuleId(capsuleId: String): Flow<List<CapsuleMarkerEntity>>

    @Query("SELECT * FROM capsule_markers WHERE capsuleId = :capsuleId ORDER BY offsetMs ASC, id ASC")
    fun listByCapsuleIdSync(capsuleId: String): List<CapsuleMarkerEntity>

    @Insert
    fun insert(marker: CapsuleMarkerEntity): Long

    @Insert
    fun insertAll(markers: List<CapsuleMarkerEntity>): List<Long>

    @Query("DELETE FROM capsule_markers WHERE capsuleId = :capsuleId")
    fun deleteByCapsuleId(capsuleId: String): Int
}
