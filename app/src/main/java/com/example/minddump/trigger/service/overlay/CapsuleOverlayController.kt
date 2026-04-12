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
import com.example.minddump.di.RepositoryModule
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.capsule.data.EmptyCapsuleContentException
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.ui.CapsuleOverlayContent
import com.example.minddump.feature.flashnote.ui.CapsuleOverlayFeedContent
import com.example.minddump.feature.flashnote.ui.CapsuleOverlayUiState
import com.example.minddump.feature.flashnote.ui.FlashCapsuleOverlayFeedRepository
import com.example.minddump.feature.flashnote.ui.OverlayCapsuleItem
import com.example.minddump.ui.theme.MindDumpTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class CapsuleOverlayController(
    private val service: AccessibilityService
) {
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val capsuleRepository: CapsuleRepository by lazy {
        RepositoryModule.provideCapsuleRepository(service)
    }
    private val overlayFeedRepository: FlashCapsuleOverlayFeedRepository by lazy {
        RepositoryModule.provideFlashCapsuleOverlayFeedRepository(service)
    }
    private val windowManager: WindowManager =
        service.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var composeView: ComposeView? = null
    private val uiState = mutableStateOf(
        CapsuleOverlayUiState(traceId = "", sourceLabel = "")
    )
    private val visibleProgress = mutableStateOf(0f)
    private val overlayMode = mutableStateOf(CapsuleOverlayMode.Input)
    private val overlayFeedItems = mutableStateOf<List<OverlayCapsuleItem>>(emptyList())
    private var feedCollectJob: Job? = null
    private var pendingDetach: Runnable? = null

    fun show(
        traceId: String,
        sourceLabel: String,
        mode: CapsuleOverlayMode = defaultCapsuleOverlayShowMode(),
    ): CapsuleOverlayShowResult {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Log.w(TAG, "show must run on main thread")
            return CapsuleOverlayShowResult.WrongThread
        }
        return try {
            pendingDetach?.let { mainHandler.removeCallbacks(it) }
            pendingDetach = null
            applyShowState(traceId, sourceLabel, mode)
            if (composeView != null) {
                visibleProgress.value = 1f
                CapsuleOverlayShowResult.Success
            } else {
                when (val result = attach()) {
                    CapsuleOverlayShowResult.Success -> result
                    else -> {
                        if (overlayMode.value == CapsuleOverlayMode.Feed) {
                            stopFeedCollection()
                        }
                        result
                    }
                }
            }
        } catch (e: Exception) {
            if (composeView == null && overlayMode.value == CapsuleOverlayMode.Feed) {
                stopFeedCollection()
            }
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
        saveScope.cancel()
        pendingDetach?.let { mainHandler.removeCallbacks(it) }
        pendingDetach = null
        detach()
    }

    private fun applyShowState(traceId: String, sourceLabel: String, mode: CapsuleOverlayMode) {
        overlayMode.value = mode
        when (mode) {
            CapsuleOverlayMode.Input -> {
                stopFeedCollection()
                uiState.value = CapsuleOverlayUiState(
                    traceId = traceId,
                    sourceLabel = sourceLabel,
                    noteText = "",
                    isSaving = false,
                    errorMessage = null,
                )
            }
            CapsuleOverlayMode.Feed -> {
                uiState.value = CapsuleOverlayUiState(traceId = traceId, sourceLabel = sourceLabel)
                ensureFeedCollection()
            }
        }
    }

    private fun ensureFeedCollection() {
        if (feedCollectJob?.isActive == true) return
        feedCollectJob = saveScope.launch {
            overlayFeedRepository.observeOverlayItems().collect { list ->
                overlayFeedItems.value = list
            }
        }
    }

    private fun stopFeedCollection() {
        feedCollectJob?.cancel()
        feedCollectJob = null
        overlayFeedItems.value = emptyList()
    }

    private fun performSave() {
        val snapshot = uiState.value
        if (snapshot.isSaving) return
        uiState.value = snapshot.copy(isSaving = true, errorMessage = null)
        saveScope.launch {
            val source = FlashNoteRepository.overlaySourceLabelToPersistedSource(snapshot.sourceLabel)
            val result = capsuleRepository.insertNew(
                rawContent = snapshot.noteText,
                capsuleType = snapshot.selectedCapsuleType,
                inputMethod = InputMethodValues.MANUAL,
                source = source,
            )
            if (result.isSuccess) {
                Toast.makeText(
                    service,
                    service.getString(R.string.flash_note_saved_toast),
                    Toast.LENGTH_SHORT
                ).show()
                hide()
            } else {
                val msg = when (result.exceptionOrNull()) {
                    is EmptyCapsuleContentException ->
                        service.getString(R.string.flash_note_error_empty)
                    else -> service.getString(R.string.flash_note_error_save_failed)
                }
                uiState.value = uiState.value.copy(isSaving = false, errorMessage = msg)
            }
        }
    }

    private fun attach(): CapsuleOverlayShowResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.w(
                TAG,
                "overlay_unsupported_api code=${ErrorCode.CAPSULE_OVERLAY_UNSUPPORTED_API} sdk=${Build.VERSION.SDK_INT}"
            )
            return CapsuleOverlayShowResult.UnsupportedApi
        }
        val cv = ComposeView(service)
        visibleProgress.value = 0f

        cv.setContent {
            MindDumpTheme {
                val state by uiState
                val progress by visibleProgress
                val mode by overlayMode
                val feedItems by overlayFeedItems
                when (mode) {
                    CapsuleOverlayMode.Input -> CapsuleOverlayContent(
                        state = state,
                        visibleProgress = progress,
                        onNoteChange = { text ->
                            uiState.value = uiState.value.copy(
                                noteText = text,
                                errorMessage = null
                            )
                        },
                        onCapsuleTypeChange = { type ->
                            uiState.value = uiState.value.copy(
                                selectedCapsuleType = type,
                                errorMessage = null,
                            )
                        },
                        onCancel = { hide() },
                        onSave = { performSave() },
                        onRetry = { performSave() },
                    )
                    CapsuleOverlayMode.Feed -> CapsuleOverlayFeedContent(
                        items = feedItems,
                        visibleProgress = progress,
                        onDismiss = { hide() },
                    )
                }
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
        val screenWidthPx = service.resources.displayMetrics.widthPixels
        val overlayWidthPx = (screenWidthPx - 2 * marginPx).coerceAtLeast(marginPx * 2)
        val params = WindowManager.LayoutParams(
            overlayWidthPx,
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
        stopFeedCollection()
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
