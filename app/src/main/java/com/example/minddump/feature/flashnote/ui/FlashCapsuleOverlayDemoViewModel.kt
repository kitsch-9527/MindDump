package com.example.minddump.feature.flashnote.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.minddump.feature.capsule.data.CapsuleRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FlashCapsuleOverlayDemoViewModel(
    feedRepository: FlashCapsuleOverlayFeedRepository,
    private val capsuleRepository: CapsuleRepository,
) : ViewModel() {

    val overlayItems: StateFlow<List<OverlayCapsuleItem>> =
        feedRepository.observeOverlayItems().stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )

    fun setTodoItemDone(itemId: Long, isDone: Boolean) {
        viewModelScope.launch {
            capsuleRepository.toggleTodoItemDone(itemId, isDone)
        }
    }
}

class FlashCapsuleOverlayDemoViewModelFactory(
    private val feedRepository: FlashCapsuleOverlayFeedRepository,
    private val capsuleRepository: CapsuleRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FlashCapsuleOverlayDemoViewModel::class.java))
        return FlashCapsuleOverlayDemoViewModel(feedRepository, capsuleRepository) as T
    }
}
