package com.example.minddump.feature.flashnote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.ui.components.CapsuleColorPickerRow
import com.example.minddump.feature.capsule.ui.components.CapsuleRecordButton
import com.example.minddump.feature.capsule.ui.components.CapsuleRecordButtonState
import com.example.minddump.feature.capsule.ui.components.CapsuleCard
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTextStyleTokens
import com.example.minddump.feature.capsule.ui.theme.HomeStylePalette
import com.example.minddump.feature.capture.ui.CapsuleQuickInputUi
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.ReminderStatusValues
import com.example.minddump.feature.capsule.ui.ReminderListUi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Gap between the Markdown input surface and the attachment strip; mirrored as the card bottom inset. */
private val FlashNoteEditorMediaStripSpacing = 4.dp

/** Ruled “notebook paper” metrics for in-app note editing ([MarkdownWysiwygEditor] line height must match [lineSpacing]). */
private data class NotePaperMetrics(
    /** Warm cream sheet — [HomeStylePalette] / 主页纸面语义. */
    val paperBackground: Color = HomeStylePalette.paper,
    val horizontalLineColor: Color = HomeStylePalette.divider,
    val gutterLineColor: Color = HomeStylePalette.structuralAccent.copy(alpha = 0.18f),
    val leftStripColor: Color = HomeStylePalette.paper,
    val leftStripWidth: Dp = 24.dp,
    val lineSpacing: Dp = 40.dp,
    val lineThickness: Dp = 1.dp,
    /** Vertical rule from the left edge of the paper [Box]. */
    val gutterLineFromStart: Dp = 22.dp,
    /** Content inset from the left edge of the paper [Box] (text starts to the right of the gutter). */
    val contentPaddingStart: Dp = 36.dp,
    val contentPaddingTop: Dp = 10.dp,
    val contentPaddingEnd: Dp = 14.dp,
    val contentPaddingBottom: Dp = 10.dp,
)

private val InAppNotePaperMetrics = NotePaperMetrics()

@Composable
private fun NotePaperContainer(
    metrics: NotePaperMetrics,
    modifier: Modifier = Modifier.fillMaxWidth(),
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val lineSpacingPx = with(density) { metrics.lineSpacing.toPx() }
    val lineThicknessPx = with(density) { metrics.lineThickness.toPx().coerceAtLeast(1f) }
    val gutterLineX = with(density) { metrics.gutterLineFromStart.toPx() }
    val leftStripWidthPx = with(density) { metrics.leftStripWidth.toPx() }
    Box(modifier = modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(metrics.paperBackground)
                    drawRect(
                        color = metrics.leftStripColor,
                        topLeft = Offset.Zero,
                        size = Size(leftStripWidthPx, size.height),
                    )
                    drawLine(
                        color = metrics.gutterLineColor,
                        start = Offset(gutterLineX, 0f),
                        end = Offset(gutterLineX, size.height),
                        strokeWidth = lineThicknessPx,
                    )
                    var y = lineSpacingPx - lineThicknessPx
                    while (y < size.height) {
                        drawLine(
                            color = metrics.horizontalLineColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = lineThicknessPx,
                        )
                        y += lineSpacingPx
                    }
                },
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = metrics.contentPaddingStart,
                    top = metrics.contentPaddingTop,
                    end = metrics.contentPaddingEnd,
                    bottom = metrics.contentPaddingBottom,
                ),
        ) {
            content()
        }
    }
}

@Composable
private fun FlashNoteNoteMarkdownEditor(
    note: String,
    onNoteChange: (String) -> Unit,
    showInlineMarkdownToolbar: Boolean,
    capsuleQuickInput: CapsuleQuickInputUi?,
    noteMediaItems: List<FlashMediaEditorItem>,
    onRemoveMedia: (FlashMediaEditorItem) -> Unit,
    mediaStripSpacing: Dp?,
    isOverlay: Boolean,
    pureEditMode: Boolean,
    noteMarkdownModifier: Modifier,
    isSaving: Boolean,
    inputMinLines: Int,
    accent: Color?,
    isError: Boolean,
    supporting: (@Composable () -> Unit)?,
    notepadLineSpacing: Dp? = null,
    markdownPreview: Boolean = false,
) {
    val tokenToUri = remember(noteMediaItems) {
        buildMap {
            noteMediaItems.forEach { item ->
                val token = item.tempRef?.takeIf { it.isNotBlank() } ?: item.id?.toString() ?: return@forEach
                val uri = item.uri.trim()
                if (uri.isNotEmpty()) {
                    put(token, uri)
                }
            }
        }
    }
    val uriToToken = remember(noteMediaItems) {
        buildMap {
            noteMediaItems.forEach { item ->
                val token = item.tempRef?.takeIf { it.isNotBlank() } ?: item.id?.toString() ?: return@forEach
                val uri = item.uri.trim()
                if (uri.isNotEmpty()) {
                    put(uri, token)
                }
            }
        }
    }
    val displayMarkdown = remember(note, tokenToUri) {
        MarkdownMediaAdapter.materializeDisplayMarkdown(
            markdown = note,
            tokenToUri = tokenToUri,
        )
    }
    if (markdownPreview) {
        Column(modifier = noteMarkdownModifier) {
            MarkdownReadOnlyPreview(
                markdown = displayMarkdown,
                placeholder = stringResource(R.string.capsule_input_label),
                modifier = Modifier.fillMaxWidth(),
                notepadLineSpacing = notepadLineSpacing,
            )
            supporting?.invoke()
        }
    } else {
        MarkdownWysiwygEditor(
            value = displayMarkdown,
            onValueChange = { editedDisplayMarkdown ->
                onNoteChange(
                    MarkdownMediaAdapter.normalizeEditorMarkdownToTokens(
                        markdown = editedDisplayMarkdown,
                        uriToToken = uriToToken,
                    ),
                )
            },
            label = stringResource(R.string.capsule_input_label),
            mediaItems = noteMediaItems,
            verticalExpand = false,
            showSurfaceLabel = false,
            showToolbar = showInlineMarkdownToolbar,
            onPickImages = capsuleQuickInput?.run {
                onPickImages?.takeIf { selectedType != CapsuleTypeValues.ORANGE }
            },
            onRemoveMedia = onRemoveMedia,
            mediaStripOuterSpacing = mediaStripSpacing,
            suppressComposeEditMinHeight = isOverlay && pureEditMode,
            modifier = noteMarkdownModifier,
            enabled = !isSaving,
            minLines = inputMinLines,
            accentColor = accent ?: CapsuleUiColorTokens.borderFocus(),
            isError = isError,
            supportingText = supporting,
            notepadLineSpacing = notepadLineSpacing,
        )
    }
}

