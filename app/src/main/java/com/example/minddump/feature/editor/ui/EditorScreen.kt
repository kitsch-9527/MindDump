package com.example.minddump.feature.editor.ui

import androidx.compose.runtime.Composable
import com.example.minddump.feature.flashnote.ui.FlashNoteInAppEditorScaffold
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModel

/** In-app editor route entry (new note from home or triggers, and existing capsule / persisted draft). */
@Composable
fun EditorScreen(
    vm: FlashNoteViewModel,
    routeKey: String,
    source: String,
    isNewNoteRoute: Boolean,
    initialMarkdownSurfaceNav: String?,
    onNavigateBack: () -> Unit,
) {
    FlashNoteInAppEditorScaffold(
        vm = vm,
        routeKey = routeKey,
        source = source,
        isNewNoteRoute = isNewNoteRoute,
        initialMarkdownSurfaceNav = initialMarkdownSurfaceNav,
        onNavigateBack = onNavigateBack,
    )
}
