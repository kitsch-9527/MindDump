package com.example.minddump.feature.sharednote.domain

import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.flashnote.data.trimmedNonBlankContent

/**
 * Shared validation for note bodies and todo lines before persistence.
 */
object NoteValidator {
    fun trimmedNoteBody(raw: String): String? = trimmedNonBlankContent(raw)

    fun hasAnyTodoLine(lines: List<TodoLineDraft>): Boolean =
        lines.any { it.text.trim().isNotEmpty() }
}