/**
 * Shared note capture / editor layout for overlay and in-app routes.
 * In-app routes use [com.example.minddump.feature.editor.ui.EditorScreen] for both new notes and edits.
 */
@Composable
fun CapsuleNoteEditorLayout(
    draft: String,
    onDraftChange: (String) -> Unit,
    todoRows: List<FlashTodoEditorRow> = emptyList(),
    onTodoRowTextChange: (Long, String) -> Unit = { _, _ -> },
    onTodoRowToggle: (Long) -> Unit = {},
    onAddTodoRow: () -> Unit = {},
    noteMediaItems: List<FlashMediaEditorItem> = emptyList(),
    onRemoveMedia: (FlashMediaEditorItem) -> Unit = {},
    onMoveMediaUp: (FlashMediaEditorItem) -> Unit = {},
    onMoveMediaDown: (FlashMediaEditorItem) -> Unit = {},
    isSaving: Boolean,
    errorMessage: String?,
    isOverlay: Boolean = false,
    /** When true (overlay only), hides voice UI and title for distraction-free typing. */
    pureEditMode: Boolean = false,
    onPureEditModeChange: ((Boolean) -> Unit)? = null,
    /** When true (overlay only), hides the bottom Markdown formatting toolbar (e.g. volume-key quick capture). */
    suppressMarkdownToolbar: Boolean = false,
    /** Overlay only: keep card/content compact instead of stretching to full-height (used by volume-key trigger). */
    compactOverlayLayout: Boolean = false,
    /**
     * Overlay only: invoked when the user taps the translucent area outside the card (placed behind the card).
     * Typical use: [android.app.Activity.finish] so [FlashNoteOverlayActivity.onStop] runs overlay flush.
     */
    onOverlayOutsideTap: (() -> Unit)? = null,
    /** Mirrors quick capture content mode; orange maps to todo in the ViewModel. */
    editorMode: String = ContentModeValues.NOTE,
    capsuleQuickInput: CapsuleQuickInputUi? = null,
    reminders: List<ReminderListUi> = emptyList(),
    voiceWaveform: FloatArray = FloatArray(0),
    /** Envelope decoded from the saved capsule WAV, if any (edit screen). */
    voiceRecordingFileWaveform: FloatArray = FloatArray(0),
    voiceRecordingPlaybackPath: String? = null,
    showVoiceWaveformStrip: Boolean = false,
    requiresNoteToTodoMediaConfirm: Boolean = false,
    onConfirmNoteToTodoWithMedia: () -> Unit = {},
    onDismissNoteToTodoMediaConfirm: () -> Unit = {},
    /** Full-width chrome above the padded editor body (in-app only). */
    inAppLeadingChrome: (@Composable () -> Unit)? = null,
    hideCapsuleQuickInputRow: Boolean = false,
    /** In-app note body: when true, show rendered Markdown preview instead of the editor surface. */
    isNoteMarkdownPreview: Boolean = false,
) {
    val configuration = LocalConfiguration.current
    val overlayMarkdownMaxHeight = remember(configuration.screenHeightDp) {
        (configuration.screenHeightDp * 0.5f).roundToInt().coerceIn(320, 680).dp
    }
    val overlayMarkdownMinHeight = remember(configuration.screenHeightDp) {
        if (configuration.screenHeightDp >= 720) 196.dp else 160.dp
    }
    val canShowMarkdownToolbar =
        !suppressMarkdownToolbar &&
            editorMode != ContentModeValues.TODO
    val toolbarPickImages = capsuleQuickInput?.run {
        onPickImages?.takeIf { selectedType != CapsuleTypeValues.ORANGE }
    }
    val qi = capsuleQuickInput
    val voiceSamples: FloatArray? =
        if (qi != null && showVoiceWaveformStrip && (!isOverlay || !pureEditMode)) {
            when {
                qi.isVoiceListening -> voiceWaveform
                voiceRecordingFileWaveform.isNotEmpty() -> voiceRecordingFileWaveform
                else -> null
            }
        } else {
            null
        }
    val voiceStripListening = qi?.isVoiceListening == true
    val voiceBarColor =
        qi?.selectedType?.let { capsuleTypeColor(it) } ?: CapsuleUiColorTokens.borderFocus()
    val density = LocalDensity.current
    val keyboardVisible = WindowInsets.ime.getBottom(density) > 0
    /** Formatting actions need a focused editor; keep the bar tied to IME visibility like the system keyboard strip. */
    val showBottomMarkdownToolbar =
        canShowMarkdownToolbar && keyboardVisible && !isNoteMarkdownPreview
    /** Waveform stays at the physical bottom; when the IME is open it would sit under the keyboard — hide it. */
    val voiceSamplesForChrome = voiceSamples?.takeUnless { keyboardVisible }
    if (!isOverlay) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                    ),
                ),
            color = InAppNotePaperMetrics.paperBackground,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
            ) {
                inAppLeadingChrome?.invoke()
                FlashNoteContent(
                    note = draft,
                    onNoteChange = onDraftChange,
                    todoRows = todoRows,
                    onTodoRowTextChange = onTodoRowTextChange,
                    onTodoRowToggle = onTodoRowToggle,
                    onAddTodoRow = onAddTodoRow,
                    noteMediaItems = noteMediaItems,
                    onRemoveMedia = onRemoveMedia,
                    onMoveMediaUp = onMoveMediaUp,
                    onMoveMediaDown = onMoveMediaDown,
                    isSaving = isSaving,
                    errorMessage = errorMessage,
                    editorMode = editorMode,
                    isOverlay = isOverlay,
                    pureEditMode = pureEditMode,
                    onPureEditModeChange = onPureEditModeChange,
                    capsuleQuickInput = capsuleQuickInput,
                    reminders = reminders,
                    hideCapsuleQuickInputRow = hideCapsuleQuickInputRow,
                    isNoteMarkdownPreview = isNoteMarkdownPreview,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    textFieldExpandsInColumn = true,
                    showInlineMarkdownToolbar = false,
                )
                FlashNoteBottomEditingChrome(
                    markdownToolbarVisible = showBottomMarkdownToolbar,
                    markdownToolbarEnabled = !isSaving,
                    onPickImages = toolbarPickImages,
                    horizontalPadding = 16.dp,
                    voiceSamples = voiceSamplesForChrome,
                    voiceListening = voiceStripListening,
                    voicePlaybackPath = voiceRecordingPlaybackPath,
                    voiceBarColor = voiceBarColor,
                    chromeModifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (requiresNoteToTodoMediaConfirm) {
            NoteToTodoMediaConfirmDialog(
                onConfirm = onConfirmNoteToTodoWithMedia,
                onDismiss = onDismissNoteToTodoMediaConfirm,
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopEnd,
        ) {
            val outsideTap = onOverlayOutsideTap
            if (outsideTap != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = outsideTap,
                        ),
                )
            }
            CapsuleCard(
                modifier = Modifier
                    .padding(top = 48.dp)
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth()
                    .then(
                        if (pureEditMode || compactOverlayLayout) {
                            Modifier.wrapContentHeight()
                        } else {
                            Modifier.fillMaxHeight()
                        },
                    ),
                contentPadding = 12.dp,
                elevation = 0.dp,
            ) {
                FlashNoteContent(
                    note = draft,
                    onNoteChange = onDraftChange,
                    todoRows = todoRows,
                    onTodoRowTextChange = onTodoRowTextChange,
                    onTodoRowToggle = onTodoRowToggle,
                    onAddTodoRow = onAddTodoRow,
                    noteMediaItems = noteMediaItems,
                    onRemoveMedia = onRemoveMedia,
                    onMoveMediaUp = onMoveMediaUp,
                    onMoveMediaDown = onMoveMediaDown,
                    isSaving = isSaving,
                    errorMessage = errorMessage,
                    editorMode = editorMode,
                    isOverlay = true,
                    pureEditMode = pureEditMode,
                    onPureEditModeChange = onPureEditModeChange,
                    capsuleQuickInput = capsuleQuickInput,
                    reminders = reminders,
                    isNoteMarkdownPreview = false,
                    modifier = if (pureEditMode || compactOverlayLayout) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier.fillMaxSize()
                    },
                    textFieldExpandsInColumn = false,
                    overlayCompactLayout = compactOverlayLayout,
                    textFieldModifier = Modifier
                        .fillMaxWidth()
                        .then(
                            when {
                                noteMediaItems.isNotEmpty() ->
                                    Modifier.heightIn(max = overlayMarkdownMaxHeight)
                                pureEditMode ->
                                    Modifier.heightIn(max = overlayMarkdownMaxHeight)
                                else ->
                                    Modifier.heightIn(
                                        min = overlayMarkdownMinHeight,
                                        max = overlayMarkdownMaxHeight,
                                    )
                            },
                        ),
                    showInlineMarkdownToolbar = false,
                )
            }
        }
        FlashNoteBottomEditingChrome(
            markdownToolbarVisible = showBottomMarkdownToolbar,
            markdownToolbarEnabled = !isSaving,
            onPickImages = toolbarPickImages,
            horizontalPadding = 8.dp,
            voiceSamples = voiceSamplesForChrome,
            voiceListening = voiceStripListening,
            voicePlaybackPath = voiceRecordingPlaybackPath,
            voiceBarColor = voiceBarColor,
            chromeModifier = Modifier.fillMaxWidth(),
        )
    }
    if (requiresNoteToTodoMediaConfirm) {
        NoteToTodoMediaConfirmDialog(
            onConfirm = onConfirmNoteToTodoWithMedia,
            onDismiss = onDismissNoteToTodoMediaConfirm,
        )
    }
}

