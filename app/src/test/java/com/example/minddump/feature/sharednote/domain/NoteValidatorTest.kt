package com.example.minddump.feature.sharednote.domain

import com.example.minddump.feature.capsule.data.TodoLineDraft
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteValidatorTest {

    @Test
    fun trimmedNoteBody_blank_isNull() {
        assertNull(NoteValidator.trimmedNoteBody(""))
        assertNull(NoteValidator.trimmedNoteBody("   \n"))
    }

    @Test
    fun hasAnyTodoLine_false_when_all_blank() {
        assertFalse(
            NoteValidator.hasAnyTodoLine(
                listOf(TodoLineDraft("  ", false), TodoLineDraft("", false)),
            ),
        )
    }

    @Test
    fun hasAnyTodoLine_true_when_non_blank() {
        assertTrue(
            NoteValidator.hasAnyTodoLine(
                listOf(TodoLineDraft("x", false)),
            ),
        )
    }
}
