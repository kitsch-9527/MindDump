@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.minddump.feature.flashnote.ui

import android.text.Editable
import android.text.TextWatcher
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.TextViewCompat
import com.example.minddump.R
import com.example.minddump.di.RepositoryModule
import com.example.minddump.feature.capsule.ui.theme.CapsuleEditorSurfaceKind
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTokens
import com.example.minddump.feature.capsule.ui.theme.HomeStyleAlpha
import com.example.minddump.feature.capsule.ui.theme.NotepadMarkdownSyntaxColors
import com.example.minddump.feature.capsule.ui.theme.capsuleEditorSurfaceVisual
import io.noties.markwon.editor.MarkwonEditor
import io.noties.markwon.editor.MarkwonEditorTextWatcher
import java.util.concurrent.Executors

@Composable
fun MarkdownWysiwygEditor(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    mediaItems: List<FlashMediaEditorItem> = emptyList(),
    modifier: Modifier = Modifier,
    /** When true, the editor surface grows to fill remaining vertical space (e.g. tablet / unfolded fold). */
    verticalExpand: Boolean = false,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    minLines: Int = 4,
    accentColor: Color = CapsuleUiColorTokens.borderFocus(),
    /**
     * When false, [label] is shown as the [EditText] hint only (wider typing band, like a full-page note).
     */
    showSurfaceLabel: Boolean = true,
    showToolbar: Boolean = true,
    onPickImages: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER")
    onRemoveMedia: ((FlashMediaEditorItem) -> Unit)? = null,
    /**
     * When non-null, the thumbnail strip sits directly under this editor; [Surface] bottom inset
     * matches this value so the gap to attachments stays a single consistent spacing.
     */
    mediaStripOuterSpacing: Dp? = null,
    /**
     * Overlay quick-edit (pure typing): skip the tall Compose [heightIn] on the edit view so short
     * drafts do not show a blank band under the input surface. Main in-app editor should leave this false.
     */
    suppressComposeEditMinHeight: Boolean = false,
    /**
     * When non-null, enables ruled-notepad styling: borderless transparent surface, fixed line height
     * matching the paper rule spacing, and no inner vertical scroll on the [EditText] (Compose column scrolls).
     */
    notepadLineSpacing: Dp? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val notepad = notepadLineSpacing != null
    val markdownSurfaceInk = remember {
        capsuleEditorSurfaceVisual(CapsuleEditorSurfaceKind.MarkdownEditing)
    }
    val notepadLineSpacingPx =
        notepadLineSpacing?.let { with(density) { it.roundToPx() } }
    val notepadBodyTextSp = MaterialTheme.typography.bodyLarge.fontSize.let { u ->
        if (u.type == TextUnitType.Sp) u.value else 16f
    }
    val onSurfaceArgb = (
        if (notepad) {
            markdownSurfaceInk.primaryInk
        } else {
            CapsuleUiColorTokens.textPrimary()
        }
        ).toArgb()
    val onSurfaceVariantArgb = if (notepad) {
        markdownSurfaceInk.secondaryInk.toArgb()
    } else {
        CapsuleUiColorTokens.textSecondary().copy(alpha = 0.5f).toArgb()
    }
    val markwonFactory = remember {
        RepositoryModule.provideMarkwonFactory(context.applicationContext)
    }
    val editorMarkwon = remember(markwonFactory) { markwonFactory.createEditorMarkwon() }
    val markwonEditor = remember(editorMarkwon) { MarkwonEditor.create(editorMarkwon) }
    val highlightExecutor = remember {
        Executors.newSingleThreadExecutor()
    }
    val latestValue = rememberUpdatedState(value)
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val tokenHeadingArgb = NotepadMarkdownSyntaxColors.heading.toArgb()
    val tokenMarkerArgb = NotepadMarkdownSyntaxColors.marker.toArgb()
    val tokenEmphasisArgb = NotepadMarkdownSyntaxColors.emphasis.toArgb()
    val tokenQuoteArgb = NotepadMarkdownSyntaxColors.quote.toArgb()
    val tokenLinkArgb = NotepadMarkdownSyntaxColors.link.toArgb()
    val tokenCodeArgb = NotepadMarkdownSyntaxColors.code.toArgb()
    val ideTokenHighlighter = remember(
        tokenHeadingArgb,
        tokenMarkerArgb,
        tokenEmphasisArgb,
        tokenQuoteArgb,
        tokenLinkArgb,
        tokenCodeArgb,
    ) {
        MarkdownIdeTokenHighlighter(
            headingColor = tokenHeadingArgb,
            markerColor = tokenMarkerArgb,
            emphasisColor = tokenEmphasisArgb,
            quoteColor = tokenQuoteArgb,
            linkColor = tokenLinkArgb,
            codeColor = tokenCodeArgb,
        )
    }
    DisposableEffect(Unit) {
        onDispose { highlightExecutor.shutdown() }
    }
    val surfaceInnerPadding =
        if (notepad) {
            PaddingValues(
                start = 0.dp,
                top = 0.dp,
                end = 0.dp,
                bottom = mediaStripOuterSpacing ?: 0.dp,
            )
        } else if (showSurfaceLabel) {
            PaddingValues(12.dp)
        } else if (mediaStripOuterSpacing != null) {
            PaddingValues(
                start = 16.dp,
                top = 12.dp,
                end = 16.dp,
                bottom = mediaStripOuterSpacing,
            )
        } else {
            PaddingValues(horizontal = 16.dp, vertical = 12.dp)
        }
    val editMinHeightLines = 26
    /** Large Compose min-height forces empty space below short notes; omit for thumbnail strip or overlay quick-edit. */
    val applyComposeEditMinHeight =
        mediaStripOuterSpacing == null && !suppressComposeEditMinHeight
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (verticalExpand) Modifier.fillMaxHeight() else Modifier),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showToolbar) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CapsuleUiColorTokens.surfaceInput(),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                MarkdownEditToolbarRow(
                    enabled = enabled,
                    editTextProvider = { MarkdownEditTextHolder.current },
                    onPickImages = onPickImages,
                )
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (verticalExpand) Modifier.weight(1f) else Modifier)
                .heightIn(min = CapsuleUiTokens.Size.CapsuleMinHeight),
            shape = if (notepad) RectangleShape else CapsuleUiTokens.Shape.Panel,
            border = if (notepad) {
                null
            } else {
                BorderStroke(
                    width = 1.dp,
                    color = if (isError) {
                        CapsuleUiColorTokens.State.Error
                    } else {
                        accentColor.copy(alpha = HomeStyleAlpha.borderOnAccent)
                    },
                )
            },
            color = if (notepad) Color.Transparent else CapsuleUiColorTokens.surfaceInput(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (verticalExpand) Modifier.fillMaxSize() else Modifier)
                    .padding(surfaceInnerPadding),
                verticalArrangement = Arrangement.spacedBy(if (showSurfaceLabel) 8.dp else 0.dp),
            ) {
                if (showSurfaceLabel) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isError) {
                            CapsuleUiColorTokens.State.Error
                        } else {
                            CapsuleUiColorTokens.textSecondary()
                        },
                    )
                }
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (verticalExpand) Modifier.weight(1f) else Modifier)
                        .then(
                            if (applyComposeEditMinHeight) {
                                Modifier.heightIn(min = (editMinHeightLines * minLines).dp)
                            } else {
                                Modifier
                            },
                        )
                        .testTag("capsule_markdown_edit_text"),
                    factory = { ctx ->
                        EditText(ctx).apply {
                            MarkdownEditTextHolder.current = this
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setTextColor(onSurfaceArgb)
                            setHintTextColor(onSurfaceVariantArgb)
                            hint = if (showSurfaceLabel) "" else label
                            if (notepadLineSpacingPx != null) {
                                setTextSize(
                                    TypedValue.COMPLEX_UNIT_SP,
                                    notepadBodyTextSp,
                                )
                                TextViewCompat.setLineHeight(this, notepadLineSpacingPx)
                                setLineSpacing(0f, 1f)
                            } else {
                                setLineSpacing(0f, 1.22f)
                            }
                            setPadding(0, 0, 0, 0)
                            gravity = Gravity.TOP or Gravity.START
                            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                            setMinLines(minLines)
                            maxLines = Int.MAX_VALUE
                            isVerticalScrollBarEnabled = notepadLineSpacingPx == null
                            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
                            addTextChangedListener(
                                MarkwonEditorTextWatcher.withPreRender(
                                    markwonEditor,
                                    highlightExecutor,
                                    this,
                                ),
                            )
                            addTextChangedListener(
                                object : TextWatcher {
                                    override fun beforeTextChanged(
                                        s: CharSequence?,
                                        start: Int,
                                        count: Int,
                                        after: Int,
                                    ) = Unit

                                    override fun onTextChanged(
                                        s: CharSequence?,
                                        start: Int,
                                        before: Int,
                                        count: Int,
                                    ) = Unit

                                    override fun afterTextChanged(s: Editable?) {
                                        val editable = s ?: return
                                        ideTokenHighlighter.scheduleHighlight(
                                            editText = this@apply,
                                            editable = editable,
                                            executor = highlightExecutor,
                                        )
                                    }
                                },
                            )
                            addTextChangedListener(
                                object : TextWatcher {
                                    override fun beforeTextChanged(
                                        s: CharSequence?,
                                        start: Int,
                                        count: Int,
                                        after: Int,
                                    ) = Unit

                                    override fun onTextChanged(
                                        s: CharSequence?,
                                        start: Int,
                                        before: Int,
                                        count: Int,
                                    ) = Unit

                                    override fun afterTextChanged(s: Editable?) {
                                        val t = s?.toString() ?: return
                                        if (t != latestValue.value) {
                                            latestOnValueChange.value(t)
                                        }
                                    }
                                },
                            )
                            setText(value)
                            markwonEditor.process(text)
                            ideTokenHighlighter.scheduleHighlight(this, text, highlightExecutor)
                        }
                    },
                    update = { et ->
                        MarkdownEditTextHolder.current = et
                        et.isEnabled = enabled
                        et.setTextColor(onSurfaceArgb)
                        et.setHintTextColor(onSurfaceVariantArgb)
                        et.hint = if (showSurfaceLabel) "" else label
                        if (notepadLineSpacingPx != null) {
                            et.setTextSize(
                                TypedValue.COMPLEX_UNIT_SP,
                                notepadBodyTextSp,
                            )
                            TextViewCompat.setLineHeight(et, notepadLineSpacingPx)
                            et.setLineSpacing(0f, 1f)
                            et.isVerticalScrollBarEnabled = false
                        } else {
                            et.setLineSpacing(0f, 1.22f)
                            et.isVerticalScrollBarEnabled = true
                        }
                        val cur = et.text?.toString() ?: ""
                        if (value != cur) {
                            val oldCursor = et.selectionStart.coerceAtLeast(0)
                            et.setText(value)
                            et.setSelection(oldCursor.coerceAtMost(et.text.length))
                            markwonEditor.process(et.text)
                            ideTokenHighlighter.scheduleHighlight(
                                editText = et,
                                editable = et.text,
                                executor = highlightExecutor,
                            )
                        }
                    },
                )
                supportingText?.invoke()
            }
        }
    }
}

