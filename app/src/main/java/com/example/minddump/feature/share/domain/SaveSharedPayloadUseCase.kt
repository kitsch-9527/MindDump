package com.example.minddump.feature.share.domain

import android.content.Context
import android.content.Intent
import com.example.minddump.app.navigation.TRIGGER_SOURCE_SYSTEM_SHARE
import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.flashnote.ui.MarkdownMediaAdapter
import com.example.minddump.feature.share.data.SharedMediaImporter
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway

internal class SaveSharedPayloadUseCase(
    private val gateway: CapsuleNoteGateway,
) {

    suspend fun execute(context: Context, intent: Intent): Result<Long> {
        val app = context.applicationContext
        val placeholder = app.getString(
            com.example.minddump.R.string.share_ingress_image_only_placeholder,
        )
        val parsed = ShareIntentParser(app, placeholder).parse(intent)
            ?: return Result.failure(IllegalStateException("share_empty_payload"))

        val importer = SharedMediaImporter(app)
        val mediaDrafts = mutableListOf<MediaDraft>()
        for ((index, uri) in parsed.imageUris.withIndex()) {
            val draft = importer.importAsMediaDraft(uri, sortOrder = index).getOrElse { return Result.failure(it) }
            mediaDrafts += draft
        }

        if (parsed.imageUris.isNotEmpty() && mediaDrafts.isEmpty()) {
            return Result.failure(IllegalStateException("share_image_import_all_failed"))
        }

        var markdown = parsed.markdownBody.trim()
        if (markdown.isBlank() && mediaDrafts.isNotEmpty()) {
            markdown = placeholder.trim()
        }
        mediaDrafts.forEachIndexed { index, draft ->
            val token = draft.tempRef ?: return Result.failure(IllegalStateException("share_media_missing_temp_ref"))
            val alt = app.getString(com.example.minddump.R.string.share_ingress_image_alt, index + 1)
            markdown = MarkdownMediaAdapter.appendReference(markdown, token, alt)
        }

        return gateway.upsertNoteWithMedia(
            id = null,
            rawContent = markdown,
            capsuleType = CapsuleTypeValues.BLUE,
            inputMethod = InputMethodValues.MANUAL,
            source = TRIGGER_SOURCE_SYSTEM_SHARE,
            items = mediaDrafts,
        )
    }
}