@Composable
private fun FlashNoteContent(
    note: String,
    onNoteChange: (String) -> Unit,
    todoRows: List<FlashTodoEditorRow>,
    onTodoRowTextChange: (Long, String) -> Unit,
    onTodoRowToggle: (Long) -> Unit,
    onAddTodoRow: () -> Unit,
    noteMediaItems: List<FlashMediaEditorItem>,
    onRemoveMedia: (FlashMediaEditorItem) -> Unit,
    onMoveMediaUp: (FlashMediaEditorItem) -> Unit,
    onMoveMediaDown: (FlashMediaEditorItem) -> Unit,
    isSaving: Boolean,
    errorMessage: String?,
    editorMode: String,
    isOverlay: Boolean,
    pureEditMode: Boolean,
    onPureEditModeChange: ((Boolean) -> Unit)?,
    capsuleQuickInput: CapsuleQuickInputUi?,
    reminders: List<ReminderListUi>,
    hideCapsuleQuickInputRow: Boolean = false,
    isNoteMarkdownPreview: Boolean = false,
    modifier: Modifier,
    textFieldExpandsInColumn: Boolean,
    overlayCompactLayout: Boolean = false,
    textFieldModifier: Modifier = Modifier.fillMaxWidth(),
    showInlineMarkdownToolbar: Boolean = true,
) {
    val reminderDateFormat = rememberFlashNoteReminderDateFormat()
    val configuration = LocalConfiguration.current
    val noteEditorMediaScrollState = rememberScrollState()
    var pendingRemoveMedia by remember { mutableStateOf<FlashMediaEditorItem?>(null) }
    val requestRemoveMedia: (FlashMediaEditorItem) -> Unit = { pendingRemoveMedia = it }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val selectedCapsuleType = capsuleQuickInput?.selectedType
        capsuleQuickInput?.let { q ->
            if (!hideCapsuleQuickInputRow) {
                val pureEditExit =
                    if (isOverlay && pureEditMode && onPureEditModeChange != null) {
                        { onPureEditModeChange(false) }
                    } else {
                        null
                    }
                CapsuleQuickInputRow(
                    selectedType = q.selectedType,
                    onTypeChange = q.onTypeChange,
                    isVoiceListening = q.isVoiceListening,
                    voiceAvailable = q.voiceAvailable,
                    onVoiceToggle = q.onVoiceToggle,
                    onOpenVoiceSettings = q.onOpenVoiceSettings,
                    isSaving = isSaving,
                    voiceControlsVisible = !pureEditMode || !isOverlay,
                    onPureEditExit = pureEditExit,
                    onOpenCamera = q.onOpenCamera,
                    onOpenGallery = q.onOpenGallery,
                )
            }
        }
        if (!isOverlay && reminders.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = CapsuleUiColorTokens.surfacePermissionCallout(),
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.capsule_detail_reminder_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = CapsuleUiColorTokens.textPrimary(),
                    )
                    reminders.forEach { r ->
                        val label = when (r.status) {
                            ReminderStatusValues.ACTIVE ->
                                stringResource(R.string.reminder_status_active)
                            ReminderStatusValues.TRIGGERED ->
                                stringResource(R.string.reminder_status_triggered)
                            ReminderStatusValues.INACTIVE ->
                                stringResource(R.string.reminder_status_inactive)
                            ReminderStatusValues.DISMISSED ->
                                stringResource(R.string.reminder_status_dismissed)
                            else -> r.status
                        }
                        Text(
                            text = stringResource(
                                R.string.capsule_detail_reminder_row,
                                label,
                                reminderDateFormat.format(Date(r.remindAtMillis)),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CapsuleUiColorTokens.textPrimary(),
                        )
                    }
                }
            }
        }
        val accent = selectedCapsuleType?.let { capsuleTypeColor(it) }
        // Always use the checklist when in todo mode. Hiding it during overlay "pure edit"
        // left the note editor visible while [onDraftChange] is ignored in the ViewModel.
        val showTodoListEditorChrome = editorMode == ContentModeValues.TODO
        val expandedMinInputHeight =
            if (configuration.screenWidthDp >= 600) 300.dp else 248.dp
        /** Markdown + attachments share one scroll viewport so the IME never squeezes the editor to zero. */
        val noteMarkdownScrollModifier =
            if (!showTodoListEditorChrome && (textFieldExpandsInColumn || isOverlay)) {
                val overlayQuickEditCompact =
                    isOverlay &&
                        (pureEditMode || overlayCompactLayout) &&
                        !textFieldExpandsInColumn
                if (overlayQuickEditCompact) {
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(noteEditorMediaScrollState)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(noteEditorMediaScrollState)
                }
            } else {
                Modifier.fillMaxWidth()
            }
        val todoInputModifier = if (textFieldExpandsInColumn) {
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .fillMaxHeight()
                .heightIn(min = expandedMinInputHeight)
        } else {
            textFieldModifier
        }
        val noteMarkdownModifier =
            if (textFieldExpandsInColumn) {
                if (noteMediaItems.isNotEmpty()) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = expandedMinInputHeight)
                }
            } else {
                textFieldModifier
            }
        val inputMinLines = when {
            textFieldExpandsInColumn -> 5
            isOverlay && pureEditMode -> 3
            else -> 6
        }
        val supporting: (@Composable () -> Unit)? =
            errorMessage?.let { msg ->
                @Composable {
                    Text(
                        text = msg,
                        style = CapsuleUiTextStyleTokens.capsuleMeta(),
                        color = CapsuleUiColorTokens.State.Error,
                    )
                }
            }
        if (showTodoListEditorChrome) {
            if (!isOverlay) {
                val paperMetrics = InAppNotePaperMetrics
                BoxWithConstraints(modifier = todoInputModifier) {
                    val viewportMinHeight = maxHeight
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(noteEditorMediaScrollState),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = viewportMinHeight),
                        ) {
                            NotePaperContainer(
                                metrics = paperMetrics,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                FlashTodoChecklistSection(
                                    rows = todoRows,
                                    onRowTextChange = onTodoRowTextChange,
                                    onRowToggle = onTodoRowToggle,
                                    onAddRow = onAddTodoRow,
                                    enabled = !isSaving,
                                    accentColor = accent ?: capsuleTypeColor(CapsuleTypeValues.ORANGE),
                                    modifier = Modifier.fillMaxWidth(),
                                    errorMessage = errorMessage,
                                    linedPaperStyle = true,
                                )
                            }
                        }
                    }
                }
            } else {
                FlashTodoChecklistSection(
                    rows = todoRows,
                    onRowTextChange = onTodoRowTextChange,
                    onRowToggle = onTodoRowToggle,
                    onAddRow = onAddTodoRow,
                    enabled = !isSaving,
                    accentColor = accent ?: capsuleTypeColor(CapsuleTypeValues.ORANGE),
                    modifier = todoInputModifier,
                    errorMessage = errorMessage,
                )
            }
        } else {
            val mediaStripSpacing =
                if (noteMediaItems.isNotEmpty() && !isNoteMarkdownPreview) {
                    FlashNoteEditorMediaStripSpacing
                } else {
                    null
                }
            val useInAppNotePaper = !isOverlay
            val paperMetrics = InAppNotePaperMetrics
            val noteMarkdownArrangement = Arrangement.spacedBy(
                if (useInAppNotePaper) 0.dp else (mediaStripSpacing ?: 16.dp),
            )
            if (useInAppNotePaper) {
                // Ruled paper must fill at least the scroll viewport; otherwise only the short
                // content column is drawn and the rest reads as a flat cream surface (no lines).
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    val viewportMinHeight = maxHeight
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(noteEditorMediaScrollState),
                        verticalArrangement = noteMarkdownArrangement,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = viewportMinHeight),
                        ) {
                            NotePaperContainer(
                                metrics = paperMetrics,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(
                                        mediaStripSpacing ?: 16.dp,
                                    ),
                                ) {
                                    FlashNoteNoteMarkdownEditor(
                                        note = note,
                                        onNoteChange = onNoteChange,
                                        showInlineMarkdownToolbar = showInlineMarkdownToolbar,
                                        capsuleQuickInput = capsuleQuickInput,
                                        noteMediaItems = noteMediaItems,
                                        onRemoveMedia = requestRemoveMedia,
                                        mediaStripSpacing = mediaStripSpacing,
                                        isOverlay = isOverlay,
                                        pureEditMode = pureEditMode,
                                        noteMarkdownModifier = noteMarkdownModifier,
                                        isSaving = isSaving,
                                        inputMinLines = inputMinLines,
                                        accent = accent,
                                        isError = errorMessage != null,
                                        supporting = supporting,
                                        notepadLineSpacing = paperMetrics.lineSpacing,
                                        markdownPreview = isNoteMarkdownPreview,
                                    )
                                    if (!isNoteMarkdownPreview &&
                                        (noteMediaItems.isNotEmpty() ||
                                            capsuleQuickInput?.onPickImages != null)
                                    ) {
                                        FlashNoteEditorMediaStrip(
                                            items = noteMediaItems,
                                            enabled = !isSaving,
                                            onRemoveItem = requestRemoveMedia,
                                            onMoveItemUp = onMoveMediaUp,
                                            onMoveItemDown = onMoveMediaDown,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = noteMarkdownScrollModifier,
                    verticalArrangement = noteMarkdownArrangement,
                ) {
                    FlashNoteNoteMarkdownEditor(
                        note = note,
                        onNoteChange = onNoteChange,
                        showInlineMarkdownToolbar = showInlineMarkdownToolbar,
                        capsuleQuickInput = capsuleQuickInput,
                        noteMediaItems = noteMediaItems,
                        onRemoveMedia = requestRemoveMedia,
                        mediaStripSpacing = mediaStripSpacing,
                        isOverlay = isOverlay,
                        pureEditMode = pureEditMode,
                        noteMarkdownModifier = noteMarkdownModifier,
                        isSaving = isSaving,
                        inputMinLines = inputMinLines,
                        accent = accent,
                        isError = errorMessage != null,
                        supporting = supporting,
                        markdownPreview = isNoteMarkdownPreview,
                    )
                    if (!isNoteMarkdownPreview &&
                        (noteMediaItems.isNotEmpty() || capsuleQuickInput?.onPickImages != null)
                    ) {
                        FlashNoteEditorMediaStrip(
                            items = noteMediaItems,
                            enabled = !isSaving,
                            onRemoveItem = requestRemoveMedia,
                            onMoveItemUp = onMoveMediaUp,
                            onMoveItemDown = onMoveMediaDown,
                        )
                    }
                }
            }
        }
        val statusText = when {
            isSaving -> stringResource(R.string.capsule_state_processing)
            errorMessage != null -> stringResource(R.string.capsule_state_error)
            else -> null
        }
        if (statusText != null) {
            Text(
                text = statusText,
                style = CapsuleUiTextStyleTokens.capsuleMeta(),
                color = if (isSaving) {
                    CapsuleUiColorTokens.State.Processing
                } else {
                    CapsuleUiColorTokens.State.Error
                },
            )
        }
    }
    val pendingRemove = pendingRemoveMedia
    if (pendingRemove != null) {
        AlertDialog(
            onDismissRequest = { pendingRemoveMedia = null },
            title = { Text(stringResource(R.string.capsule_media_remove_confirm_title)) },
            text = { Text(stringResource(R.string.capsule_media_remove_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveMedia(pendingRemove)
                        pendingRemoveMedia = null
                    },
                ) {
                    Text(stringResource(R.string.capsule_media_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveMedia = null }) {
                    Text(stringResource(R.string.capsule_cancel))
                }
            },
        )
    }
}