/** Holds the active [EditText] for toolbar actions within this composition subtree. */
private object MarkdownEditTextHolder {
    var current: EditText? = null
}

@Composable
fun MarkdownEditToolbar(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onPickImages: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CapsuleUiColorTokens.surfaceInput(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        MarkdownEditToolbarRow(
            enabled = enabled,
            editTextProvider = { MarkdownEditTextHolder.current },
            onPickImages = onPickImages,
        )
    }
}

@Composable
private fun MarkdownEditToolbarRow(
    enabled: Boolean,
    editTextProvider: () -> EditText?,
    onPickImages: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        val act: (EditText.() -> Unit) -> Unit = { block ->
            val et = editTextProvider()
            if (enabled && et != null) {
                et.block()
            }
        }
        MarkdownToolbarIconButton(
            onClick = { act { wrapSelectionOrInsert("**", "**") } },
            enabled = enabled,
            imageVector = Icons.Filled.FormatBold,
            contentDescription = stringResource(R.string.markdown_toolbar_bold_cd),
        )
        MarkdownToolbarIconButton(
            onClick = { act { wrapSelectionOrInsert("*", "*") } },
            enabled = enabled,
            imageVector = Icons.Filled.FormatItalic,
            contentDescription = stringResource(R.string.markdown_toolbar_italic_cd),
        )
        MarkdownToolbarIconButton(
            onClick = { act { insertAtLineStart("> ") } },
            enabled = enabled,
            imageVector = Icons.Filled.FormatQuote,
            contentDescription = stringResource(R.string.markdown_toolbar_quote_cd),
        )
        MarkdownToolbarIconButton(
            onClick = { act { insertAtLineStart("- ") } },
            enabled = enabled,
            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
            contentDescription = stringResource(R.string.markdown_toolbar_ul_cd),
        )
        MarkdownToolbarIconButton(
            onClick = { act { insertAtLineStart("1. ") } },
            enabled = enabled,
            imageVector = Icons.Filled.FormatListNumbered,
            contentDescription = stringResource(R.string.markdown_toolbar_ol_cd),
        )
        MarkdownToolbarIconButton(
            onClick = { act { wrapSelectionOrInsert("`", "`") } },
            enabled = enabled,
            imageVector = Icons.Filled.Code,
            contentDescription = stringResource(R.string.markdown_toolbar_code_block_cd),
        )
        MarkdownToolbarIconButton(
            onClick = { act { insertAtLineStart("## ") } },
            enabled = enabled,
            imageVector = Icons.Filled.Title,
            contentDescription = stringResource(R.string.markdown_toolbar_heading_cd),
        )
        if (onPickImages != null) {
            MarkdownToolbarIconButton(
                onClick = { if (enabled) onPickImages() },
                enabled = enabled,
                imageVector = Icons.Filled.AddPhotoAlternate,
                contentDescription = stringResource(R.string.markdown_toolbar_add_image_cd),
            )
        }
    }
}

