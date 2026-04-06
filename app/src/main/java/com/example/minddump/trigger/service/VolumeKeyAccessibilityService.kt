package com.example.minddump.trigger.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.example.minddump.R
import com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.trigger.data.VolumeKeyTriggerManager
import com.example.minddump.trigger.service.overlay.CapsuleOverlayController
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class VolumeKeyAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Main.immediate)
    private val triggerManager = VolumeKeyTriggerManager()
    private val capsuleOverlayController by lazy { CapsuleOverlayController(this) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        ensureKeyFilterFlag()
        scope.launch {
            triggerManager.events.collect { event ->
                AccessibilityEventBridge.publish(event)
                launchInputCard(event.traceId)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No-op: this service currently only consumes key events.
    }

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return super.onKeyEvent(event)

        when (event.action) {
            KeyEvent.ACTION_DOWN -> triggerManager.onPressStart(event.eventTime)
            KeyEvent.ACTION_UP -> triggerManager.onPressEnd(event.eventTime)
            else -> Unit
        }
        // Keep native short-press volume behavior; only listen for long-press timing.
        return false
    }

    override fun onDestroy() {
        capsuleOverlayController.dispose()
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
        val showed = capsuleOverlayController.show(
            traceId = resolvedTraceId,
            sourceLabel = TRIGGER_SOURCE_VOLUME_KEY
        )
        if (!showed) {
            Toast.makeText(
                this,
                getString(R.string.capsule_overlay_attach_failed),
                Toast.LENGTH_SHORT
            ).show()
            launchFlashNoteOverlayActivity(resolvedTraceId)
        }
    }

    /** Fallback when the accessibility overlay capsule cannot be shown (API or ROM). */
    private fun launchFlashNoteOverlayActivity(traceId: String) {
        val intent = Intent(this, FlashNoteOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_VOLUME_KEY)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            TriggerNotificationEntry.show(this)
        }
    }
}
