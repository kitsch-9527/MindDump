package com.example.minddump.feature.flashnote.ui

/**
 * One row in the flash-note / overlay todo checklist editor.
 *
 * [rowId] is stable for Compose keys (persisted rows use the DB todo item id; new rows use negative ids).
 * [serverItemId] is set when the row is loaded from or written to [com.example.minddump.feature.capsule.data.CapsuleRepository].
 */
data class FlashTodoEditorRow(
    val rowId: Long,
    val serverItemId: Long?,
    val text: String,
    val isDone: Boolean,
)
