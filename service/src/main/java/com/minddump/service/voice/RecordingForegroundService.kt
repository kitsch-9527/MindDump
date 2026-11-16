package com.minddump.service.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * N3（GAP-1 / 17 号 N1·R-02）：会议长录音前台服务（foregroundServiceType=microphone）。
 * 常驻通知 = 计时 + 结束按钮；从【可见 UI】启动（Android 14 后台启动限制）。
 * 骨架版：仅生命周期 + 通知；AudioRecord 会话接入 VoiceSessionManager（M03）时补齐。
 */
class RecordingForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> startAsForeground()
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "会议录制", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
            )
        }
        val notification: Notification =
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now) // 品牌图标随 N5 批次替换
                .setContentTitle("会议录制中")
                .setContentText("00:00 · 点按结束")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL_ID = "minddump_meeting_recording"
        private const val NOTIFICATION_ID = 4201
        const val ACTION_STOP = "com.minddump.service.action.STOP_MEETING_RECORDING"

        /** 从可见 UI（泡/详情）启动会议长录（Android 14 要求前台启动）。 */
        fun start(context: Context) {
            context.startForegroundService(Intent(context, RecordingForegroundService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, RecordingForegroundService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
