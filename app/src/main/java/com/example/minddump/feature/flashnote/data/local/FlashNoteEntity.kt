package com.example.minddump.feature.flashnote.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "flash_notes")
data class FlashNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long
)
