package com.example.minddump.feature.flashnote.domain

data class FlashNoteItem(
    val id: Long,
    val content: String,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long
)
