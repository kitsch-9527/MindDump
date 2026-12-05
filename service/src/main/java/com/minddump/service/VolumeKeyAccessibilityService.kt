package com.minddump.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.content.Intent
import com.minddump.core.settings.DEFAULT_LONG_PRESS_THRESHOLD_MS
import com.minddump.core.settings.DEFAULT_VOLUME_KEY_KEYBOARD_THRESHOLD_MS
import com.minddump.core.settings.MAX_LONG_PRESS_THRESHOLD_MS
import com.minddump.core.settings.MIN_LONG_PRESS_THRESHOLD_MS
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.SidebarFeedRepository
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.settings.VolumeTriggerKey
import com.minddump.core.trigger.data.VolumeSessionBus
import com.minddump.core.trigger.domain.VolumeGestureDetector
import com.minddump.core.trigger.domain.VolumeGestureEvent
import com.minddump.core.trigger.domain.VolumeHaptic
import com.minddump.service.overlay.sidebar.SmartSidebarOverlayController
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 音量键四级手势服务（17 号 M01，P1 FSM 迁移版）。
 *
 * anzhuo 保留增强：
 * - 事件时间戳漂移守卫（锁屏熄屏下 ROM 上报 eventTime 不可靠时回退 uptime）；
 * - 音量快照/恢复（长按期间压制系统音量漂移）；
 * - 长按强制检查定时器（部分 ROM 不转发 repeat DOWN）。
 */
