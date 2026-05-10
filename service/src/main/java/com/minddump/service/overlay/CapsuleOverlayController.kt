package com.minddump.service.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.local.InputMethodValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Simplified overlay controller. This runs in the accessibility service process
 * and shows a [TYPE_ACCESSIBILITY_OVERLAY] window with a single text input,
 * capsule type picker, save/voice/cancel buttons.
 *
 * No todo rows, no feed mode, no complex state management.
 */
class CapsuleOverlayController(
    private val service: AccessibilityService,
    private val capsuleRepository: CapsuleRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val windowManager: WindowManager =
        service.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var composeView: ComposeView? = null
    private val uiState = mutableStateOf(CapsuleOverlayUiState())
    private val visibleProgress = mutableStateOf(0f)
    private var pendingDetach: Runnable? = null
    private var currentTraceId: String = ""
    private var currentSource: String = ""

    fun show(
        traceId: String = UUID.randomUUID().toString(),
        source: String = TRIGGER_SOURCE_VOLUME_KEY,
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
            uiState.value = CapsuleOverlayUiState()
            if (composeView != null) {
                visibleProgress.value = 1f
                CapsuleOverlayShowResult.Success
            } else {
                attach()
            }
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
        visibleProgress.value = 0f
        pendingDetach?.let { mainHandler.removeCallbacks(it) }
        val run = Runnable { detach() }
        pendingDetach = run
        mainHandler.postDelayed(run, HIDE_REMOVE_DELAY_MS)
    }

    fun dispose() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dispose() }
            return
        }
        scope.cancel()
        pendingDetach?.let { mainHandler.removeCallbacks(it) }
        pendingDetach = null
        detach()
    }

    private fun performSave() {
        val snapshot = uiState.value
        if (snapshot.isSaving) return
        uiState.value = snapshot.copy(isSaving = true, errorMessage = null)
        scope.launch {
            val text = uiState.value.noteText.trim()
            if (text.isBlank()) {
                uiState.value = uiState.value.copy(
                    isSaving = false,
                    errorMessage = "内容不能为空",
                )
                return@launch
            }
            val result = capsuleRepository.insertNew(
                rawContent = text,
                capsuleType = uiState.value.selectedCapsuleType,
                inputMethod = InputMethodValues.MANUAL,
                source = currentSource,
            )
            if (result.isSuccess) {
                hide()
            } else {
                uiState.value = uiState.value.copy(
                    isSaving = false,
                    errorMessage = "保存失败",
                )
            }
        }
    }

    private fun attach(): CapsuleOverlayShowResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.w(TAG, "overlay_unsupported_api sdk=${Build.VERSION.SDK_INT}")
            return CapsuleOverlayShowResult.UnsupportedApi
        }
        val cv = ComposeView(service)
        visibleProgress.value = 0f

        cv.setContent {
            val state by uiState
            val progress by visibleProgress
            CapsuleOverlayContent(
                state = state,
                visibleProgress = progress,
                onNoteChange = { text ->
                    uiState.value = uiState.value.copy(
                        noteText = text,
                        errorMessage = null,
                    )
                },
                onCapsuleTypeChange = { type ->
                    uiState.value = uiState.value.copy(
                        selectedCapsuleType = type,
                        errorMessage = null,
                    )
                },
                onSave = { performSave() },
                onCancel = { hide() },
                onVoice = {
                    // Stub: voice recording to be integrated later
                    uiState.value = uiState.value.copy(isVoiceRecording = !uiState.value.isVoiceRecording)
                },
            )
        }

        cv.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                hide()
                true
            } else {
                false
            }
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
        cv.post { visibleProgress.value = 1f }
        return CapsuleOverlayShowResult.Success
    }

    private fun detach() {
        val cv = composeView ?: return
        try {
            windowManager.removeViewImmediate(cv)
        } catch (_: Exception) {
            try {
                windowManager.removeView(cv)
            } catch (_: Exception) {
            }
        }
        composeView = null
        pendingDetach = null
    }

    companion object {
        private const val TAG = "CapsuleOverlayCtrl"
        private const val HIDE_REMOVE_DELAY_MS = 240L
        private const val TRIGGER_SOURCE_VOLUME_KEY = "volume_key"
    }
}
