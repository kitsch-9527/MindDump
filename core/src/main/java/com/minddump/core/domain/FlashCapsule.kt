package com.minddump.core.domain

data class FlashCapsule(
    val id: String,
    val content: String,
    val capsuleType: String,
    val inputMethod: String,
    val triggerSource: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val syncStatus: String,
    val contentMode: String,
    val voiceRecordingPath: String? = null,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val tags: String? = null,
    val attributionSource: String? = null,
)