@Composable
private fun FlashNoteBottomEditingChrome(
    markdownToolbarVisible: Boolean,
    markdownToolbarEnabled: Boolean,
    onPickImages: (() -> Unit)?,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    voiceSamples: FloatArray?,
    voiceListening: Boolean,
    voicePlaybackPath: String?,
    voiceBarColor: Color,
    chromeModifier: Modifier = Modifier.fillMaxWidth(),
) {
    if (!markdownToolbarVisible && voiceSamples == null) return
    Column(
        modifier = chromeModifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Markdown toolbar first (closer to the editor); waveform last (closer to keyboard).
        if (markdownToolbarVisible) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CapsuleUiTokens.Shape.Panel,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                color = CapsuleUiColorTokens.surfaceInput(),
            ) {
                MarkdownEditToolbar(
                    enabled = markdownToolbarEnabled,
                    onPickImages = onPickImages,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                )
            }
        }
        if (markdownToolbarVisible && voiceSamples != null) {
            Spacer(modifier = Modifier.height(4.dp))
        }
        voiceSamples?.let { samples ->
            FlashNoteVoiceWaveform(
                samples = samples,
                isListening = voiceListening,
                barColor = voiceBarColor,
                playbackFilePath = voicePlaybackPath?.takeIf { !voiceListening },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp),
            )
        }
    }
}

