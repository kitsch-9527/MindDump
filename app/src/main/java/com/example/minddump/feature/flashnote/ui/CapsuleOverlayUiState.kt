package com.example.minddump.feature.flashnote.ui

data class CapsuleOverlayUiState(
    val traceId: String,
    val sourceLabel: String,
    val noteText: String = "",
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)
