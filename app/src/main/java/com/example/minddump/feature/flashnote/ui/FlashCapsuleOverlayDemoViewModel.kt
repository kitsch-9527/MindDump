package com.example.minddump.feature.flashnote.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class FlashCapsuleOverlayDemoViewModel(
    feedRepository: FlashCapsuleOverlayFeedRepository,
) : ViewModel() {

    val overlayItems: StateFlow<List<OverlayCapsuleItem>> =
        feedRepository.observeOverlayItems().stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )
}

class FlashCapsuleOverlayDemoViewModelFactory(
    private val feedRepository: FlashCapsuleOverlayFeedRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FlashCapsuleOverlayDemoViewModel::class.java))
        return FlashCapsuleOverlayDemoViewModel(feedRepository) as T
    }
}
