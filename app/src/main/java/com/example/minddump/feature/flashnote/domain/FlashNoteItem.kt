package com.example.minddump.feature.flashnote.domain

import com.example.minddump.feature.capsule.domain.FlashCapsule

data class FlashNoteItem(
    val id: Long,
    val content: String,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Capsule color key; null for legacy flash_notes rows. */
    val capsuleType: String? = null,
)

fun FlashCapsule.toFlashNoteItem(): FlashNoteItem = FlashNoteItem(
    id = id,
    content = content,
    source = source,
    createdAt = createdAt,
    updatedAt = updatedAt,
    capsuleType = capsuleType,
)
