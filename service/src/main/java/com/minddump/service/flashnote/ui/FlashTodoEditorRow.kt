package com.minddump.service.flashnote.ui

data class FlashTodoEditorRow(
    val rowId: Long,
    val serverItemId: Long?,
    val text: String,
    val isDone: Boolean,
)
