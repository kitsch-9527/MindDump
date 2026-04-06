package com.example.minddump.trigger.service.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import com.example.minddump.R
import com.example.minddump.core.common.error.ErrorCode
import com.example.minddump.feature.flashnote.ui.CapsuleOverlayContent
import com.example.minddump.feature.flashnote.ui.CapsuleOverlayUiState
import com.example.minddump.ui.theme.MindDumpTheme

class CapsuleOverlayController(
    private val service: AccessibilityService
) {
    private val windowManager: WindowManager =
        service.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var composeView: ComposeView? = null
    private val uiState = mutableStateOf(
        CapsuleOverlayUiState(traceId = "", sourceLabel = "")
    )
    private val visibleProgress = mutableStateOf(0f)
    private var pendingDetach: Runnable? = null

    fun show(traceId: String, sourceLabel: String): CapsuleOverlayShowResult {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Log.w(TAG, "show must run on main thread")
            return CapsuleOverlayShowResult.WrongThread
        }
        return try {
            pendingDetach?.let { mainHandler.removeCallbacks(it) }
            pendingDetach = null
            if (composeView != null) {
                uiState.value = CapsuleOverlayUiState(
                    traceId = traceId,
                    sourceLabel = sourceLabel,
                    noteText = "",
                    isSaving = false,
                    errorMessage = null
                )
                visibleProgress.value = 1f
                CapsuleOverlayShowResult.Success
            } else {
                attach(traceId, sourceLabel)
            }
        } catch (e: Exception) {
            Log.e(
                TAG,
                "overlay_attach_failed code=${ErrorCode.CAPSULE_OVERLAY_ATTACH_FAILED}",
                e
            )
            CapsuleOverlayShowResult.AttachFailed
        }
    }

    fun hide() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            service.mainExecutor.execute { hide() }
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
            service.mainExecutor.execute { dispose() }
            return
        }
        pendingDetach?.let { mainHandler.removeCallbacks(it) }
        pendingDetach = null
        detach()
    }

    private fun attach(traceId: String, sourceLabel: String): CapsuleOverlayShowResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.w(
                TAG,
                "overlay_unsupported_api code=${ErrorCode.CAPSULE_OVERLAY_UNSUPPORTED_API} sdk=${Build.VERSION.SDK_INT}"
            )
            return CapsuleOverlayShowResult.UnsupportedApi
        }
        val cv = ComposeView(service)
        uiState.value = CapsuleOverlayUiState(traceId = traceId, sourceLabel = sourceLabel)
        visibleProgress.value = 0f

        cv.setContent {
            MindDumpTheme {
                val state by uiState
                val progress by visibleProgress
                CapsuleOverlayContent(
                    state = state,
                    visibleProgress = progress,
                    onNoteChange = { text ->
                        uiState.value = uiState.value.copy(
                            noteText = text,
                            errorMessage = null
                        )
                    },
                    onCancel = { hide() },
                    onSave = {
                        uiState.value = uiState.value.copy(isSaving = true)
                        Toast.makeText(
                            service,
                            service.getString(R.string.flash_note_saved_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                        hide()
                    }
                )
            }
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
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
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
            Log.e(
                TAG,
                "overlay_add_security code=${ErrorCode.CAPSULE_OVERLAY_ATTACH_FAILED}",
                e
            )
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
        private const val TAG = "MindDumpCapsule"
        private const val HIDE_REMOVE_DELAY_MS = 240L
    }
}
