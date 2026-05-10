package com.minddump.core.editor

interface VoiceDelegate {
    val isRecording: Boolean
    val waveform: List<Float>
    val recordingFilePath: String?
    fun onToggle()
}
