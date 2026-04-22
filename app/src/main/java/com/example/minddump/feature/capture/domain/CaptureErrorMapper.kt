package com.example.minddump.feature.capture.domain

import android.content.Context
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.EmptyCapsuleContentException
import com.example.minddump.feature.capsule.data.EmptyTodoItemsException
import com.example.minddump.feature.flashnote.data.EmptyNoteContentException

object CaptureErrorMapper {
    fun toMessage(context: Context, e: Throwable): String =
        when (e) {
            is EmptyNoteContentException, is EmptyCapsuleContentException ->
                context.getString(R.string.flash_note_error_empty)
            is EmptyTodoItemsException ->
                context.getString(R.string.todo_empty_error)
            is IllegalStateException ->
                when {
                    e.message == "todo_mode_media_not_supported" ->
                        context.getString(R.string.flash_note_media_not_supported_for_todo)
                    e.message?.startsWith("invalid_media_reference:") == true ||
                        e.message?.startsWith("missing_media_reference:") == true ->
                        context.getString(R.string.flash_note_media_reference_invalid)
                    else -> context.getString(R.string.flash_note_error_save_failed)
                }
            else -> context.getString(R.string.flash_note_error_save_failed)
        }
}
