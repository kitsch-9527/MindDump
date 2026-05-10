package com.minddump.service.overlay

import android.accessibilityservice.AccessibilityService
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import java.io.File
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import com.minddump.service.ServiceDependencies
import com.minddump.service.TRIGGER_SOURCE_VOLUME_KEY
import com.minddump.service.flashnote.FlashNoteSessionManager
import com.minddump.service.flashnote.ui.FlashNoteOverlayContent
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class CapsuleOverlayController(
    private val service: AccessibilityService,
) {
    private val windowManager: WindowManager =
        service.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var composeView: ComposeView? = null
    private var currentTraceId: String = ""
    private var currentSource: String = TRIGGER_SOURCE_VOLUME_KEY
    private var pendingDetach: Runnable? = null
    private var cameraOutputUri: Uri? = null
    private var cameraOutputFile: File? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val capsuleRepository = ServiceDependencies.capsuleRepository
    private val sherpaVoice = SherpaOfflineVoiceCapture(service)

    private val sessionManager = FlashNoteSessionManager(
        appContext = service,
        capsuleRepository = capsuleRepository,
        sherpaVoice = sherpaVoice,
        enableOverlayAutoSave = true,
    )

    fun show(
        traceId: String = UUID.randomUUID().toString(),
        source: String = TRIGGER_SOURCE_VOLUME_KEY,
        holdAutorecordArmMs: Long = 0L,
    ): CapsuleOverlayShowResult {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Log.w(TAG, "show must run on main thread")
            return CapsuleOverlayShowResult.WrongThread
        }
        return try {
            pendingDetach?.let { mainHandler.removeCallbacks(it) }
            pendingDetach = null
            currentTraceId = traceId
            currentSource = source
            if (composeView != null) {
                pulseTriggerFeedback()
                return CapsuleOverlayShowResult.Success
            }
            val result = attach()
            if (result == CapsuleOverlayShowResult.Success) {
                pulseTriggerFeedback()
                if (holdAutorecordArmMs > 0L) {
                    scheduleVolumeHoldAutoStart(holdAutorecordArmMs)
                }
            }
            result
        } catch (e: Exception) {
            Log.e(TAG, "overlay_attach_failed", e)
            CapsuleOverlayShowResult.AttachFailed
        }
    }

    fun hide() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { hide() }
            return
        }
        if (composeView == null) return
        pendingDetach?.let { mainHandler.removeCallbacks(it) }
        // Flush any pending draft before closing
        scope.launch {
            sessionManager.flushOverlayDraftNow()
            detach()
        }
    }

    fun dispose() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dispose() }
            return
        }
        scope.cancel()
        sessionManager.dispose()
        pendingDetach?.let { mainHandler.removeCallbacks(it) }
        pendingDetach = null
        detach()
    }

    private fun performSave() {
        scope.launch {
            sessionManager.flushOverlayDraftNow()
            val error = sessionManager.errorMessage.value
            if (error == null) {
                Toast.makeText(service, "已保存", Toast.LENGTH_SHORT).show()
                hide()
            }
        }
    }

    private fun attach(): CapsuleOverlayShowResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.w(TAG, "overlay_unsupported_api sdk=${Build.VERSION.SDK_INT}")
            return CapsuleOverlayShowResult.UnsupportedApi
        }
        val cv = ComposeView(service)

        cv.setContent {
            MaterialTheme {
                val draft by sessionManager.draft.collectAsState()
                val todoRows by sessionManager.todoRows.collectAsState()
                val mediaItems by sessionManager.noteMediaItems.collectAsState()
                val errorMessage by sessionManager.errorMessage.collectAsState()
                val capsuleType by sessionManager.selectedCapsuleType.collectAsState()
                val isVoiceRecording by sessionManager.isVoiceListening.collectAsState()

                FlashNoteOverlayContent(
                    noteText = draft,
                    onNoteChange = { sessionManager.onDraftChange(it) },
                    selectedCapsuleType = capsuleType,
                    onCapsuleTypeChange = { sessionManager.onSelectedCapsuleTypeChange(it) },
                    todoRows = todoRows,
                    onTodoRowTextChange = sessionManager::onTodoRowTextChange,
                    onTodoRowToggle = sessionManager::onTodoRowToggle,
                    onAddTodoRow = sessionManager::onAddTodoRow,
                    mediaItems = mediaItems,
                    onRemoveMedia = sessionManager::onRemoveMedia,
                    isVoiceAvailable = true,
                    isVoiceRecording = isVoiceRecording,
                    onVoiceToggle = {
                        when {
                            ContextCompat.checkSelfPermission(
                                service, Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED -> sessionManager.onVoiceToggle()
                            else -> Toast.makeText(service, "需要录音权限", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onMediaPick = null,
                    onMediaCamera = null,
                    errorMessage = errorMessage,
                    onSave = { performSave() },
                    onCancel = { hide() },
                )
            }
        }

        cv.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                hide(); true
            } else false
        }

        val marginPx = (12f * service.resources.displayMetrics.density).toInt()
        val screenWidthPx = service.resources.displayMetrics.widthPixels
        val overlayWidthPx = (screenWidthPx - 2 * marginPx).coerceAtLeast(marginPx * 2)
        val params = WindowManager.LayoutParams(
            overlayWidthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = -marginPx
            y = 0
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        try {
            windowManager.addView(cv, params)
        } catch (e: SecurityException) {
            Log.e(TAG, "overlay_add_security", e)
            return CapsuleOverlayShowResult.OverlayPermissionDenied
        }
        composeView = cv
        return CapsuleOverlayShowResult.Success
    }

    private fun detach() {
        val cv = composeView ?: return
        try {
            windowManager.removeViewImmediate(cv)
        } catch (_: Exception) {
            try { windowManager.removeView(cv) } catch (_: Exception) {}
        }
        composeView = null
        pendingDetach = null
    }

    private fun scheduleVolumeHoldAutoStart(armMs: Long) {
        scope.launch {
            kotlinx.coroutines.delay(armMs)
            if (ContextCompat.checkSelfPermission(
                    service, Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                sessionManager.startVolumeHoldVoiceCapture()
            } else {
                Toast.makeText(service, "需要录音权限", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun pulseTriggerFeedback() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (service.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager)
                .defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            service.getSystemService(android.content.Context.VIBRATOR_SERVICE) as android.os.Vibrator
        }
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                android.os.VibrationEffect.createOneShot(45, android.os.VibrationEffect.DEFAULT_AMPLITUDE),
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(45)
        }
    }

    companion object {
        private const val TAG = "CapsuleOverlayCtrl"
    }
}
