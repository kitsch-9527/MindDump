package com.example.minddump.feature.capsule.domain

data class CapsuleMediaItem(
    val id: Long,
    val capsuleId: Long,
    val uri: String,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
    val sizeBytes: Long?,
    val sortOrder: Int,
)
