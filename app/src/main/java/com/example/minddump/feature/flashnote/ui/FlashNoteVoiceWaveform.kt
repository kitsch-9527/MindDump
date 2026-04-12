package com.example.minddump.feature.flashnote.ui

import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.minddump.R

/**
 * Real signed PCM waveform trace (time-domain), like Matplotlib line plots.
 */
@Composable
fun FlashNoteVoiceWaveform(
    samples: FloatArray,
    isListening: Boolean,
    barColor: Color,
    playbackFilePath: String?,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(88.dp),
) {
    val track = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val guide = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
    val axis = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val waveDesc = stringResource(R.string.flash_note_voice_waveform_cd)
    var isPlaying by remember { mutableStateOf(false) }
    val player = remember(playbackFilePath) {
        if (playbackFilePath.isNullOrBlank()) {
            null
        } else {
            runCatching {
                MediaPlayer().apply {
                    setDataSource(playbackFilePath)
                    setOnCompletionListener { isPlaying = false }
                    prepare()
                }
            }.getOrNull()
        }
    }
    DisposableEffect(player) {
        onDispose {
            player?.release()
            isPlaying = false
        }
    }
    LaunchedEffect(playbackFilePath) {
        isPlaying = false
    }
    LaunchedEffect(isListening) {
        if (isListening) {
            runCatching { player?.pause() }
            isPlaying = false
        }
    }
    val playCd = stringResource(R.string.flash_note_voice_play_cd)
    val pauseCd = stringResource(R.string.flash_note_voice_pause_cd)
    Box(
        modifier = modifier.semantics { contentDescription = waveDesc },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val cornerBg = 10.dp.toPx()
            drawRoundRect(
                color = track,
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(cornerBg, cornerBg),
            )
            if (samples.isEmpty()) return@Canvas
            val n = samples.size
            val centerY = size.height / 2f
            val marginY = size.height * 0.08f
            val ampScale = (size.height / 2f - marginY).coerceAtLeast(4.dp.toPx())
            var peakAbs = 0f
            for (v in samples) {
                val a = kotlin.math.abs(v)
                if (a > peakAbs) peakAbs = a
            }
            // Auto-gain keeps quiet speech visible while preserving signed waveform shape.
            val gain = if (peakAbs < 1e-4f) 1f else (0.82f / peakAbs).coerceIn(1f, 8f)
            val stepX = if (n <= 1) 0f else size.width / (n - 1).toFloat()

            val guideOffset = ampScale * 0.55f
            drawLine(
                color = guide,
                start = Offset(0f, centerY - guideOffset),
                end = Offset(size.width, centerY - guideOffset),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = guide,
                start = Offset(0f, centerY + guideOffset),
                end = Offset(size.width, centerY + guideOffset),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = axis,
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = 1.15.dp.toPx(),
            )

            val wave = Path()
            for (i in 0 until n) {
                val x = if (n <= 1) size.width / 2f else i * stepX
                val normalized = (samples[i] * gain).coerceIn(-1f, 1f)
                val y = centerY - normalized * ampScale
                if (i == 0) {
                    wave.moveTo(x, y)
                } else {
                    wave.lineTo(x, y)
                }
            }
            val fillPath = Path()
            fillPath.addPath(wave)
            fillPath.lineTo(size.width, centerY)
            fillPath.lineTo(0f, centerY)
            fillPath.close()
            drawPath(
                path = fillPath,
                color = barColor.copy(alpha = if (isListening) 0.14f else 0.10f),
            )
            drawPath(
                path = wave,
                color = barColor.copy(alpha = if (isListening) 1f else 0.92f),
                style = Stroke(
                    width = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
        if (!isListening && player != null && !playbackFilePath.isNullOrBlank()) {
            IconButton(
                onClick = {
                    if (isPlaying) {
                        runCatching { player.pause() }
                        isPlaying = false
                    } else {
                        runCatching {
                            player.start()
                            isPlaying = true
                        }
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(Color.White.copy(alpha = 0.92f), CircleShape),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) pauseCd else playCd,
                    tint = barColor.copy(alpha = 0.95f),
                )
            }
        }
    }
}