@Composable
private fun CapsuleQuickInputRow(
    selectedType: String,
    onTypeChange: (String) -> Unit,
    isVoiceListening: Boolean,
    voiceAvailable: Boolean,
    onVoiceToggle: () -> Unit,
    onOpenVoiceSettings: (() -> Unit)?,
    isSaving: Boolean,
    voiceControlsVisible: Boolean = true,
    /** Overlay pure-edit: same slot as the mic; restores full chrome when tapped. */
    onPureEditExit: (() -> Unit)? = null,
    /** Left side icon in trailing area; null hides. */
    onOpenCamera: (() -> Unit)? = null,
    /** Middle icon in trailing area; null hides. */
    onOpenGallery: (() -> Unit)? = null,
) {
    val trailingForVoiceOrExit = voiceControlsVisible || onPureEditExit != null
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (trailingForVoiceOrExit) {
                Arrangement.SpaceBetween
            } else {
                Arrangement.Start
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CapsuleColorPickerRow(
                selectedType = selectedType,
                onTypeChange = onTypeChange,
                enabled = !isVoiceListening && !isSaving,
                modifier = Modifier
                    .then(if (trailingForVoiceOrExit) Modifier.weight(1f) else Modifier.fillMaxWidth())
                    .widthIn(min = 220.dp),
                circleSize = 32.dp,
            )
            if (voiceControlsVisible) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    onOpenCamera?.let { openCamera ->
                        val cameraCd = stringResource(R.string.capsule_media_camera_direct_cd)
                        IconButton(
                            onClick = openCamera,
                            enabled = !isSaving,
                            modifier = Modifier
                                .widthIn(min = CapsuleUiTokens.Size.TouchMin)
                                .size(CapsuleUiTokens.Size.TouchMin),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoCamera,
                                contentDescription = cameraCd,
                                tint = CapsuleUiColorTokens.textSecondary(),
                            )
                        }
                    }
                    onOpenGallery?.let { openGallery ->
                        val galleryCd = stringResource(R.string.capsule_media_gallery_direct_cd)
                        IconButton(
                            onClick = openGallery,
                            enabled = !isSaving,
                            modifier = Modifier
                                .widthIn(min = CapsuleUiTokens.Size.TouchMin)
                                .size(CapsuleUiTokens.Size.TouchMin),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = galleryCd,
                                tint = CapsuleUiColorTokens.textSecondary(),
                            )
                        }
                    }
                    val recordState = when {
                        isSaving -> CapsuleRecordButtonState.Disabled
                        isVoiceListening -> CapsuleRecordButtonState.Recording
                        voiceAvailable -> CapsuleRecordButtonState.Idle
                        else -> CapsuleRecordButtonState.Paused
                    }
                    CapsuleRecordButton(
                        state = recordState,
                        onClick = onVoiceToggle,
                        contentDescription = stringResource(R.string.capsule_voice_cd),
                    )
                }
            } else if (onPureEditExit != null) {
                val exitCd = stringResource(R.string.capsule_pure_edit_exit)
                IconButton(
                    onClick = onPureEditExit,
                    enabled = !isSaving,
                    modifier = Modifier
                        .widthIn(min = CapsuleUiTokens.Size.TouchMin)
                        .size(CapsuleUiTokens.Size.TouchMin),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = exitCd,
                        tint = CapsuleUiColorTokens.textSecondary(),
                    )
                }
            }
        }
        if (voiceControlsVisible && isVoiceListening) {
            Text(
                text = stringResource(R.string.capsule_voice_listening),
                style = CapsuleUiTextStyleTokens.capsuleMeta(),
                color = CapsuleUiColorTokens.State.Recording,
            )
        } else if (voiceControlsVisible && !voiceAvailable) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.capsule_voice_unavailable),
                    style = CapsuleUiTextStyleTokens.capsuleMeta(),
                    color = CapsuleUiColorTokens.textSecondary(),
                )
                onOpenVoiceSettings?.let { open ->
                    TextButton(onClick = open, enabled = !isSaving) {
                        Text(stringResource(R.string.capsule_voice_open_settings))
                    }
                }
            }
        }
    }
}

