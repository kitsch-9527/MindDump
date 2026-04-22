package com.example.minddump.feature.editor.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.example.minddump.feature.flashnote.ui.FlashMediaEditorItem
import com.example.minddump.feature.flashnote.ui.FlashNoteMarkdownSurfaceMode
import com.example.minddump.feature.flashnote.ui.MarkdownWysiwygEditor

@Composable
fun EditorMarkdownSection(
    value: String,
    onValueChange: (String) -> Unit,
    surfaceMode: FlashNoteMarkdownSurfaceMode,
    onSurfaceModeChange: (FlashNoteMarkdownSurfaceMode) -> Unit,
    label: String,
    mediaItems: List<FlashMediaEditorItem>,
    modifier: Modifier = Modifier,
    verticalExpand: Boolean = false,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    minLines: Int = 4,
    accentColor: Color,
    showSurfaceLabel: Boolean = true,
    showMarkdownSurfaceModeControls: Boolean = true,
    showToolbar: Boolean = true,
    onPickImages: (() -> Unit)? = null,
    onRemoveMedia: ((FlashMediaEditorItem) -> Unit)? = null,
    mediaStripOuterSpacing: Dp? = null,
    suppressComposeEditMinHeight: Boolean = false,
) {
    MarkdownWysiwygEditor(
        value = value,
        onValueChange = onValueChange,
        surfaceMode = surfaceMode,
        onSurfaceModeChange = onSurfaceModeChange,
        label = label,
        mediaItems = mediaItems,
        modifier = modifier,
        verticalExpand = verticalExpand,
        enabled = enabled,
        isError = isError,
        supportingText = supportingText,
        minLines = minLines,
        accentColor = accentColor,
        showSurfaceLabel = showSurfaceLabel,
        showMarkdownSurfaceModeControls = showMarkdownSurfaceModeControls,
        showToolbar = showToolbar,
        onPickImages = onPickImages,
        onRemoveMedia = onRemoveMedia,
        mediaStripOuterSpacing = mediaStripOuterSpacing,
        suppressComposeEditMinHeight = suppressComposeEditMinHeight,
    )
}
