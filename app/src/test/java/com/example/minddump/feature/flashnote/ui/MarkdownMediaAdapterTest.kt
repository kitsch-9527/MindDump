package com.example.minddump.feature.flashnote.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkdownMediaAdapterTest {

    @Test
    fun relativeAttachmentPathFromStoredUri_extractsPathAfterAttachments() {
        val rel = MarkdownMediaAdapter.relativeAttachmentPathFromStoredUri(
            "file:///data/user/0/pkgs/files/attachments/2026/04/abc.jpg",
        )
        assertEquals("attachments/2026/04/abc.jpg", rel)
    }

    @Test
    fun relativeAttachmentPathFromStoredUri_nonFile_returnsNull() {
        assertNull(
            MarkdownMediaAdapter.relativeAttachmentPathFromStoredUri(
                "content://media/external/attachments/2026/04/abc.jpg",
            ),
        )
    }

    @Test
    fun appendReference_appendsWikilinkWithNewline() {
        val markdown = "line 1\nline 2\n"
        val out = MarkdownMediaAdapter.appendReference(
            markdown = markdown,
            token = "attachments/2026/04/abc123.jpg",
            altText = "shot",
        )
        assertEquals("line 1\nline 2\n![[attachments/2026/04/abc123.jpg]]", out)
    }

    @Test
    fun appendReference_legacyId_usesMinddumpUri() {
        val out = MarkdownMediaAdapter.appendReference(
            markdown = "",
            token = "99",
            altText = "x",
        )
        assertEquals("![x](minddump-media://99)", out)
    }

    @Test
    fun removeReferencesByToken_removesWikilinkAndLegacy() {
        val md1 = "a\n![[attachments/2026/04/x.png]]\nb"
        assertEquals("a\nb", MarkdownMediaAdapter.removeReferencesByToken(md1, "attachments/2026/04/x.png"))
        val md2 = "a\n![a](minddump-media://99)\nb"
        assertEquals("a\nb", MarkdownMediaAdapter.removeReferencesByToken(md2, "99"))
    }

    @Test
    fun clearAllReferences_keepsNormalMarkdown() {
        val markdown = """
            # title
            ![[attachments/2026/04/x.jpg]]
            - item
            ![img](minddump-media://9)
        """.trimIndent()
        val out = MarkdownMediaAdapter.clearAllReferences(markdown)
        assertEquals("# title\n- item", out)
    }

    @Test
    fun parseRefs_extractsWikilinkAndLegacy() {
        val markdown = "x ![[attachments/p/a.jpg]] y ![h](minddump-media://5) z"
        val refs = MarkdownMediaAdapter.parseRefs(markdown)
        assertEquals(2, refs.size)
        assertEquals("attachments/p/a.jpg", refs[0].token)
        assertEquals("5", refs[1].token)
    }

    @Test
    fun orderedDistinctTokens_preservesReferenceOrder() {
        val markdown = """
            ![[attachments/b]]
            text
            ![a](minddump-media://1)
            ![c](minddump-media://1)
        """.trimIndent()
        val tokens = MarkdownMediaAdapter.orderedDistinctTokens(markdown)
        assertEquals(listOf("attachments/b", "1"), tokens)
    }

    @Test
    fun materializeDisplayMarkdown_replacesWikilinkWithFileUri() {
        val path = "attachments/2026/04/x.jpg"
        val out = MarkdownMediaAdapter.materializeDisplayMarkdown(
            markdown = "hello\n![[$path]]",
            tokenToUri = mapOf(path to "file:///app/files/attachments/2026/04/x.jpg"),
        )
        assertEquals("hello\n![image](file:///app/files/attachments/2026/04/x.jpg)", out)
    }

    @Test
    fun materializeDisplayMarkdown_replacesLegacyMinddump() {
        val out = MarkdownMediaAdapter.materializeDisplayMarkdown(
            markdown = "![c](minddump-media://1)",
            tokenToUri = mapOf("1" to "file:///f/1.png"),
        )
        assertEquals("![c](file:///f/1.png)", out)
    }

    @Test
    fun normalizeEditorMarkdownToTokens_rewritesUrisToWikilink() {
        val p = "attachments/2026/04/a.png"
        val u = "file:///data/attachments/2026/04/a.png"
        val out = MarkdownMediaAdapter.normalizeEditorMarkdownToTokens(
            markdown = "![q]($u)",
            uriToToken = mapOf(u to p),
        )
        assertEquals("![[$p]]", out)
    }

    @Test
    fun normalizeEditorMarkdownToTokens_rewritesAngleWrappedUrisToWikilink() {
        val p = "attachments/2026/04/a.png"
        val u = "file:///data/attachments/2026/04/a.png"
        val out = MarkdownMediaAdapter.normalizeEditorMarkdownToTokens(
            markdown = "![q](<$u>)",
            uriToToken = mapOf(u to p),
        )
        assertEquals("![[$p]]", out)
    }

    @Test
    fun normalizeEditorMarkdownToTokens_idUriBackToMinddump() {
        val u = "file:///media/1.png"
        val out = MarkdownMediaAdapter.normalizeEditorMarkdownToTokens(
            markdown = "![a]($u)",
            uriToToken = mapOf(u to "3"),
        )
        assertEquals("![a](minddump-media://3)", out)
    }

    @Test
    fun rebuildReferencesInOrder_rewritesReferenceSequence() {
        val markdown = """
            top
            ![[attachments/2]]
            mid
            ![a](minddump-media://1)
        """.trimIndent()

        val out = MarkdownMediaAdapter.rebuildReferencesInOrder(
            markdown = markdown,
            orderedTokens = listOf("1", "attachments/2"),
        )

        assertEquals(
            "top\nmid\n![a](minddump-media://1)\n![[attachments/2]]",
            out,
        )
    }

    @Test
    fun appendReference_blankMarkdown_insertsWikilink() {
        val out = MarkdownMediaAdapter.appendReference(
            markdown = "   ",
            token = "attachments/2026/01/z.webp",
            altText = "x",
        )
        assertEquals("![[attachments/2026/01/z.webp]]", out)
    }

    @Test
    fun materializeDisplayMarkdown_unknownToken_leavesWikilink() {
        val md = "![[attachments/missing.png]]"
        val out = MarkdownMediaAdapter.materializeDisplayMarkdown(
            markdown = md,
            tokenToUri = mapOf("other" to "file:///x"),
        )
        assertEquals(md, out)
    }

    @Test
    fun normalizeEditorMarkdownToTokens_unknownUri_unchanged() {
        val markdown = "![a](https://example.com/p.png)"
        val out = MarkdownMediaAdapter.normalizeEditorMarkdownToTokens(
            markdown = markdown,
            uriToToken = mapOf("file://known" to "attachments/x"),
        )
        assertEquals(markdown, out)
    }

    @Test
    fun rebuildReferencesInOrder_emptyOrderedTokens_clearsRefs() {
        val markdown = "t ![[attachments/9]]"
        val out = MarkdownMediaAdapter.rebuildReferencesInOrder(markdown, emptyList())
        assertEquals("t", out)
    }
}