@Composable
internal fun FlashNoteEditorMediaStrip(
    items: List<FlashMediaEditorItem>,
    enabled: Boolean,
    onRemoveItem: (FlashMediaEditorItem) -> Unit,
    onMoveItemUp: (FlashMediaEditorItem) -> Unit,
    onMoveItemDown: (FlashMediaEditorItem) -> Unit,
) {
    if (items.isEmpty()) return
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(R.string.capsule_media_section_title),
            style = MaterialTheme.typography.labelLarge,
            color = CapsuleUiColorTokens.textPrimary(),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { item -> item.id ?: item.tempRef ?: item.uri }) { item ->
                val index = items.indexOfFirst {
                    it.id == item.id && it.tempRef == item.tempRef && it.uri == item.uri
                }
                FlashNoteMediaThumbnail(
                    item = item,
                    enabled = enabled,
                    onRemoveItem = onRemoveItem,
                    onMoveItemUp = onMoveItemUp,
                    onMoveItemDown = onMoveItemDown,
                    canMoveUp = index > 0,
                    canMoveDown = index >= 0 && index < items.lastIndex,
                )
            }
        }
    }
}

/** Visible for unit tests: rejects blank or scheme-less URIs before hitting the loader. */
internal fun isPlausibleFlashMediaUri(uriString: String): Boolean {
    if (uriString.isBlank()) return false
    val trimmed = uriString.trim()
    val colonIdx = trimmed.indexOf(':')
    if (colonIdx <= 0) return false
    val scheme = trimmed.substring(0, colonIdx)
    if (scheme.isEmpty()) return false
    if (!scheme[0].isLetter()) return false
    return scheme.all { it.isLetterOrDigit() || it == '+' || it == '.' || it == '-' }
}

