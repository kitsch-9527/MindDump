package com.example.minddump.feature.editor.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.minddump.feature.flashnote.ui.MarkdownEditToolbar

@Composable
fun EditorToolbar(
    enabled: Boolean,
    onPickImages: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    MarkdownEditToolbar(
        enabled = enabled,
        onPickImages = onPickImages,
        modifier = modifier,
    )
}
