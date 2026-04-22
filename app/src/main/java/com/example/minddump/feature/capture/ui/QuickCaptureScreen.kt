package com.example.minddump.feature.capture.ui

import androidx.compose.runtime.Composable
import com.example.minddump.feature.flashnote.ui.FlashNoteInAppEditorScaffold
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModel

/** Quick capture route entry (new note session). */
@Composable
fun QuickCaptureScreen(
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
