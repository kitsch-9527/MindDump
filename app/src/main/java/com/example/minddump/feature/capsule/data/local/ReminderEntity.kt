package com.example.minddump.feature.capsule.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "capsule_reminders",
    foreignKeys = [
        ForeignKey(
            entity = FlashCapsuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["capsuleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["capsuleId"]),
        Index(value = ["remindAtMillis"]),
        Index(value = ["status"]),
    ],
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val capsuleId: Long,
    val remindAtMillis: Long,
    val timezoneId: String,
    /** One of [ReminderStatusValues]. */
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
)

object ReminderStatusValues {
    const val ACTIVE = "active"
    const val TRIGGERED = "triggered"
    const val DISMISSED = "dismissed"
    const val INACTIVE = "inactive"
}
