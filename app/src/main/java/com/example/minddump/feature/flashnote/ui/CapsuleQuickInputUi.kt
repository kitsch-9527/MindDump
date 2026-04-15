package com.example.minddump.feature.flashnote.ui

/**
 * Optional capsule quick-input row (color + voice) for [FlashNoteScreen].
 */
data class CapsuleQuickInputUi(
    val selectedType: String,
    val onTypeChange: (String) -> Unit,
    val isVoiceListening: Boolean,
    val voiceAvailable: Boolean,
    val onVoiceToggle: () -> Unit,
    val onOpenVoiceSettings: (() -> Unit)? = null,
    val onPickImages: (() -> Unit)? = null,
    val mediaCount: Int = 0,
)
