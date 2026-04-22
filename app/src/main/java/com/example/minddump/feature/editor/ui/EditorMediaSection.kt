package com.example.minddump.feature.editor.ui

import androidx.compose.runtime.Composable
import com.example.minddump.feature.flashnote.ui.FlashMediaEditorItem
import com.example.minddump.feature.flashnote.ui.FlashNoteEditorMediaStrip

@Composable
fun EditorMediaSection(
    items: List<FlashMediaEditorItem>,
    enabled: Boolean,
    onRemoveItem: (FlashMediaEditorItem) -> Unit,
    onMoveItemUp: (FlashMediaEditorItem) -> Unit,
    onMoveItemDown: (FlashMediaEditorItem) -> Unit,
) {
    FlashNoteEditorMediaStrip(
        items = items,
        enabled = enabled,
        onRemoveItem = onRemoveItem,
        onMoveItemUp = onMoveItemUp,
        onMoveItemDown = onMoveItemDown,
    )
}