@Composable
private fun FlashNoteMediaThumbnail(
    item: FlashMediaEditorItem,
    enabled: Boolean,
    onRemoveItem: (FlashMediaEditorItem) -> Unit,
    onMoveItemUp: (FlashMediaEditorItem) -> Unit,
    onMoveItemDown: (FlashMediaEditorItem) -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
) {
    val context = LocalContext.current
    var menuOpen by remember(item.id, item.tempRef, item.uri) { mutableStateOf(false) }
    var previewOpen by remember(item.id, item.tempRef, item.uri) { mutableStateOf(false) }
    var retryEpoch by remember(item.id, item.tempRef, item.uri) { mutableIntStateOf(0) }
    val plausibleUri = remember(item.uri) { isPlausibleFlashMediaUri(item.uri) }
    val request = remember(item.uri, retryEpoch) {
        ImageRequest.Builder(context)
            .data(item.uri)
            .apply {
                if (retryEpoch > 0) {
                    memoryCachePolicy(CachePolicy.DISABLED)
                    diskCachePolicy(CachePolicy.DISABLED)
                }
            }
            .build()
    }
    val thumbMenuCd = stringResource(R.string.capsule_media_thumbnail_menu_cd)
    Box(Modifier.size(92.dp)) {
        Card(
            modifier = Modifier.fillMaxSize(),
            shape = MaterialTheme.shapes.small,
            colors = CardDefaults.cardColors(
                containerColor = CapsuleUiColorTokens.surfacePanel(),
            ),
        ) {
            Column(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .semantics { contentDescription = thumbMenuCd }
                        .clickable(
                            enabled = enabled,
                        ) { menuOpen = true },
                ) {
                    if (!plausibleUri) {
                        FlashNoteMediaImageErrorBody(
                            enabled = enabled,
                            onRetry = { retryEpoch++ },
                        )
                    } else {
                        SubcomposeAsyncImage(
                            model = request,
                            contentDescription = item.altText,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        ) {
                            when (val state = painter.state) {
                                is AsyncImagePainter.State.Loading,
                                is AsyncImagePainter.State.Empty,
                                -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(28.dp),
                                            strokeWidth = 2.dp,
                                            color = CapsuleUiColorTokens.borderFocus(),
                                        )
                                    }
                                }
                                is AsyncImagePainter.State.Error -> {
                                    FlashNoteMediaImageErrorBody(
                                        enabled = enabled,
                                        onRetry = { retryEpoch++ },
                                    )
                                }
                                is AsyncImagePainter.State.Success -> {
                                    SubcomposeAsyncImageContent()
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 0.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton(
                        onClick = { onMoveItemUp(item) },
                        enabled = enabled && canMoveUp,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = stringResource(R.string.capsule_media_move_up_cd),
                            tint = CapsuleUiColorTokens.textSecondary(),
                        )
                    }
                    IconButton(
                        onClick = { onMoveItemDown(item) },
                        enabled = enabled && canMoveDown,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = stringResource(R.string.capsule_media_move_down_cd),
                            tint = CapsuleUiColorTokens.textSecondary(),
                        )
                    }
                }
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.capsule_media_menu_preview)) },
                onClick = {
                    menuOpen = false
                    previewOpen = true
                },
                enabled = enabled,
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.capsule_media_menu_delete)) },
                onClick = {
                    menuOpen = false
                    onRemoveItem(item)
                },
                enabled = enabled,
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.capsule_media_menu_share)) },
                onClick = {
                    menuOpen = false
                    shareFlashMediaImage(context, item)
                },
                enabled = enabled,
            )
        }
    }
    if (previewOpen) {
        FlashNoteMediaPreviewDialog(
            imageUri = item.uri,
            contentDescription = item.altText,
            onDismiss = { previewOpen = false },
        )
    }
}

