package com.example.minddump.feature.editor.ui

import androidx.compose.runtime.Composable
import com.example.minddump.feature.flashnote.ui.FlashNoteInAppEditorScaffold
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModel

/** Editor route entry (existing capsule / persisted draft). */
@Composable
fun EditorScreen(
    vm: FlashNoteViewModel,
    routeKey: String,
    source: String,
    isNewNoteRoute: Boolean,
    initialMarkdownSurfaceNav: String?,
) {
    FlashNoteInAppEditorScaffold(
        vm = vm,
        routeKey = routeKey,
        source = source,
        isNewNoteRoute = isNewNoteRoute,
        initialMarkdownSurfaceNav = initialMarkdownSurfaceNav,
    )
}
