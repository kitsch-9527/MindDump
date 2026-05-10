package com.minddump.core.sync.core

import com.minddump.core.settings.FnsSyncMode
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.sync.FnsSyncLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Debounced push when NOTE capsules change ([CapsuleRepository] calls [scheduleDebouncedPush]).
 * Honors [FnsSyncMode.REALTIME_WS] and [FnsSyncMode.HYBRID]; skips [FnsSyncMode.REST_ONLY] and when
 * FNS is disabled or config is incomplete.
 */
class FnsRealtimeSyncScheduler(
    private val settingsStore: TriggerSettingsStore,
    private val orchestrator: FnsSyncOrchestrator,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val debounceLock = Any()
    private var debouncedPushJob: Job? = null

    fun scheduleDebouncedPush() {
        val debounceId = FnsSyncLog.newSyncRunId()
        FnsSyncLog.v("rt[$debounceId] scheduleDebouncedPush: reschedule (cancel prior job if any)")
        synchronized(debounceLock) {
            debouncedPushJob?.cancel()
            debouncedPushJob =
                scope.launch {
                    FnsSyncLog.v("rt[$debounceId] debounce_job started delayMs=$DEBOUNCE_MS")
                    delay(DEBOUNCE_MS)
                    FnsSyncLog.i("rt[$debounceId] debounce_job fired reading settings")
                    val settings = runCatching { settingsStore.settingsFlow.first() }.getOrNull()
                    if (settings == null) {
                        FnsSyncLog.w("rt[$debounceId] skip reason=settings_flow_null_or_failed")
                        return@launch
                    }
                    if (!settings.enableFnsSync) {
                        FnsSyncLog.i("rt[$debounceId] skip reason=fns_disabled")
                        return@launch
                    }
                    if (settings.syncMode == FnsSyncMode.REST_ONLY) {
                        FnsSyncLog.i(
                            "rt[$debounceId] skip reason=sync_mode_rest_only mode=${settings.syncMode}",
                        )
                        return@launch
                    }
                    if (settings.fnsServerUrl.isBlank() ||
                        settings.fnsVault.isBlank() ||
                        settings.fnsToken.isBlank()
                    ) {
                        FnsSyncLog.i(
                            "rt[$debounceId] skip reason=fns_config_incomplete " +
                                "urlBlank=${settings.fnsServerUrl.isBlank()} " +
                                "vaultBlank=${settings.fnsVault.isBlank()} " +
                                "tokenBlank=${settings.fnsToken.isBlank()}",
                        )
                        return@launch
                    }
                    FnsSyncLog.i(
                        "rt[$debounceId] invoking syncNow after debounce mode=${settings.syncMode}",
                    )
                    val result = orchestrator.syncNow()
                    FnsSyncLog.i("rt[$debounceId] syncNow finished result=$result")
                }
        }
    }

    private companion object {
        private const val DEBOUNCE_MS = 1_500L
    }
}
