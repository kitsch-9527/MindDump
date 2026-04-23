package com.example.minddump.feature.flashnote.ui

import android.text.method.LinkMovementMethod
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashNotePreviewModeComposeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun previewMode_materializesTokenImageReferenceBeforeRender() {
        val context = composeRule.activity
        val mediaUri = "android.resource://${context.packageName}/${R.drawable.ic_launcher_foreground}"
        val tokenMarkdown = "正文\n![图片1](minddump-media://temp-1)\n结尾"
        composeRule.setContent {
            MaterialTheme {
                CapsuleNoteEditorLayout(
                    draft = tokenMarkdown,
                    onDraftChange = {},
                    noteMediaItems = listOf(
                        FlashMediaEditorItem(
                            id = null,
                            tempRef = "temp-1",
                            uri = mediaUri,
                            mimeType = "image/png",
                            sortOrder = 0,
                            isPersisted = false,
                            altText = "图片1",
                        ),
                    ),
                    isSaving = false,
                    errorMessage = null,
                    editorMode = ContentModeValues.NOTE,
                    isNoteMarkdownPreview = true,
                )
            }
        }
        composeRule.waitForIdle()

        var previewText: String? = null
        composeRule.runOnIdle {
            previewText = findPreviewTextView(composeRule.activity.window.decorView)?.text?.toString()
        }

        assertNotNull("Preview TextView should exist in preview mode", previewText)
        assertFalse(
            "Preview markdown should not keep token protocol",
            previewText!!.contains("minddump-media://temp-1"),
        )
        assertFalse(
            "Preview should not render the original markdown image literal",
            previewText!!.contains("![图片1](minddump-media://temp-1)"),
        )
    }

    private fun findPreviewTextView(root: View): TextView? {
        if (root is TextView && root.movementMethod is LinkMovementMethod) {
            return root
        }
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                val found = findPreviewTextView(root.getChildAt(index))
                if (found != null) {
                    return found
                }
            }
        }
        return null
    }
}
