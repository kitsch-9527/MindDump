package com.minddump.app.share.domain

import android.content.Context
import android.content.Intent
import com.minddump.app.navigation.TRIGGER_SOURCE_SYSTEM_SHARE
import com.minddump.app.share.data.SharedMediaImporter
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.MediaDraft
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.InputMethodValues

internal class SaveSharedPayloadUseCase(
    private val capsuleRepository: CapsuleRepository,
) {

    suspend fun execute(context: Context, intent: Intent): Result<String> {
        val app = context.applicationContext
        val placeholder = app.getString(
            com.minddump.app.R.string.share_ingress_image_only_placeholder,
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
        return capsuleRepository.upsertNoteWithMedia(
            id = null,
            rawContent = markdown,
            capsuleType = CapsuleTypeValues.BLUE,
            inputMethod = InputMethodValues.MANUAL,
            source = TRIGGER_SOURCE_SYSTEM_SHARE,
            items = mediaDrafts,
        )
    }
}
