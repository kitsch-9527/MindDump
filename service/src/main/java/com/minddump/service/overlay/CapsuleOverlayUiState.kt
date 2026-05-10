package com.minddump.service.overlay

import com.minddump.core.data.local.CapsuleTypeValues

/**
 * Simplified UI state for the capsule overlay.
 * No todo rows, no feed mode — just a single text input with type selection.
 */
data class CapsuleOverlayUiState(
    val noteText: String = "",
    val selectedCapsuleType: String = CapsuleTypeValues.BLUE,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val isVoiceRecording: Boolean = false,
)
