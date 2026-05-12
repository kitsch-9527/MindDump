package com.minddump.service.flashnote

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import com.minddump.service.flashnote.ui.FlashMediaEditorItem
import com.minddump.service.flashnote.ui.FlashTodoEditorRow
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class FlashNoteViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val capsuleRepository: CapsuleRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val sherpaVoice: SherpaOfflineVoiceCapture? =
        if (SherpaOfflineVoiceCapture::class.java.name.isNotEmpty()) {
            SherpaOfflineVoiceCapture(context)
        } else null

    private val manager = FlashNoteSessionManager(
        appContext = context,
        capsuleRepository = capsuleRepository,
        sherpaVoice = sherpaVoice,
        initialEditNoteId = null,
        enableOverlayAutoSave = true,
    )

    fun setSource(source: String) {
        manager.setSourceLabel(source)
    }

    val draft: StateFlow<String> = manager.draft
    val todoRows: StateFlow<List<FlashTodoEditorRow>> = manager.todoRows
    val noteMediaItems: StateFlow<List<FlashMediaEditorItem>> = manager.noteMediaItems
    val errorMessage: StateFlow<String?> = manager.errorMessage
    val selectedCapsuleType: StateFlow<String> = manager.selectedCapsuleType
    val editorMode: StateFlow<String> = manager.editorMode
    val isVoiceListening: StateFlow<Boolean> = manager.isVoiceListening
    val voiceWaveform: StateFlow<FloatArray> = manager.voiceWaveform
    val voiceRecordingFileWaveform: StateFlow<FloatArray> = manager.voiceRecordingFileWaveform
    val voiceRecordingPlaybackPath: StateFlow<String?> = manager.voiceRecordingPlaybackPath
    val volumeHoldParams: StateFlow<Pair<Boolean, Long>> = manager.volumeHoldParams
    val volumeHoldPureEditRequests: SharedFlow<Unit> = manager.volumeHoldPureEditRequests
    val pendingCapsuleTypeToConfirm: StateFlow<String?> = manager.pendingCapsuleTypeToConfirm

    val requiresNoteToTodoMediaConfirm: Boolean get() = manager.requiresNoteToTodoMediaConfirm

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
