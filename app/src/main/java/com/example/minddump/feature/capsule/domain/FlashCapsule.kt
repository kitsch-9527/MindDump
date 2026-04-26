package com.example.minddump.feature.capsule.domain

/**
 * Domain model for a flash capsule (local-only in Phase 1).
 */
data class FlashCapsule(
    val id: Long,
    val content: String,
    val capsuleType: String,
    val inputMethod: String,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val noteId: String?,
    val syncStatus: String,
    val contentMode: String,
    val voiceRecordingPath: String? = null,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
)