/**
 * [Intent.ACTION_SEND] with a stream; app-private [file] URIs are exposed via
 * [FileProvider] (`${packageName}.fileprovider`).
 */
private fun shareFlashMediaImage(context: android.content.Context, item: FlashMediaEditorItem) {
    val app = context.applicationContext
    val streamUri: Uri? = try {
        shareStreamUriForMedia(app, item)
    } catch (_: IllegalArgumentException) {
        null
    } ?: return
    val mime = item.mimeType.ifBlank { "image/*" }
    val share = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, streamUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newUri(app.contentResolver, "Image", streamUri)
    }
    val chooser = Intent.createChooser(
        share,
        app.getString(R.string.capsule_media_share_chooser),
    ).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(chooser) }
}

private fun shareStreamUriForMedia(app: android.content.Context, item: FlashMediaEditorItem): Uri? {
    val raw = Uri.parse(item.uri)
    if (raw.scheme?.equals("content", ignoreCase = true) == true) {
        return raw
    }
    if (raw.scheme?.equals("file", ignoreCase = true) == true) {
        val path = raw.path ?: return null
        val file = File(path)
        if (!file.isFile) return null
        val attachmentsRoot = runCatching { File(app.filesDir, "attachments").canonicalFile }
            .getOrNull() ?: return null
        val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: return null
        if (!canonicalFile.path.startsWith(attachmentsRoot.path + File.separator)) return null
        return FileProvider.getUriForFile(
            app,
            "${app.packageName}.fileprovider",
            canonicalFile,
        )
    }
    return null
}

@Composable
private fun FlashNoteMediaPreviewDialog(
    imageUri: String,
    contentDescription: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(imageUri) {
        ImageRequest.Builder(context).data(imageUri).build()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable { onDismiss() },
        ) {
            SubcomposeAsyncImage(
                model = request,
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentScale = ContentScale.Fit,
            ) {
                when (val state = painter.state) {
                    is AsyncImagePainter.State.Loading,
                    is AsyncImagePainter.State.Empty,
                    -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(48.dp),
                                strokeWidth = 3.dp,
                                color = Color.White,
                            )
                        }
                    }
                    is AsyncImagePainter.State.Error -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.capsule_media_image_failed),
                                color = Color.White,
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    }
                    is AsyncImagePainter.State.Success -> {
                        SubcomposeAsyncImageContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashNoteMediaImageErrorBody(
    enabled: Boolean,
    onRetry: () -> Unit,
) {
    val retryActionCd = stringResource(R.string.capsule_media_retry_cd)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 6.dp, top = 28.dp, end = 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.capsule_media_image_failed),
            style = MaterialTheme.typography.labelSmall,
            color = CapsuleUiColorTokens.textSecondary(),
            textAlign = TextAlign.Center,
        )
        TextButton(
            onClick = onRetry,
            enabled = enabled,
            modifier = Modifier
                .padding(top = 2.dp)
                .semantics { contentDescription = retryActionCd },
        ) {
            Text(
                text = stringResource(R.string.capsule_retry),
                style = MaterialTheme.typography.labelMedium,
                color = CapsuleUiColorTokens.textPrimary(),
            )
        }
    }
}

@Composable
private fun NoteToTodoMediaConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.note_to_todo_media_confirm_title)) },
        text = { Text(stringResource(R.string.note_to_todo_media_confirm_message)) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.note_to_todo_media_confirm_positive))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun rememberFlashNoteReminderDateFormat(): SimpleDateFormat {
    return remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    }
}
