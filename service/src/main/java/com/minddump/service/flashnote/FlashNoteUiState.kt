package com.minddump.service.flashnote

import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.ContentModeValues
import com.minddump.service.flashnote.ui.FlashMediaEditorItem
import com.minddump.service.flashnote.ui.FlashTodoEditorRow

/**
 * Single consolidated state for [FlashNoteSessionManager].
 *
 * Replaces the previous set of 13+ individual StateFlows with a single data class,
 * updated atomically via [kotlinx.coroutines.flow.MutableStateFlow.update].
 */
data class FlashNoteUiState(
    val draft: String = "",
    val todoRows: List<FlashTodoEditorRow> = emptyList(),
    val noteMediaItems: List<FlashMediaEditorItem> = emptyList(),
    val editorMode: String = ContentModeValues.NOTE,
    val capsuleType: String = CapsuleType.FLASH.name,
    val errorMessage: String? = null,
    val isVoiceRecording: Boolean = false,
    val audioLevel: Float = 0f,
    val voiceWaveform: FloatArray = FloatArray(960) { 0f },
    val voiceRecordingFileWaveform: FloatArray = FloatArray(0),
    val voiceRecordingPlaybackPath: String? = null,
    val pendingCapsuleTypeToConfirm: String? = null,
    val volumeHoldVoiceRequested: Boolean = false,
    val volumeHoldSessionId: Long = -1L,
    val isSaving: Boolean = false,
    val saveCompleted: Boolean = false,
)
