package com.minddump.app.web

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.VibrationEffect
import android.os.Vibrator
import org.json.JSONObject

/**
 * 全局单实例录音播放控制器（ui/编辑页录音波形条-生成逻辑与交互设计.html §3.3；
 * 播放契约承前稿 ui/编辑器待办联动与录音处理-交互重设计.html §3.3）：
 * - 换段播放 = 旧停新播；pause 保留进度；播放完成自动回 idle（进度归零）。
 * - 进度经 [emit] 以 200ms 节流推送 `voicePlayback` 事件（多端同听按 capsuleId 归属，
 *   编辑页波形条只响应自己 id 的事件）。
 * - 与录音互斥（前稿 R4）：startVoiceCapture 前由桥调用 [pause]。
 * - 播放出错：emit `{state:"error"}` + 释放播放器（波形条切 error 空态）。
 *
 * 所有 MediaPlayer 操作 post 主线程（listener 需要 Looper 线程）；字段仅主线程读写。
 */
class VoicePlaybackController(
    private val context: Context,
    private val mainHandler: Handler,
    private val emit: (JSONObject) -> Unit,
) {
    companion object {
        private const val STATE_IDLE = "idle"
        private const val STATE_PLAYING = "playing"
        private const val STATE_PAUSED = "paused"
        private const val STATE_ERROR = "error"
        private const val TICK_MS = 200L
    }

    private var player: MediaPlayer? = null
    private var capsuleId: String? = null
    private var state: String = STATE_IDLE
    private var durationMs: Int = 0
    private var ticker: Runnable? = null

    /** 长按外部打开的触觉 tick（§3.4）：EFFECT_CLICK（29+），旧版本 oneShot 回退。 */
    fun hapticTick() {
        mainHandler.post {
            runCatching {
                val vibrator = context.getSystemService(Vibrator::class.java) ?: return@post
                val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                } else {
                    VibrationEffect.createOneShot(15L, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator.vibrate(effect)
            }
        }
    }

    fun play(capsuleId: String, path: String) {
        mainHandler.post {
            runCatching {
                if (this.capsuleId == capsuleId && player != null && state == STATE_PAUSED) {
                    player?.start()
                    state = STATE_PLAYING
                    startTicker()
                    emitState()
                    return@post
                }
                releasePlayer()
                this.capsuleId = capsuleId
                val p = MediaPlayer()
                p.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build(),
                )
                p.setDataSource(path)
                player = p
                p.setOnCompletionListener {
                    state = STATE_IDLE
                    stopTicker()
                    emitState()
                    releasePlayer()
                }
                p.setOnErrorListener { _, _, _ ->
                    state = STATE_ERROR
                    stopTicker()
                    emitState()
                    releasePlayer()
                    true
                }
                p.prepare()
                p.start()
                durationMs = p.duration
                state = STATE_PLAYING
                startTicker()
                emitState()
            }.onFailure {
                state = STATE_ERROR
                emitState()
                releasePlayer()
            }
        }
    }

    fun pause() {
        mainHandler.post {
            val p = player ?: return@post
            runCatching { if (p.isPlaying) p.pause() }
            state = STATE_PAUSED
            stopTicker()
            emitState()
        }
    }

    /** 拖动 seek（§3.2）：播放/暂停态均可；idle（无播放会话）为 no-op。 */
    fun seekTo(positionMs: Int) {
        mainHandler.post {
            val p = player ?: return@post
            runCatching { p.seekTo(positionMs.coerceAtLeast(0)) }
            emitState()
        }
    }

    /** 桥/宿主销毁兜底：释放播放器并停表（不发事件）。 */
    fun release() {
        mainHandler.post { releasePlayer() }
    }

    private fun startTicker() {
        stopTicker()
        val task = object : Runnable {
            override fun run() {
                val p = player ?: return
                runCatching { emitState(positionMs = p.currentPosition) }
                if (state == STATE_PLAYING) mainHandler.postDelayed(this, TICK_MS)
            }
        }
        ticker = task
        mainHandler.postDelayed(task, TICK_MS)
    }

    private fun stopTicker() {
        ticker?.let { mainHandler.removeCallbacks(it) }
        ticker = null
    }

    private fun releasePlayer() {
        stopTicker()
        runCatching { player?.release() }
        player = null
        state = STATE_IDLE
        durationMs = 0
    }

    private fun emitState(positionMs: Int = player?.currentPosition ?: 0) {
        val id = capsuleId ?: return
        emit(
            JSONObject()
                .put("capsuleId", id)
                .put("state", state)
                .put("positionMs", positionMs.coerceAtLeast(0))
                .put("durationMs", durationMs),
        )
    }
}
