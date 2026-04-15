package com.example.minddump.feature.flashnote.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownMediaAdapterTest {

    @Test
    fun appendReference_appendsWithSingleNewline() {
        val markdown = "line 1\nline 2\n"
        val out = MarkdownMediaAdapter.appendReference(
            markdown = markdown,
            token = "temp-1",
            altText = "shot",
        )
        assertEquals("line 1\nline 2\n![shot](minddump-media://temp-1)", out)
    }

    @Test
    fun removeReferencesByToken_removesAllMatches() {
        val markdown = """
            intro
            ![a](minddump-media://42)
            middle
            ![b](minddump-media://42)
            tail
        """.trimIndent()
        val out = MarkdownMediaAdapter.removeReferencesByToken(markdown, "42")
        assertEquals("intro\nmiddle\ntail", out)
    }

    @Test
    fun clearAllReferences_keepsNormalMarkdown() {
        val markdown = """
            # title
            ![img](minddump-media://123)
            - item
            ![another](minddump-media://temp-a)
        """.trimIndent()
        val out = MarkdownMediaAdapter.clearAllReferences(markdown)
        assertEquals("# title\n- item", out)
    }

    @Test
    fun parseRefs_extractsAltAndToken() {
        val markdown = "x ![hello](minddump-media://55) y"
        val refs = MarkdownMediaAdapter.parseRefs(markdown)
        assertEquals(1, refs.size)
        assertEquals("hello", refs.first().altText)
        assertEquals("55", refs.first().token)
    }

    @Test
    fun orderedDistinctTokens_preservesReferenceOrder() {
        val markdown = """
            ![a](minddump-media://2)
            text
            ![b](minddump-media://1)
            ![c](minddump-media://2)
        """.trimIndent()
        val tokens = MarkdownMediaAdapter.orderedDistinctTokens(markdown)
        assertEquals(listOf("2", "1"), tokens)
    }

    @Test
    fun tokenNearestCursor_prefersContainingReference() {
        val markdown = "x ![hello](minddump-media://55) y ![world](minddump-media://66)"
        val idx = markdown.indexOf("minddump-media://55")
        val token = MarkdownMediaAdapter.tokenNearestCursor(markdown, idx)
        assertEquals("55", token)
    }

    @Test
    fun rebuildReferencesInOrder_rewritesReferenceSequence() {
        val markdown = """
            top text
            ![a](minddump-media://2)
            middle
            ![b](minddump-media://1)
        """.trimIndent()

        val out = MarkdownMediaAdapter.rebuildReferencesInOrder(
            markdown = markdown,
            orderedTokens = listOf("1", "2"),
        )

        assertEquals(
            "top text\nmiddle\n![b](minddump-media://1)\n![a](minddump-media://2)",
            out,
        )
    }

    @Test
    fun materializeDisplayMarkdown_replacesTokenProtocolWithUri() {
        val markdown = "hello\n![a](minddump-media://temp-1)"
        val out = MarkdownMediaAdapter.materializeDisplayMarkdown(
            markdown = markdown,
            tokenToUri = mapOf("temp-1" to "content://media/external/images/media/7"),
        )
        assertEquals("hello\n![a](content://media/external/images/media/7)", out)
    }

    @Test
    fun normalizeEditorMarkdownToTokens_rewritesKnownUrisBackToTokenProtocol() {
        val markdown = "![a](content://media/external/images/media/7)"
        val out = MarkdownMediaAdapter.normalizeEditorMarkdownToTokens(
            markdown = markdown,
            uriToToken = mapOf("content://media/external/images/media/7" to "temp-1"),
        )
        assertEquals("![a](minddump-media://temp-1)", out)
    }

    @Test
    fun appendReference_blankMarkdown_insertsOnlySnippet() {
        val out = MarkdownMediaAdapter.appendReference(
            markdown = "   ",
            token = "t1",
            altText = "x",
        )
        assertEquals("![x](minddump-media://t1)", out)
    }

    @Test
    fun materializeDisplayMarkdown_unknownToken_leavesOriginalSyntax() {
        val markdown = "![a](minddump-media://missing)"
        val out = MarkdownMediaAdapter.materializeDisplayMarkdown(
            markdown = markdown,
            tokenToUri = mapOf("other" to "content://x"),
        )
        assertEquals(markdown, out)
    }

    @Test
    fun normalizeEditorMarkdownToTokens_unknownUri_unchanged() {
        val markdown = "![a](https://example.com/p.png)"
        val out = MarkdownMediaAdapter.normalizeEditorMarkdownToTokens(
            markdown = markdown,
            uriToToken = mapOf("content://known" to "1"),
        )
        assertEquals(markdown, out)
    }

    @Test
    fun rebuildReferencesInOrder_emptyOrderedTokens_clearsRefs() {
        val markdown = "t ![a](minddump-media://9)"
        val out = MarkdownMediaAdapter.rebuildReferencesInOrder(markdown, emptyList())
        assertEquals("t", out)
    }
}
