package com.example.minddump.feature.editor.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.minddump.feature.flashnote.ui.FlashTodoChecklistSection
import com.example.minddump.feature.flashnote.ui.FlashTodoEditorRow

@Composable
fun EditorTodoSection(
    rows: List<FlashTodoEditorRow>,
    onRowTextChange: (Long, String) -> Unit,
    onRowToggle: (Long) -> Unit,
    onAddRow: () -> Unit,
    enabled: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    errorMessage: String?,
) {
    FlashTodoChecklistSection(
        rows = rows,
        onRowTextChange = onRowTextChange,
        onRowToggle = onRowToggle,
        onAddRow = onAddRow,
        enabled = enabled,
        accentColor = accentColor,
        modifier = modifier,
        errorMessage = errorMessage,
    )
}
