package com.example.minddump.trigger.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity
import com.example.minddump.app.navigation.EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.settings.DEFAULT_LONG_PRESS_THRESHOLD_MS
import com.example.minddump.settings.MAX_LONG_PRESS_THRESHOLD_MS
import com.example.minddump.settings.MIN_LONG_PRESS_THRESHOLD_MS
import com.example.minddump.settings.TriggerSettingsStore
import com.example.minddump.settings.VolumeTriggerKey
import com.example.minddump.trigger.data.VolumeKeyTriggerManager
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class VolumeKeyAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Main.immediate)
    private val settingsStore by lazy { TriggerSettingsStore(this) }
    private val triggerManager = VolumeKeyTriggerManager()
    private var lastShortPressVolumeReplayUptimeMs: Long = 0L
    private val volumeRestoreHandler = Handler(Looper.getMainLooper())
    private var volumeRestoreRunnable: Runnable? = null
    private var activeVolumeSnapshot: VolumeSnapshot? = null
    private var longPressCheckRunnable: Runnable? = null
    private var triggerKeyPressed: Boolean = false
    private var eventCollectJob: Job? = null
    private var settingsCollectJob: Job? = null
    private var longPressThresholdMs: Long = DEFAULT_LONG_PRESS_THRESHOLD_MS
    private var triggerKey: VolumeTriggerKey = VolumeTriggerKey.VOLUME_DOWN

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ensureKeyFilterFlag()
        eventCollectJob?.cancel()
        eventCollectJob = scope.launch {
            triggerManager.events.collect { event ->
                try {
                    launchInputCard(event.traceId)
                } catch (t: Throwable) {
                    Log.e(TAG, "volume_trigger_handling_failed", t)
                }
            }
        }
        settingsCollectJob?.cancel()
        settingsCollectJob = scope.launch {
            settingsStore.settingsFlow.collect { settings ->
                val thresholdMs = settings.longPressThresholdMs.coerceIn(
                    MIN_LONG_PRESS_THRESHOLD_MS,
                    MAX_LONG_PRESS_THRESHOLD_MS
                )
                longPressThresholdMs = thresholdMs
                triggerKey = settings.volumeTriggerKey
                triggerManager.updateLongPressThresholdMs(thresholdMs)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No-op: this service currently only consumes key events.
    }

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != triggerKey.toKeyCode()) return super.onKeyEvent(event)

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    beginVolumeGestureHold()
                    triggerKeyPressed = true
                    scheduleLongPressCheck()
                }
                triggerManager.onPressStart(event.eventTime)
            }
            KeyEvent.ACTION_UP -> {
                triggerKeyPressed = false
                cancelLongPressCheck()
                endVolumeGestureHold()
                if (triggerManager.onPressEnd(event.eventTime)) {
                    replayVolumeIfNotDebounced()
                }
            }
            else -> Unit
        }
        return true
    }

    /**
     * Some ROMs do not forward repeated key-down callbacks to accessibility services when another
     * app is foreground. Use a timer to force one long-press check after threshold.
     */
    private fun scheduleLongPressCheck() {
        cancelLongPressCheck()
        val r = Runnable {
            if (!triggerKeyPressed) return@Runnable
            triggerManager.onPressStart(SystemClock.uptimeMillis())
        }
        longPressCheckRunnable = r
        volumeRestoreHandler.postDelayed(r, longPressThresholdMs)
    }

    private fun cancelLongPressCheck() {
        longPressCheckRunnable?.let { volumeRestoreHandler.removeCallbacks(it) }
        longPressCheckRunnable = null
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
        eventCollectJob?.cancel()
        settingsCollectJob?.cancel()
        cancelLongPressCheck()
        endVolumeGestureHold()
        if (instance === this) {
            instance = null
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureKeyFilterFlag() {
        val info = serviceInfo ?: return
        if (info.flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS != 0) return
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        serviceInfo = info
    }

    private fun launchInputCard(traceId: String) {
        val resolvedTraceId = traceId.ifBlank { UUID.randomUUID().toString() }
        // Current requirement prioritizes reliable wake-up in any foreground scenario.
        launchFlashNoteOverlayActivity(resolvedTraceId, overlayFallback = false)
    }

    /** Fallback when the accessibility overlay capsule cannot be shown (API or ROM). */
    private fun launchFlashNoteOverlayActivity(traceId: String, overlayFallback: Boolean = false) {
        val intent = Intent(this, FlashNoteOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_VOLUME_KEY)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId)
            putExtra(EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT, overlayFallback)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            TriggerNotificationEntry.show(this)
        }
    }

    companion object {
        private const val TAG = "VolumeKeyA11yService"
        private const val SHORT_PRESS_VOLUME_DEBOUNCE_MS = 100L
        private const val VOLUME_RESTORE_INTERVAL_MS = 50L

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
