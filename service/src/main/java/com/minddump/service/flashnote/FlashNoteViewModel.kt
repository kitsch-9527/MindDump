package com.minddump.service.flashnote

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import com.minddump.service.ServiceDependencies
import com.minddump.service.flashnote.ui.FlashMediaEditorItem
import com.minddump.service.flashnote.ui.FlashTodoEditorRow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

class FlashNoteViewModel(
    application: Application,
    initialEditNoteId: String? = null,
    newNoteSource: String? = null,
    private val enableOverlayAutoSave: Boolean = false,
) : AndroidViewModel(application) {

    private val capsuleRepository: CapsuleRepository = ServiceDependencies.capsuleRepository
    private val sherpaVoice: SherpaOfflineVoiceCapture? =
        if (SherpaOfflineVoiceCapture::class.java.name.isNotEmpty()) {
            SherpaOfflineVoiceCapture(application)
        } else null

    private val manager = FlashNoteSessionManager(
        appContext = application,
        capsuleRepository = capsuleRepository,
        sherpaVoice = sherpaVoice,
        initialEditNoteId = initialEditNoteId,
        sourceLabel = newNoteSource ?: "",
        enableOverlayAutoSave = enableOverlayAutoSave,
    )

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

class FlashNoteViewModelFactory(
    private val application: Application,
    private val initialEditNoteId: String? = null,
    private val newNoteSource: String? = null,
    private val enableOverlayAutoSave: Boolean = false,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FlashNoteViewModel::class.java))
        return FlashNoteViewModel(
            application, initialEditNoteId, newNoteSource, enableOverlayAutoSave,
        ) as T
    }
}
