package com.minddump.core.editor

import kotlinx.serialization.Serializable

@Serializable
data class NoteImage(
    val id: Long = 0,
    val uri: String,
    val mimeType: String = "",
    val sortOrder: Int = 0,
)