@AndroidEntryPoint
class VolumeKeyAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Main.immediate)

    @Inject lateinit var settingsStore: TriggerSettingsStore

    @Inject lateinit var sidebarFeedRepository: SidebarFeedRepository

    /** 24 号（剪贴板落笔/复制/删除/语音播放）：面板写路径与音频路径共用全量仓库。 */
    @Inject lateinit var capsuleRepository: CapsuleRepository

    private var lastShortPressVolumeReplayUptimeMs: Long = 0L
    private val volumeRestoreHandler = Handler(Looper.getMainLooper())
    private var volumeRestoreRunnable: Runnable? = null
    private var activeVolumeSnapshot: VolumeSnapshot? = null
    private var gestureTimerRunnable: Runnable? = null
    private var settingsCollectJob: Job? = null
    private var longPressThresholdMs: Long = DEFAULT_LONG_PRESS_THRESHOLD_MS
    private var triggerKey: VolumeTriggerKey = VolumeTriggerKey.VOLUME_DOWN
    private var volumeHoldAutorecordArmMs: Long = 0L
    private var keyboardThresholdMs: Long = DEFAULT_VOLUME_KEY_KEYBOARD_THRESHOLD_MS
    private var wakeFallbackRunnable: Runnable? = null
    private var sidebarOverlay: SmartSidebarOverlayController? = null
    private val vibrator by lazy { resolveVibrator() }

    /** 音量键四级手势状态机（唯一所有者；迁移由服务 Handler 定时器驱动）。 */
    private val gestureDetector = VolumeGestureDetector(
        nowMs = { SystemClock.uptimeMillis() },
        postTimer = { delayMs -> scheduleGestureTimer(delayMs) },
        onEvent = { event -> onGestureEvent(event) },
        onHaptic = { haptic -> performHaptic(haptic) },
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ensureKeyFilterFlag()
        Log.i(TAG, "service_connected keyFilterFlagApplied")
        settingsCollectJob?.cancel()
        settingsCollectJob = scope.launch {
            settingsStore.settingsFlow.collect { settings ->
                val thresholdMs = settings.longPressThresholdMs.coerceIn(
                    MIN_LONG_PRESS_THRESHOLD_MS,
                    MAX_LONG_PRESS_THRESHOLD_MS
                )
                longPressThresholdMs = thresholdMs
                triggerKey = settings.volumeTriggerKey
                volumeHoldAutorecordArmMs = settings.volumeHoldAutorecordArmMs
                keyboardThresholdMs = settings.volumeKeyKeyboardThresholdMs
                gestureDetector.updateThresholds(
                    tKeyboard = keyboardThresholdMs,
                    tTrigger = thresholdMs,
                    tLatch = volumeHoldAutorecordArmMs,
                )
                Log.i(
                    TAG,
                    "trigger_settings_updated key=$triggerKey tTrigger=${thresholdMs}ms " +
                        "tKb=${keyboardThresholdMs}ms tLatch=${volumeHoldAutorecordArmMs}ms"
                )
            }
        }
        // 侧栏悬浮层隔离初始化：失败只禁用把手，不影响音量键 FSM（05 号 §5.7）。
        runCatching {
            SmartSidebarOverlayController(this, settingsStore, scope, sidebarFeedRepository, capsuleRepository).also {
                it.start()
                sidebarOverlay = it
            }
        }.onFailure { Log.e(TAG, "sidebar_overlay_init_failed", it) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No-op: this service currently only consumes key events.
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        runCatching { sidebarOverlay?.onConfigurationChanged() }
            .onFailure { Log.w(TAG, "sidebar_config_change_failed", it) }
    }

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // 面板打开时消费返回键；音量键仍走下方原有 FSM 分支，不受影响。
        if (sidebarOverlay?.isPanelOpen == true && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) {
                sidebarOverlay?.closePanel()
            }
            return true
        }
        if (event.keyCode != triggerKey.toKeyCode()) return super.onKeyEvent(event)
        val eventTimestampMs = resolveEventTimestampMs(event)

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                Log.d(
                    TAG,
                    "key_down keyCode=${event.keyCode} repeat=${event.repeatCount} resolvedTs=$eventTimestampMs"
                )
                if (event.repeatCount == 0) {
                    beginVolumeGestureHold()
                    gestureDetector.onKeyDown(eventTimestampMs)
                }
                // repeat DOWN 不参与迁移（状态机由定时器驱动，兼容不转发 repeat 的 ROM）
            }
            KeyEvent.ACTION_UP -> {
                Log.d(TAG, "key_up keyCode=${event.keyCode} resolvedTs=$eventTimestampMs")
                endVolumeGestureHold()
                gestureDetector.onKeyUp(eventTimestampMs)
                if (gestureDetector.consumeShortPressReplay()) {
                    Log.d(TAG, "short_press_detected replaying_volume")
                    replayVolumeIfNotDebounced()
                }
            }
            else -> Unit
        }
        return true
    }

    private fun scheduleGestureTimer(delayMs: Long) {
        cancelGestureTimer()
        if (delayMs <= 0) return
        val r = Runnable { gestureDetector.onTimer(SystemClock.uptimeMillis()) }
        gestureTimerRunnable = r
        volumeRestoreHandler.postDelayed(r, delayMs)
    }

    private fun cancelGestureTimer() {
        gestureTimerRunnable?.let { volumeRestoreHandler.removeCallbacks(it) }
        gestureTimerRunnable = null
    }

    private fun onGestureEvent(event: VolumeGestureEvent) {
        VolumeSessionBus.publish(event)
        when (event) {
            is VolumeGestureEvent.Triggered -> {
                Log.i(TAG, "gesture_triggered voice=${event.voice} traceId=${event.traceId} holdMs=${event.holdMs}")
                launchInputCard(event.traceId, voiceMode = event.voice)
            }
            is VolumeGestureEvent.KeyboardArmed -> Log.d(TAG, "gesture_keyboard_armed traceId=${event.traceId}")
            is VolumeGestureEvent.Latched -> Log.i(TAG, "gesture_latched traceId=${event.traceId}")
            is VolumeGestureEvent.KeyUp -> Log.d(
                TAG,
                "gesture_key_up traceId=${event.traceId} latched=${event.latched}"
            )
            is VolumeGestureEvent.StopTap -> Log.i(TAG, "gesture_stop_tap traceId=${event.traceId}")
        }
    }

    private fun resolveVibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as? Vibrator
        }

    private fun performHaptic(haptic: VolumeHaptic) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            when (haptic) {
                VolumeHaptic.DOWN ->
                    v.vibrate(VibrationEffect.createOneShot(20, 120))
                VolumeHaptic.KEYBOARD_ZONE ->
                    v.vibrate(VibrationEffect.createOneShot(15, 200))
                VolumeHaptic.TRIGGER ->
                    v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 30, 70, 30), -1))
                VolumeHaptic.LATCH ->
                    v.vibrate(VibrationEffect.createOneShot(60, 255))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "haptic_failed", t)
        }
    }

    /**
     * Some devices can report stale/invalid key event times while screen is off and locked.
     * Use uptime fallback so long-press duration math remains reliable.
     */
    private fun resolveEventTimestampMs(event: KeyEvent): Long {
        val nowMs = SystemClock.uptimeMillis()
        val eventTimeMs = event.eventTime
        return if (eventTimeMs in (nowMs - EVENT_TIME_MAX_DRIFT_MS)..(nowMs + EVENT_TIME_FUTURE_TOLERANCE_MS)) {
            eventTimeMs
        } else {
            nowMs
        }
    }

    /**
     * When another app is in the foreground, some ROMs still deliver volume key repeat to the
     * system even though this service returns true from [onKeyEvent]. Holding the snapshot and
     * restoring it while the key is down keeps long-press from ratcheting volume down.
     */
    private fun beginVolumeGestureHold() {
        endVolumeGestureHold()
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        activeVolumeSnapshot = VolumeSnapshot.capture(am)
        val r = object : Runnable {
            override fun run() {
                if (activeVolumeSnapshot == null) return
                val snap = activeVolumeSnapshot ?: return
                restoreVolumeIfDrifted(am, snap)
                volumeRestoreHandler.postDelayed(this, VOLUME_RESTORE_INTERVAL_MS)
            }
        }
        volumeRestoreRunnable = r
        volumeRestoreHandler.post(r)
    }

    private fun endVolumeGestureHold() {
        volumeRestoreRunnable?.let { volumeRestoreHandler.removeCallbacks(it) }
        volumeRestoreRunnable = null
        activeVolumeSnapshot = null
    }

    private fun replayVolumeIfNotDebounced() {
        val now = SystemClock.uptimeMillis()
        if (now - lastShortPressVolumeReplayUptimeMs < SHORT_PRESS_VOLUME_DEBOUNCE_MS) return
        lastShortPressVolumeReplayUptimeMs = now
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val direction = when (triggerKey) {
            VolumeTriggerKey.VOLUME_DOWN -> AudioManager.ADJUST_LOWER
            VolumeTriggerKey.VOLUME_UP -> AudioManager.ADJUST_RAISE
        }
        audioManager.adjustSuggestedStreamVolume(
            direction,
            AudioManager.USE_DEFAULT_STREAM_TYPE,
            AudioManager.FLAG_SHOW_UI
        )
    }

    override fun onDestroy() {
        Log.w(TAG, "service_destroyed")
        settingsCollectJob?.cancel()
        runCatching { sidebarOverlay?.stop() }
            .onFailure { Log.w(TAG, "sidebar_overlay_stop_failed", it) }
        sidebarOverlay = null
        cancelGestureTimer()
        gestureDetector.cancelCurrentPress()
        cancelWakeFallbackCheck()
        endVolumeGestureHold()
        if (instance === this) {
            instance = null
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureKeyFilterFlag() {
        val info = serviceInfo ?: return
        if (info.flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS != 0) {
            Log.i(TAG, "key_filter_flag_already_enabled")
            return
        }
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        serviceInfo = info
        Log.i(TAG, "key_filter_flag_enabled_dynamically")
    }

    /**
     * 音量键统一落 SPA Capture（MainActivity 的 ACTION_CAPTURE），不再启动原生 Compose 浮层。
     * 启动失败回退唤醒通知。
     *
     * [voiceMode] = true：语音模式（SPA 侧立即开始录音）；
     * false：键盘输入模式（FSM KB_ARMED 后松手）。
     */
    private fun launchInputCard(traceId: String, voiceMode: Boolean) {
        // 音量键优先：无障碍面板会盖住输入泡，先关闭（05 号 §5.7.3）。
        runCatching { sidebarOverlay?.closePanel() }
        val resolvedTraceId = traceId.ifBlank { UUID.randomUUID().toString() }
        val intent = Intent(ACTION_CAPTURE).apply {
            setPackage(packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_VOLUME_KEY)
            putExtra(EXTRA_TRIGGER_TRACE_ID, resolvedTraceId)
            putExtra(
                EXTRA_CAPTURE_MODE,
                if (voiceMode) CAPTURE_MODE_VOICE else CAPTURE_MODE_KEYBOARD,
            )
            // 端到端打点零点：宿主各阶段（onCreate/开麦/WebView/webReady）按此起算（CapturePerf）。
            putExtra(EXTRA_TRIGGER_EVENT_UPTIME_MS, SystemClock.uptimeMillis())
        }
        try {
            Log.i(TAG, "launch_spa_capture start traceId=$resolvedTraceId voiceMode=$voiceMode")
            startActivity(intent)
            scheduleWakeFallbackCheck(resolvedTraceId)
        } catch (_: Exception) {
            Log.w(TAG, "launch_spa_capture_failed traceId=$resolvedTraceId; showing fallback")
            TriggerNotificationEntry.showWakeFallback(this, resolvedTraceId)
        }
    }

    private fun scheduleWakeFallbackCheck(traceId: String) {
        cancelWakeFallbackCheck()
        val r = Runnable {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isInteractive) {
                Log.w(TAG, "screen_still_off_after_launch traceId=$traceId; posting wake fallback")
                TriggerNotificationEntry.showWakeFallback(this, traceId)
            }
        }
        wakeFallbackRunnable = r
        volumeRestoreHandler.postDelayed(r, WAKE_FALLBACK_CHECK_DELAY_MS)
    }

    private fun cancelWakeFallbackCheck() {
        wakeFallbackRunnable?.let { volumeRestoreHandler.removeCallbacks(it) }
        wakeFallbackRunnable = null
    }

    companion object {
        private const val TAG = "VolumeKeyA11yService"
        private const val SHORT_PRESS_VOLUME_DEBOUNCE_MS = 100L
        private const val VOLUME_RESTORE_INTERVAL_MS = 50L
        private const val EVENT_TIME_MAX_DRIFT_MS = 60_000L
        private const val EVENT_TIME_FUTURE_TOLERANCE_MS = 5_000L
        private const val WAKE_FALLBACK_CHECK_DELAY_MS = 900L

        @Volatile
        var instance: VolumeKeyAccessibilityService? = null
            private set
    }
}

