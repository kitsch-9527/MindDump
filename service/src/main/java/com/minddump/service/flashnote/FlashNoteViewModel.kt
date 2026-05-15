package com.minddump.service.flashnote

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.voice.VoiceCapture
import com.minddump.service.flashnote.ui.FlashMediaEditorItem
import com.minddump.service.flashnote.ui.FlashTodoEditorRow
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class FlashNoteViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val capsuleRepository: CapsuleRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    // VoiceCapture is obtained directly (not injected via Hilt) to maintain backward
    // compatibility — the Hilt-injected VoiceModule provides a singleton scoped to the
    // Application component, while the ViewModel creates its own instance for lifecycle
    // management. In a full DI migration the singleton can be injected instead.
    private val voiceCapture: VoiceCapture? =
        try {
            com.minddump.core.voice.SherpaOfflineVoiceCapture(context)
        } catch (_: Exception) {
            null
        }

    private val manager = FlashNoteSessionManager(
        appContext = context,
        capsuleRepository = capsuleRepository,
        voiceCapture = voiceCapture,
        initialEditNoteId = null,
        enableOverlayAutoSave = true,
    )

    fun setSource(source: String) {
        manager.setSourceLabel(source)
    }

    // ===== Public state (backward-compat with OverlayActivity) =====

    /** Single consolidated state from the session manager. */
    val uiState: StateFlow<FlashNoteUiState> = manager.uiState

    /** @deprecated Use [uiState] instead. */
    val draft: StateFlow<String> = uiState.map { it.draft }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.draft)

    /** @deprecated Use [uiState] instead. */
    val todoRows: StateFlow<List<FlashTodoEditorRow>> = uiState.map { it.todoRows }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.todoRows)

    /** @deprecated Use [uiState] instead. */
    val noteMediaItems: StateFlow<List<FlashMediaEditorItem>> = uiState.map { it.noteMediaItems }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.noteMediaItems)

    /** @deprecated Use [uiState] instead. */
    val errorMessage: StateFlow<String?> = uiState.map { it.errorMessage }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.errorMessage)

    /** @deprecated Use [uiState] instead. */
    val selectedCapsuleType: StateFlow<String> = uiState.map { it.capsuleType }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.capsuleType)

    /** @deprecated Use [uiState] instead. */
    val editorMode: StateFlow<String> = uiState.map { it.editorMode }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.editorMode)

    /** @deprecated Use [uiState] instead. */
    val isVoiceListening: StateFlow<Boolean> = uiState.map { it.isVoiceRecording }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.isVoiceRecording)

    /** @deprecated Use [uiState] instead. */
    val voiceWaveform: StateFlow<FloatArray> = uiState.map { it.voiceWaveform }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.voiceWaveform)

    /** @deprecated Use [uiState] instead. */
    val voiceRecordingFileWaveform: StateFlow<FloatArray> = uiState.map { it.voiceRecordingFileWaveform }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.voiceRecordingFileWaveform)

    /** @deprecated Use [uiState] instead. */
    val voiceRecordingPlaybackPath: StateFlow<String?> = uiState.map { it.voiceRecordingPlaybackPath }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.voiceRecordingPlaybackPath)

    /** @deprecated Use [uiState] instead. */
    val volumeHoldParams: StateFlow<Pair<Boolean, Long>> = uiState.map {
        it.volumeHoldVoiceRequested to it.volumeHoldSessionId
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly,
            uiState.value.volumeHoldVoiceRequested to uiState.value.volumeHoldSessionId)

    val volumeHoldPureEditRequests: SharedFlow<Unit> = manager.volumeHoldPureEditRequests

    /** @deprecated Use [uiState] instead. */
    val pendingCapsuleTypeToConfirm: StateFlow<String?> = uiState.map { it.pendingCapsuleTypeToConfirm }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState.value.pendingCapsuleTypeToConfirm)

    val requiresNoteToTodoMediaConfirm: Boolean get() = manager.requiresNoteToTodoMediaConfirm

    // ===== Delegated actions =====

    fun onDraftChange(text: String) = manager.onDraftChange(text)
    fun onSelectedCapsuleTypeChange(type: String) = manager.onSelectedCapsuleTypeChange(type)
    fun confirmSwitchNoteToTodoAndClearMedia() = manager.confirmSwitchNoteToTodoAndClearMedia()
    fun dismissPendingTypeConfirm() = manager.dismissPendingTypeConfirm()
    fun onTodoRowTextChange(rowId: Long, text: String) = manager.onTodoRowTextChange(rowId, text)
    fun onTodoRowToggle(rowId: Long) = manager.onTodoRowToggle(rowId)
    fun onAddTodoRow() = manager.onAddTodoRow()
    fun onAddPickedMedia(uris: List<Uri>) = manager.onAddPickedMedia(uris)
    fun onRemoveMedia(item: FlashMediaEditorItem) = manager.onRemoveMedia(item)
    fun onReorderMedia(fromIndex: Int, toIndex: Int) = manager.onReorderMedia(fromIndex, toIndex)
    fun onVoiceToggle() = manager.onVoiceToggle()
    fun setSpeechRecognizerHost(context: android.content.Context?) = manager.setSpeechRecognizerHost(context)
    fun setVolumeHoldAutoRecordArmMs(ms: Long) = manager.setVolumeHoldAutoRecordArmMs(ms)
    fun bindVolumeHoldSession(requested: Boolean, sessionId: Long) =
        manager.bindVolumeHoldSession(requested, sessionId)
    fun startVolumeHoldVoiceCapture() = manager.startVolumeHoldVoiceCapture()
    fun onVolumeHoldKeyReleased() = manager.onVolumeHoldKeyReleased()

    suspend fun flushOverlayDraftNow() = manager.flushOverlayDraftNow()
    suspend fun discardOverlaySessionIfNeeded() = manager.discardOverlaySessionIfNeeded()
    suspend fun resetOverlaySessionForNewTrigger() = manager.resetSessionForNewTrigger()

    override fun onCleared() {
        manager.dispose()
        super.onCleared()
    }
}
