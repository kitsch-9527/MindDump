package com.example.minddump.feature.flashnote.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashNoteMediaUriValidationTest {

    @Test
    fun blank_not_plausible() {
        assertFalse(isPlausibleFlashMediaUri(""))
        assertFalse(isPlausibleFlashMediaUri("   "))
    }

    @Test
    fun content_and_file_schemes_plausible() {
        assertTrue(isPlausibleFlashMediaUri("content://media/external/images/media/42"))
        assertTrue(isPlausibleFlashMediaUri("file:///data/user/0/com.example/cache/pic.jpg"))
        assertTrue(isPlausibleFlashMediaUri("https://example.com/a.png"))
    }

    @Test
    fun path_without_scheme_not_plausible() {
        assertFalse(isPlausibleFlashMediaUri("/data/local/tmp/x.jpg"))
    }

    @Test
    fun minddump_media_scheme_plausible() {
        assertTrue(isPlausibleFlashMediaUri("minddump-media://42"))
    }

    @Test
    fun data_scheme_plausible() {
        assertTrue(isPlausibleFlashMediaUri("data:image/png;base64,AAAA"))
    }

    @Test
    fun https_uri_with_query_plausible() {
        assertTrue(isPlausibleFlashMediaUri("https://example.com/a.png?w=1&h=2#frag"))
    }
}
