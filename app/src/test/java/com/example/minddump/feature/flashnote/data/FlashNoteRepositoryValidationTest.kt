package com.example.minddump.feature.flashnote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FlashNoteRepositoryValidationTest {

    @Test
    fun trimmedNonBlankContent_rejectsBlank() {
        assertNull(trimmedNonBlankContent(""))
        assertNull(trimmedNonBlankContent("   "))
        assertNull(trimmedNonBlankContent("\t\n"))
    }

    @Test
    fun trimmedNonBlankContent_returnsTrimmed() {
        assertEquals("a", trimmedNonBlankContent("  a  "))
        assertEquals("hello", trimmedNonBlankContent("hello"))
    }
}
