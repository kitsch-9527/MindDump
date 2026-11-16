package com.minddump.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.minddump.app.ui.theme.MindDumpTokens

/**
 * M04（15 §4.2 唯一波形入口 · 骨架）：录音实时（LIVE）与回放（PLAYBACK）同一组件两模式。
 * 规格：柱宽 3dp / 间距 2dp / LIVE 高 16–20dp；PLAYBACK 已播=accent、未播=fg2@35%、播放头 2dp。
 * 骨架版：电平/振幅由调用方传入；40ms 电平驱动与 seek 交互由 VoiceSessionManager 接线时补齐。
 */
enum class WaveformMode {
    Live,
    Playback,
}

@Composable
fun WaveformView(
    mode: WaveformMode,
    modifier: Modifier = Modifier,
    /** LIVE：0f..1f 归一化电平（40ms 驱动）。 */
    level: Float = 0f,
    /** PLAYBACK：振幅样本 0f..1f。 */
    amplitudes: List<Float> = emptyList(),
    /** PLAYBACK：已播进度 0f..1f。 */
    progress: Float = 0f,
    color: Color = MindDumpTokens.Accent,
    playedColor: Color = MindDumpTokens.Accent,
) {
    Canvas(modifier = modifier) {
        val barWidth = 3.dp.toPx()
        val gap = 2.dp.toPx()
        val columns = ((size.width + gap) / (barWidth + gap)).toInt().coerceAtLeast(1)
        when (mode) {
            WaveformMode.Live -> {
                val h = (size.height * level.coerceIn(0f, 1f)).coerceAtLeast(barWidth)
                val y = (size.height - h) / 2f
                drawRoundRect(
                    color = color,
                    topLeft = Offset(size.width / 2f - barWidth / 2f, y),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
            }
            WaveformMode.Playback -> {
                if (amplitudes.isEmpty()) return@Canvas
                val step = amplitudes.size.toFloat() / columns
                for (i in 0 until columns) {
                    val sample = amplitudes[(i * step).toInt().coerceIn(0, amplitudes.size - 1)]
                    val barH = (size.height * sample.coerceIn(0.04f, 1f))
                    val x = i * (barWidth + gap)
                    val played = (i + 1).toFloat() / columns <= progress.coerceIn(0f, 1f)
                    drawRoundRect(
                        color = if (played) playedColor else color.copy(alpha = 0.35f),
                        topLeft = Offset(x, (size.height - barH) / 2f),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f),
                    )
                }
            }
        }
    }
}
