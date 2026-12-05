package com.example.minddump.trigger.data

import com.example.minddump.core.model.CaptureIntent
import com.example.minddump.core.model.TriggerSource
import com.example.minddump.app.navigation.TRIGGER_SOURCE_APP_SHORTCUT_PANEL
import com.example.minddump.trigger.domain.CapsuleDetailOpenRequest
import com.example.minddump.trigger.domain.TriggerRouter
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
            traceId = traceId
        )
    }

    override fun consumeCurrentIntent() {
        _latestIntent.value = null
    }

    override fun requestOpenCapsuleDetail(capsuleId: Long, openInPreview: Boolean) {
        _pendingCapsuleDetailRequest.value = CapsuleDetailOpenRequest(
            capsuleId = capsuleId,
            openInPreview = openInPreview,
        )
    }

    override fun consumePendingCapsuleDetail() {
        _pendingCapsuleDetailRequest.value = null
    }
}
