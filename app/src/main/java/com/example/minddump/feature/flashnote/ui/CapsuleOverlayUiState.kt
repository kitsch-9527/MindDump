package com.example.minddump.feature.flashnote.ui

import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues

data class CapsuleOverlayUiState(
    val traceId: String,
    val sourceLabel: String,
    val noteText: String = "",
    /** When [selectedCapsuleType] is orange, checklist rows; [noteText] stays in sync as joined text. */
    val todoRows: List<FlashTodoEditorRow> = emptyList(),
    val selectedCapsuleType: String = CapsuleTypeValues.BLUE,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)
