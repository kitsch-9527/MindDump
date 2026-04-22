package com.example.minddump.feature.capture.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.minddump.feature.flashnote.ui.FlashNoteVoiceWaveform

/**
 * Waveform / playback strip for quick capture (delegates to existing flashnote waveform).
 */
@Composable
fun QuickCaptureVoiceRow(
    samples: FloatArray,
    isListening: Boolean,
    barColor: Color,
    playbackFilePath: String?,
    modifier: Modifier = Modifier,
) {
    FlashNoteVoiceWaveform(
        samples = samples,
        isListening = isListening,
        barColor = barColor,
        playbackFilePath = playbackFilePath,
        modifier = modifier
            .fillMaxWidth()
            .height(88.dp),
    )
}
