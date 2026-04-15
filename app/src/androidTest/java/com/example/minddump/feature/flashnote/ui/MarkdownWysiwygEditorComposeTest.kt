package com.example.minddump.feature.flashnote.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.minddump.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownWysiwygEditorComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun markdownToolbarButtons_renderInEditor() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val boldCd = context.getString(R.string.markdown_toolbar_bold_cd)
        val italicCd = context.getString(R.string.markdown_toolbar_italic_cd)
        val quoteCd = context.getString(R.string.markdown_toolbar_quote_cd)
        val ulCd = context.getString(R.string.markdown_toolbar_ul_cd)
        val olCd = context.getString(R.string.markdown_toolbar_ol_cd)
        val codeCd = context.getString(R.string.markdown_toolbar_code_block_cd)
        val headingCd = context.getString(R.string.markdown_toolbar_heading_cd)
        composeRule.setContent {
            MarkdownWysiwygEditor(
                value = "hello",
                onValueChange = {},
                surfaceMode = FlashNoteMarkdownSurfaceMode.EDIT,
                onSurfaceModeChange = {},
                label = "note",
            )
        }

        composeRule.onNodeWithContentDescription(boldCd).performClick()
        composeRule.onNodeWithContentDescription(italicCd).performClick()
        composeRule.onNodeWithContentDescription(quoteCd).performClick()
        composeRule.onNodeWithContentDescription(ulCd).performClick()
        composeRule.onNodeWithContentDescription(olCd).performClick()
        composeRule.onNodeWithContentDescription(codeCd).performClick()
        composeRule.onNodeWithContentDescription(headingCd).performClick()
    }

    @Test
    fun markdownToolbar_addImageButton_visibleWhenOnPickImagesProvided() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val imageCd = context.getString(R.string.markdown_toolbar_add_image_cd)
        var clicks = 0
        composeRule.setContent {
            MarkdownWysiwygEditor(
                value = "hello",
                onValueChange = {},
                surfaceMode = FlashNoteMarkdownSurfaceMode.EDIT,
                onSurfaceModeChange = {},
                label = "note",
                onPickImages = { clicks++ },
            )
        }
        composeRule.onNodeWithContentDescription(imageCd).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(imageCd).performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test
    fun editMode_switchToPreview_showsPreviewSurface() {
        composeRule.setContent {
            var surface by remember { mutableStateOf(FlashNoteMarkdownSurfaceMode.EDIT) }
            MarkdownWysiwygEditor(
                value = "# Title\nbody",
                onValueChange = {},
                surfaceMode = surface,
                onSurfaceModeChange = { surface = it },
                label = "note",
            )
        }
        composeRule.onNodeWithTag("flash_note_markdown_switch_preview").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("flash_note_markdown_preview_text").assertIsDisplayed()
    }

    @Test
    fun previewMode_continueEdit_showsEditSurface() {
        composeRule.setContent {
            var surface by remember { mutableStateOf(FlashNoteMarkdownSurfaceMode.PREVIEW) }
            MarkdownWysiwygEditor(
                value = "keep me",
                onValueChange = {},
                surfaceMode = surface,
                onSurfaceModeChange = { surface = it },
                label = "note",
            )
        }
        composeRule.onNodeWithTag("flash_note_markdown_continue_edit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("flash_note_markdown_edit_text").assertIsDisplayed()
    }

    @Test
    fun quoteToolbarButton_click_isHandled() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val quoteCd = context.getString(R.string.markdown_toolbar_quote_cd)
        var draft by mutableStateOf("hello")
        composeRule.setContent {
            MarkdownWysiwygEditor(
                value = draft,
                onValueChange = { draft = it },
                surfaceMode = FlashNoteMarkdownSurfaceMode.EDIT,
                onSurfaceModeChange = {},
                label = "note",
            )
        }

        composeRule.onNodeWithContentDescription(quoteCd).performClick()
        composeRule.waitForIdle()
    }
}
