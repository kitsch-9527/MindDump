package com.example.minddump.feature.flashnote.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownNoteExportBundleTest {

    @Test
    fun rewriteLegacyTokenToWikilink_rewritesOnlyMatchingToken() {
        val markdown = """
            before
            ![a](minddump-media://42)
            ![b](minddump-media://7)
            after
        """.trimIndent()

        val out = MarkdownNoteExportBundle.rewriteLegacyTokenToWikilink(
            markdown = markdown,
            token = "42",
            relativePath = "attachments/2026/04/hash.jpg",
        )

        assertEquals(
            "before\n![[attachments/2026/04/hash.jpg]]\n![b](minddump-media://7)\nafter",
            out,
        )
    }

    @Test
    fun rewriteLegacyTokenToWikilink_rewritesAllOccurrencesOfSameToken() {
        val markdown = """
            ![a](minddump-media://42)
            ![b](minddump-media://7)
            ![c](minddump-media://42)
        """.trimIndent()

        val out = MarkdownNoteExportBundle.rewriteLegacyTokenToWikilink(
            markdown = markdown,
            token = "42",
            relativePath = "attachments/x/one.jpg",
        )

        assertEquals(
            "![[attachments/x/one.jpg]]\n![b](minddump-media://7)\n![[attachments/x/one.jpg]]",
            out,
        )
    }

    @Test
    fun buildFileSafeBaseName_usesHeadingAndSanitizesReservedCharacters() {
        val markdown = "# Export: demo/plan?*<test>|\"name\"\nbody"
        val baseName = MarkdownNoteExportBundle.buildFileSafeBaseName(markdown)
        assertEquals("Export_ demo_plan___test___name", baseName)
    }

    @Test
    fun buildFileSafeBaseName_blankFallsBackToDefault() {
        val markdown = "   \n\n"
        val baseName = MarkdownNoteExportBundle.buildFileSafeBaseName(markdown)
        assertEquals("minddump_note", baseName)
    }
}
