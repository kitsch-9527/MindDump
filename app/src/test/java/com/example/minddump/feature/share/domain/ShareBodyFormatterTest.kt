package com.example.minddump.feature.share.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareBodyFormatterTest {

    @Test
    fun imageOnly_usesPlaceholder() {
        val out = ShareBodyFormatter.formatBody(
            subject = null,
            text = null,
            imageCount = 1,
            imageOnlyPlaceholder = "分享的图片",
        )
        assertEquals("分享的图片", out)
    }

    @Test
    fun standaloneUrl_becomesMarkdownLink() {
        val out = ShareBodyFormatter.formatBody(
            subject = null,
            text = "https://example.com/path",
            imageCount = 0,
            imageOnlyPlaceholder = "分享的图片",
        )
        assertEquals("[example.com](https://example.com/path)", out)
    }

    @Test
    fun standaloneUrl_withSubject_usesSubjectAsTitle() {
        val out = ShareBodyFormatter.formatBody(
            subject = "Read this",
            text = "https://example.com/",
            imageCount = 0,
            imageOnlyPlaceholder = "分享的图片",
        )
        assertEquals("[Read this](https://example.com/)", out)
    }

    @Test
    fun proseWithUrl_keepsPlainText() {
        val text = "See https://a.com for more"
        val out = ShareBodyFormatter.formatBody(
            subject = null,
            text = text,
            imageCount = 0,
            imageOnlyPlaceholder = "分享的图片",
        )
        assertEquals(text, out)
    }

    @Test
    fun findHttpUrls_findsMultiple() {
        val urls = ShareBodyFormatter.findHttpUrls("a https://x.com b http://y.org/z")
        assertEquals(listOf("https://x.com", "http://y.org/z"), urls)
    }

    @Test
    fun subjectAndText_combined() {
        val out = ShareBodyFormatter.formatBody(
            subject = "Title",
            text = "Body line",
            imageCount = 0,
            imageOnlyPlaceholder = "分享的图片",
        )
        assertTrue(out.contains("Title"))
        assertTrue(out.contains("Body line"))
    }
}