@Composable
private fun MarkdownToolbarIconButton(
    onClick: () -> Unit,
    enabled: Boolean,
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .widthIn(min = CapsuleUiTokens.Size.TouchMin)
            .size(CapsuleUiTokens.Size.TouchMin),
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = CapsuleUiColorTokens.textSecondary(),
        )
    }
}

private fun EditText.currentLineRange(): IntRange {
    val pos = selectionStart.coerceIn(0, text.length)
    val t = text
    var start = pos
    while (start > 0 && t[start - 1] != '\n') start--
    var end = pos
    while (end < t.length && t[end] != '\n') end++
    return start until end
}

private fun EditText.insertAtLineStart(prefix: String) {
    val range = currentLineRange()
    text.insert(range.first, prefix)
    setSelection((selectionStart + prefix.length).coerceAtMost(text.length))
}

private fun EditText.wrapSelectionOrInsert(open: String, close: String) {
    val start = selectionStart.coerceAtLeast(0)
    val end = selectionEnd.coerceAtLeast(0)
    val lo = kotlin.math.min(start, end)
    val hi = kotlin.math.max(start, end)
    if (lo != hi) {
        text.insert(hi, close)
        text.insert(lo, open)
        setSelection(lo + open.length + (hi - lo))
    } else {
        text.insert(lo, "$open$close")
        setSelection(lo + open.length)
    }
}
