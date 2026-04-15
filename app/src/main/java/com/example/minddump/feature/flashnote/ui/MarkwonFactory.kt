package com.example.minddump.feature.flashnote.ui

import android.content.Context
import io.noties.markwon.Markwon
import io.noties.markwon.SoftBreakAddsNewLinePlugin
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tasklist.TaskListPlugin
import io.noties.markwon.image.ImagesPlugin
import io.noties.markwon.image.coil.CoilImagesPlugin

/**
 * Central place for Markwon configuration so preview and editor stay aligned on extensions.
 */
class MarkwonFactory internal constructor(private val appContext: Context) {

    fun createEditorMarkwon(): Markwon =
        Markwon.builder(appContext)
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(TaskListPlugin.create(appContext))
            .usePlugin(SoftBreakAddsNewLinePlugin.create())
            .build()

    fun createPreviewMarkwon(): Markwon =
        Markwon.builder(appContext)
            .usePlugin(ImagesPlugin.create())
            .usePlugin(CoilImagesPlugin.create(appContext))
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(TaskListPlugin.create(appContext))
            .usePlugin(SoftBreakAddsNewLinePlugin.create())
            .build()
}
