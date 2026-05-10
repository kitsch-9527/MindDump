package com.minddump.core.trigger.data

import com.minddump.core.domain.CaptureIntent
import com.minddump.core.domain.TriggerSource
import com.minddump.core.trigger.domain.CapsuleDetailOpenRequest
import com.minddump.core.trigger.domain.TriggerRouter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TriggerRouterImpl : TriggerRouter {
    private val _latestIntent = MutableStateFlow<CaptureIntent?>(null)
    override val latestIntent: StateFlow<CaptureIntent?> = _latestIntent.asStateFlow()

    private val _pendingCapsuleDetailRequest = MutableStateFlow<CapsuleDetailOpenRequest?>(null)
    override val pendingCapsuleDetailRequest: StateFlow<CapsuleDetailOpenRequest?> =
        _pendingCapsuleDetailRequest.asStateFlow()

    override fun routeFromTrigger(source: String, traceId: String) {
        val resolvedSource = when (source) {
            "volume_key" -> TriggerSource.VOLUME_KEY
            "tile" -> TriggerSource.TILE
            "notification" -> TriggerSource.NOTIFICATION
            TRIGGER_SOURCE_APP_SHORTCUT_PANEL -> TriggerSource.APP_SHORTCUT_PANEL
            else -> TriggerSource.NOTIFICATION
        }
        _latestIntent.value = CaptureIntent(
            source = resolvedSource,
            traceId = traceId,
            text = "",
            capsuleType = "",
        )
    }

    override fun consumeCurrentIntent() {
        _latestIntent.value = null
    }

    override fun requestOpenCapsuleDetail(capsuleId: String) {
        _pendingCapsuleDetailRequest.value = CapsuleDetailOpenRequest(
            capsuleId = capsuleId,
        )
    }

    override fun consumePendingCapsuleDetail() {
        _pendingCapsuleDetailRequest.value = null
    }

    companion object {
        private const val TRIGGER_SOURCE_APP_SHORTCUT_PANEL = "app_shortcut_panel"
    }
}
