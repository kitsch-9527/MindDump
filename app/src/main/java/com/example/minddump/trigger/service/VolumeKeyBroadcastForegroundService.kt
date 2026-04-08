package com.example.minddump.trigger.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.minddump.R
import com.example.minddump.app.navigation.EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity
import java.util.UUID
import kotlin.math.abs

/**
 * ROM compatibility test path:
 * listen to volume changes in a foreground service while screen is off.
 */
class VolumeKeyBroadcastForegroundService : Service() {
    private val audioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    private val powerManager by lazy { getSystemService(Context.POWER_SERVICE) as PowerManager }
    private var receiverRegistered: Boolean = false
    private var lastEventUptimeMs: Long = 0L
    private var burstCount: Int = 0
    private var suppressUntilUptimeMs: Long = 0L
    private var lastTriggerUptimeMs: Long = 0L

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_VOLUME_CHANGED) return
            val now = SystemClock.uptimeMillis()
            if (now < suppressUntilUptimeMs) return
            if (now - lastTriggerUptimeMs < TRIGGER_COOLDOWN_MS) return
            if (powerManager.isInteractive) return

            val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
            val currentVolume = intent.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, -1)
            val prevVolume = intent.getIntExtra(EXTRA_PREV_VOLUME_STREAM_VALUE, -1)
            if (!isSupportedStream(streamType) || currentVolume < 0 || prevVolume < 0) return

            val step = abs(currentVolume - prevVolume)
            if (step != 1) return

            if (now - lastEventUptimeMs > BURST_WINDOW_MS) {
                burstCount = 0
            }
            burstCount += 1
            lastEventUptimeMs = now

            if (burstCount < BURST_TRIGGER_COUNT) return
            burstCount = 0
            lastTriggerUptimeMs = now

            // Keep real volume stable when using volume keys as trigger gesture.
            suppressUntilUptimeMs = now + SELF_RESTORE_SUPPRESS_MS
            safelyRestoreVolume(streamType, prevVolume)
            launchQuickNote(traceId = UUID.randomUUID().toString())
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        startForeground(NOTIFICATION_ID, buildForegroundNotification())
        registerVolumeReceiver()
        Log.i(TAG, "foreground_volume_receiver_started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterVolumeReceiver()
        running = false
        Log.w(TAG, "foreground_volume_receiver_stopped")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerVolumeReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter(ACTION_VOLUME_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(volumeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(volumeReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun unregisterVolumeReceiver() {
        if (!receiverRegistered) return
        runCatching { unregisterReceiver(volumeReceiver) }
        receiverRegistered = false
    }

    private fun safelyRestoreVolume(streamType: Int, prevVolume: Int) {
        runCatching {
            audioManager.setStreamVolume(streamType, prevVolume, 0)
        }.onFailure {
            Log.w(TAG, "restore_volume_failed stream=$streamType", it)
        }
    }

    private fun launchQuickNote(traceId: String) {
        val intent = Intent(this, FlashNoteOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_VOLUME_KEY)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId)
            putExtra(EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT, true)
        }
        try {
            Log.i(TAG, "volume_broadcast_triggered traceId=$traceId")
            startActivity(intent)
        } catch (_: Exception) {
            TriggerNotificationEntry.showWakeFallback(this, traceId)
        }
    }

    private fun buildForegroundNotification(): Notification {
        ensureChannel()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.volume_fg_service_title))
            .setContentText(getString(R.string.volume_fg_service_content))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.volume_fg_service_channel),
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
    }

    private fun isSupportedStream(streamType: Int): Boolean =
        streamType == AudioManager.STREAM_MUSIC ||
            streamType == AudioManager.STREAM_RING ||
            streamType == AudioManager.STREAM_NOTIFICATION

    companion object {
        private const val TAG = "VolumeFgTriggerService"
        private const val CHANNEL_ID = "minddump_volume_fg_trigger"
        private const val NOTIFICATION_ID = 1010
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        private const val EXTRA_PREV_VOLUME_STREAM_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"
        private const val BURST_WINDOW_MS = 900L
        private const val BURST_TRIGGER_COUNT = 3
        private const val SELF_RESTORE_SUPPRESS_MS = 300L
        private const val TRIGGER_COOLDOWN_MS = 2_500L
        @Volatile
        private var running: Boolean = false

        fun isRunning(): Boolean = running

        fun start(context: Context) {
            val startIntent = Intent(context, VolumeKeyBroadcastForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(startIntent)
            } else {
                context.startService(startIntent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VolumeKeyBroadcastForegroundService::class.java))
        }

        fun openBatteryOptimizationSettings(activity: Activity) {
            val packageName = activity.packageName
            val pm = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || pm.isIgnoringBatteryOptimizations(packageName)) {
                activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                return
            }
            val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = android.net.Uri.parse("package:$packageName")
            }
            runCatching { activity.startActivity(requestIntent) }
                .onFailure {
                    activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
        }
    }
}
