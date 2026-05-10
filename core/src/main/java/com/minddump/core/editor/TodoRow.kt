package com.minddump.core.editor

import kotlinx.serialization.Serializable

@Serializable
data class TodoRow(
    val text: String,
    val isDone: Boolean,
)