@Suppress("DEPRECATION")
private data class VolumeSnapshot(
    val music: Int,
    val ring: Int,
    val notification: Int,
    val alarm: Int,
    val voiceCall: Int,
    val system: Int
) {
    companion object {
        fun capture(am: AudioManager): VolumeSnapshot =
            VolumeSnapshot(
                music = am.getStreamVolume(AudioManager.STREAM_MUSIC),
                ring = am.getStreamVolume(AudioManager.STREAM_RING),
                notification = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION),
                alarm = am.getStreamVolume(AudioManager.STREAM_ALARM),
                voiceCall = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL),
                system = am.getStreamVolume(AudioManager.STREAM_SYSTEM)
            )
    }
}

@SuppressLint("deprecation")
@Suppress("DEPRECATION")
private fun restoreVolumeIfDrifted(am: AudioManager, s: VolumeSnapshot) {
    val flags = 0
    try {
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != s.music) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, s.music, flags)
        }
        if (am.getStreamVolume(AudioManager.STREAM_RING) != s.ring) {
            am.setStreamVolume(AudioManager.STREAM_RING, s.ring, flags)
        }
        if (am.getStreamVolume(AudioManager.STREAM_NOTIFICATION) != s.notification) {
            am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, s.notification, flags)
        }
        if (am.getStreamVolume(AudioManager.STREAM_ALARM) != s.alarm) {
            am.setStreamVolume(AudioManager.STREAM_ALARM, s.alarm, flags)
        }
        if (am.getStreamVolume(AudioManager.STREAM_VOICE_CALL) != s.voiceCall) {
            am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, s.voiceCall, flags)
        }
        if (am.getStreamVolume(AudioManager.STREAM_SYSTEM) != s.system) {
            am.setStreamVolume(AudioManager.STREAM_SYSTEM, s.system, flags)
        }
    } catch (t: Throwable) {
        Log.w("VolumeKeyA11yService", "volume_restore_failed", t)
    }
}
