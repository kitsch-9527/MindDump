package com.example.minddump.feature.flashnote.ui

import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues

data class CapsuleOverlayUiState(
    val traceId: String,
    val sourceLabel: String,
    val noteText: String = "",
    val selectedCapsuleType: String = CapsuleTypeValues.GRAY,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)
