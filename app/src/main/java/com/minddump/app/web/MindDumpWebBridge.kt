package com.minddump.app.web

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.CapsuleSaveDraft
import com.minddump.core.data.CapsuleSaveOutcome
import com.minddump.core.data.CapsuleSaveConflictException
import com.minddump.core.data.MediaDraft
import com.minddump.core.data.OverlayDataEvents
import com.minddump.core.data.todo.TaskLines
import com.minddump.core.data.todo.TodoCapsuleNotOrangeException
import com.minddump.core.data.local.CapsuleListItemRow
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.domain.FlashCapsule
import com.minddump.core.settings.MAX_LONG_PRESS_THRESHOLD_MS
import com.minddump.core.settings.MAX_VOLUME_HOLD_AUTORECORD_ARM_MS
import com.minddump.core.settings.MAX_VOLUME_KEY_KEYBOARD_THRESHOLD_MS
import com.minddump.core.settings.MIN_LONG_PRESS_THRESHOLD_MS
import com.minddump.core.settings.MIN_VOLUME_KEY_KEYBOARD_THRESHOLD_MS
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.settings.VolumeTriggerKey
import com.minddump.core.trigger.data.VolumeSessionBus
import com.minddump.core.trigger.domain.VolumeGestureEvent
import com.minddump.core.voice.SherpaOnnxModelInstaller
import com.minddump.core.voice.VoiceCapture
import com.minddump.core.voice.WindowedStreamDecoder
import com.minddump.core.voice.VoicePcmHelper
import com.minddump.app.permission.PermissionRequestHost
import com.minddump.service.settings.AndroidPermissionProbes
import com.minddump.service.settings.PermissionAction
import com.minddump.service.settings.PermissionId
import com.minddump.service.settings.PermissionSettingsNavigator
import com.minddump.service.settings.PermissionStatusReader
import com.minddump.service.settings.RuntimePermissionHistory
import com.minddump.service.ACTION_CAPTURE
import com.minddump.service.CAPTURE_MODE_VOICE
import com.minddump.service.EXTRA_CAPTURE_MODE
import com.minddump.service.EXTRA_TRIGGER_EVENT_UPTIME_MS
import com.minddump.service.EXTRA_TRIGGER_TRACE_ID
import com.minddump.app.navigation.EXTRA_TRIGGER_SOURCE as EXTRA_TRIGGER_SOURCE_NAV
import com.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Model installation state, surfaced via [MindDumpWebBridge.modelInstallState]
 * and rendered by the install overlay in [MindDumpWebView].
 */
sealed class ModelInstallState {
    /** Initial state before any check. */
    object Idle : ModelInstallState()
    /** Model already installed on disk, no extraction needed. */
    object NotNeeded : ModelInstallState()
    /** Extraction in progress. */
    data class Installing(val progress: Float) : ModelInstallState()
    /** Extraction failed. */
    data class Failed(val error: String) : ModelInstallState()
    /** Extraction completed successfully. */
    object Complete : ModelInstallState()
}

/**
 * Bridge v2（17 号 M12 / 03 号 §8 目标契约，迁移自主仓已验证实现）：
 * - 单一 `rpc(json)` 异步入口：`{id, method, params}` → `window.__mdBridgeResult(id, json)`
 *   回填 Promise；处理全程 IO 协程，JS 线程零阻塞。
 * - `webReady` 握手（R-08）：Native 缓存 `trigger`/`dataChanged` 事件直至握手后按序重放。
 * - 事件目录：`trigger` / `dataChanged{reason,capsuleIds?,dates?}` / `voicePartial`
 *   / `voiceLevel` / `voiceFinal` / `voiceError` / `mediaPicked` / `modelInstallProgress`。
 * - 保留 anzhuo 已验证的语音模型自动安装状态机（[modelInstallState] +
 *   [retryInstall]/[skipInstall]，安装浮层消费）。
 * - 旧版 39 个平铺 `@JavascriptInterface` 方法已随 SPA v2 整体替换删除（前端
 *   native.ts 只经 rpc 调用）。
 */
@Singleton
class MindDumpWebBridge @Inject constructor(
    private val settingsStore: TriggerSettingsStore,
    @ApplicationContext private val context: Context,
    private val capsuleRepository: CapsuleRepository,
    private val permissionStatusReader: PermissionStatusReader,
    private val permissionSettingsNavigator: PermissionSettingsNavigator,
    val runtimePermissionHistory: RuntimePermissionHistory,
    private val sherpaVoiceCapture: VoiceCapture? = null,
) {
    private val modelInstaller = SherpaOnnxModelInstaller(context)

    companion object {
        private const val TAG = "MindDumpWebBridge"
        private const val MAX_BUFFERED_EVENTS = 32
        private const val LIST_PREVIEW_MAX_CHARS = 200
        private const val PERMISSION_REQUEST_TIMEOUT_MS = 60_000L
        private const val LAST_FINAL_FRESH_MS = 30_000L
        /** 引擎空闲卸载 TTL：Release 5 分钟；Debug 60s（便于实体机 meminfo 验证）。 */
        private const val ENGINE_IDLE_UNLOAD_RELEASE_MS = 5 * 60_000L
        private const val ENGINE_IDLE_UNLOAD_DEBUG_MS = 60_000L
        private val EVENT_BUFFERING_WHITE_LIST = setOf(
            "trigger",
            "dataChanged",
            "openRoute",
            "appResume",
            "voiceFinal",
            "voiceError",
            "volumeSession",
        )
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rpcCounter = AtomicLong(0)

    private val _modelInstallState = MutableStateFlow<ModelInstallState>(ModelInstallState.Idle)
    val modelInstallState: StateFlow<ModelInstallState> = _modelInstallState.asStateFlow()

    // ── 宿主原生录音 HUD（语音先于 UI）─────────────────────────────────────────
    // SPA 就绪前 Compose 层直接消费拾音态/电平（语音引擎缓冲的窗口期可见「正在录音」）。
    // 录音态取底层 isRecording（麦克风真实开合，含 SPA 路径），电平直通拾音线程 StateFlow
    // （~25Hz，不依赖任何通道握手）。

    private val _hudIdleRecording = MutableStateFlow(false)
    private val _hudIdleLevel = MutableStateFlow(0f)

    /** 当前是否有活跃录音会话（触发路径与 SPA 路径同源）。 */
    val voiceHudRecording: StateFlow<Boolean>
        get() = sherpaVoiceCapture?.isRecording ?: _hudIdleRecording

    /** 归一化电平 [0,1]（拾音线程 ~25Hz 直通）。 */
    val voiceHudLevel: StateFlow<Float>
        get() = sherpaVoiceCapture?.audioLevel ?: _hudIdleLevel

    init {
        // 23 号 §3.4/P1-3：service 进程勾掉待办 → OverlayDataEvents → SPA 增量刷新。
        // W5 载荷 {reason:"todo", capsuleIds}（reason 值域追加，α4 载荷语义复用）；
        // 无 SPA 打开时事件随通道为空丢弃（R7），重开由 Room 查询兜底。
        scope.launch {
            OverlayDataEvents.todoChanged.collect { changes ->
                // 25 号 §6.6：按胶囊分组，补全 dates（首页按日期重拉进度，F6）与实际改动的行
                // （编辑器把外部标记变化套到本地正文，X7）。
                changes.groupBy { it.capsuleId }.forEach { (capsuleId, list) ->
                    val payload = JSONObject()
                        .put("reason", "todo")
                        .put("capsuleIds", JSONArray().put(capsuleId))
                        .put(
                            "todoChanges",
                            JSONArray(
                                list.map { change ->
                                    JSONObject()
                                        .put("ordinal", change.ordinal)
                                        .put("done", change.done)
                                        .put("text", change.text)
                                },
                            ),
                        )
                    capsuleRepository.getById(capsuleId)?.let { capsule ->
                        payload.put("dates", JSONArray().put(localDate(capsule.createdAt)))
                    }
                    emit("dataChanged", payload.toString())
                }
            }
        }
        // 24 号 §3.4/P1-4：service 进程剪贴板一键落笔记 → capsuleCreated →
        // dataChanged{reason:"save", capsuleIds}（**值域复用**既有 save，W8，不新增 reason）。
        scope.launch {
            OverlayDataEvents.capsuleCreated.collect { capsuleIds ->
                emit(
                    "dataChanged",
                    JSONObject()
                        .put("reason", "save")
                        .put("capsuleIds", JSONArray(capsuleIds))
                        .toString(),
                )
            }
        }
    }

    // ── SPA WebView 通道（多宿主） ────────────────────────────────────────────────
    //
    // MainActivity 与 CaptureHostActivity（悬浮宿主）各持一个 WebView，各自注册一条
    // [WebChannel]：rpc 响应按来源通道回发（两份 JS 世界的 id 各自从 1 起，必须隔离路由，
    // 否则后挂载的 WebView 会吞掉前者的全部响应）；事件按作用域投递——dataChanged/appResume
    // 广播给所有通道（后台 SPA 靠它保持新鲜），trigger/openRoute/voice*/volumeSession 只投
    // 前台通道（后台 SPA 不抢触发）。
    inner class WebChannel {
        val id: Int = synchronized(channelLock) { ++channelSeq }

        /** JS 回发通道（WebView post evaluateJavascript），WebView factory 注入。 */
        @Volatile
        var evaluateJs: ((String) -> Unit)? = null

        /** 权限运行时申请 host（绑定本通道宿主 Activity）。 */
        @Volatile
        var permissionHost: PermissionRequestHost? = null

        /** pickMedia → 系统照片选择器（本通道宿主的 ActivityResult launcher）。 */
        var mediaPicker: (() -> Unit)? = null

        /** pickMedia(source=camera)：系统相机 + FileProvider 输出。 */
        var mediaPickerCamera: (() -> Unit)? = null

        /** 宿主是否前台（MindDumpWebView 以 ON_RESUME/ON_PAUSE 维护）。 */
        @Volatile
        var resumed: Boolean = false

        /** 本通道 SPA 完成握手（webReady rpc 到达）；宿主原生 HUD 据此判定 SPA 已接管画面。 */
        private val _ready = MutableStateFlow(false)
        val ready: StateFlow<Boolean> = _ready.asStateFlow()

        internal fun markReady() {
            _ready.value = true
        }

        internal fun respond(js: String) {
            mainHandler.post {
                evaluateJs?.invoke(js)
                    ?: Log.w(TAG, "channel_$id not attached; dropped rpc response")
            }
        }
    }

    private val channelLock = Any()
    private var channelSeq = 0
    private val channels = ArrayList<WebChannel>()

    /** WebView factory 建通道；组合销毁时 removeChannel。 */
    fun createChannel(): WebChannel = synchronized(channelLock) {
        WebChannel().also { channels.add(it) }
    }

    fun removeChannel(channel: WebChannel) = synchronized(channelLock) {
        channels.remove(channel)
    }

    /** 注入 WebView 的 JS 句柄：同一单例桥按通道隔离 rpc 来源（替代直接注入 bridge）。 */
    fun javascriptHandle(channel: WebChannel): Any = ChannelRpcHandle(channel)

    inner class ChannelRpcHandle(private val channel: WebChannel) {
        @JavascriptInterface
        fun rpc(json: String) = rpcForChannel(channel, json)
    }

    private fun rpcForChannel(channel: WebChannel, json: String) {
        val request = runCatching { JSONObject(json) }.getOrNull() ?: return
        val id = request.optLong("id", rpcCounter.incrementAndGet())
        val method = request.optString("method", "")
        val params = request.optJSONObject("params") ?: JSONObject()
        scope.launch {
            val response = JSONObject()
            try {
                val result = dispatchRpc(method, params, channel)
                response.put("id", id)
                response.put("ok", true)
                response.put("result", result ?: JSONObject.NULL)
            } catch (t: Throwable) {
                Log.e(TAG, "rpc $method failed", t)
                response.put("id", id)
                response.put("ok", false)
                response.put("error", t.message ?: t.javaClass.simpleName)
            }
            channel.respond(
                "window.__mdBridgeResult && window.__mdBridgeResult($id, ${jstring(response.toString())})",
            )
        }
    }

    /** 事件作用域：前台通道专属（后台 SPA 不抢触发/语音流）。 */
    private val FOREGROUND_ONLY_EVENTS = setOf(
        "trigger",
        "openRoute",
        "voicePartial",
        "voiceLevel",
        "voiceFinal",
        "voiceError",
        "volumeSession",
    )

    fun emit(event: String, payload: String = "{}") {
        if (!webReady && event in EVENT_BUFFERING_WHITE_LIST) {
            synchronized(pendingEvents) {
                if (pendingEvents.size >= MAX_BUFFERED_EVENTS) pendingEvents.removeFirst()
                pendingEvents.addLast(event to payload)
            }
            return
        }
        mainHandler.post { dispatchEvent(event, payload) }
    }

    private fun dispatchEvent(event: String, payload: String) {
        val js = "window.__mdEvent && window.__mdEvent(${JSONObject.quote(event)}, ${JSONObject.quote(payload)})"
        synchronized(channelLock) {
            val targets = if (event in FOREGROUND_ONLY_EVENTS) {
                channels.filter { it.resumed }.ifEmpty { channels }
            } else {
                channels
            }
            for (channel in targets) channel.evaluateJs?.invoke(js)
        }
    }

    /** CaptureHostActivity 注入：SPA closeCaptureHost → 关闭悬浮宿主（单槽，无宿主时 no-op）。
     *  参数为关窗原因（CaptureCloseReason）：saved=保存成功（宿主触发 SAVE_SUCCESS 触感）。 */
    @Volatile
    var hostCloser: ((String) -> Unit)? = null

    /** 当前 pickMedia 请求（SPA 保活路由：Editor/Capture 同挂载，靠 requestId 只处理发起页）。 */
    private data class PendingPick(val requestId: String?, val source: String)

    @Volatile
    private var pendingPick: PendingPick? = null

    private val pendingEvents = ArrayDeque<Pair<String, String>>()

    @Volatile
    private var webReady = false

    /** 音量键语音会话：当前 traceId / 是否已启动（用于提前开录与 KeyUp 停止）。 */
    @Volatile
    private var voiceTriggerTraceId: String? = null

    @Volatile
    private var voiceTriggerActive: Boolean = false

    /** 最近一次已结束（松手/StopTap）的 traceId：覆盖「UI 未就绪前用户已松手」。 */
    @Volatile
    private var lastEndedVoiceTraceId: String? = null

    /** 引擎空闲卸载定时（见 [scheduleEngineUnload]）；新会话开始即取消。 */
    private var engineUnloadJob: kotlinx.coroutines.Job? = null

    // ── 语音产物（S4）：录音 PCM 落盘 → WAV → 下一次 saveCapsule 补挂 voiceRecordingPath ──

    /** 当前语音会话的 PCM 落盘文件；会话结束（final/错误）后在 [voicePcmMutex] 内转换并清空。 */
    @Volatile
    private var activeVoicePcmFile: File? = null

    /** 最近一次转换完成的 WAV 绝对路径；由 saveCapsule 消费（旧链路 pending 同款）。 */
    @Volatile
    private var pendingVoiceWavPath: String? = null

    private val voicePcmMutex = Mutex()

    /** 最近一次 voiceFinal 跨 WebView 兜底：宿主 JS 未就绪期间事件丢失时可经 getVoiceCaptureState 取回。 */
    private val lastFinalLock = Any()
    private var lastFinalText: String? = null
    private var lastFinalTraceId: String? = null
    private var lastFinalAt: Long = 0L

    init {
        // 音量手势总线 → SPA：KeyUp/Latched/StopTap；语音会话在 KeyUp 时由 Native 停止。
        scope.launch {
            VolumeSessionBus.events.collect { event ->
                when (event) {
                    // 手势触发即预载语音引擎（仅语音模式）：比宿主 onStart 的并行预载再提前
                    // ~80ms（activity 启动耗时）；引擎加载幂等，与既有预载路径天然合并。
                    is VolumeGestureEvent.Triggered -> {
                        val capture = sherpaVoiceCapture
                        if (event.voice && capture != null) {
                            scope.launch {
                                runCatching { capture.ensureEngineLoaded() }
                                    .onFailure { Log.e(TAG, "trigger preload engine failed", it) }
                                    .onSuccess { if (it) scheduleEngineUnload() }
                            }
                        }
                        Unit
                    }
                    is VolumeGestureEvent.KeyUp -> {
                        emitVolumeSession("keyUp", event)
                        if (!event.latched) {
                            lastEndedVoiceTraceId = event.traceId
                            if (event.traceId == voiceTriggerTraceId) stopVoiceCaptureInternal()
                        }
                    }
                    is VolumeGestureEvent.Latched -> emitVolumeSession("latched", event)
                    is VolumeGestureEvent.StopTap -> {
                        emitVolumeSession("stopTap", event)
                        lastEndedVoiceTraceId = event.traceId
                        if (event.traceId == voiceTriggerTraceId) stopVoiceCaptureInternal()
                    }
                    else -> Unit
                }
            }
        }
        Log.d(TAG, "WebBridge init: installed=${modelInstaller.isInstalled()}, hasBundled=${modelInstaller.hasBundledModel()}")
        if (!modelInstaller.isInstalled() && modelInstaller.hasBundledModel()) {
            Log.d(TAG, "Starting auto model install from assets ...")
            _modelInstallState.value = ModelInstallState.Installing(0f)
            scope.launch(Dispatchers.IO) {
                modelInstaller.installBlocking { progress ->
                    _modelInstallState.value = ModelInstallState.Installing(progress)
                }.onFailure { e ->
                    Log.e(TAG, "Auto model install failed", e)
                    _modelInstallState.value = ModelInstallState.Failed(e.message ?: "未知错误")
                }.onSuccess {
                    _modelInstallState.value = ModelInstallState.Complete
                }
            }
        } else {
            _modelInstallState.value = ModelInstallState.NotNeeded
        }
        // 孤儿语音产物清理（进程启动兜底）：强退/被杀场景 finalize/discard 未跑会留下
        // 残留 .pcm 与未被胶囊引用的 .wav。此刻本进程无活动会话、无 pending WAV，
        // 未引用 WAV 均为孤儿（含回收站行的已引用 WAV 一律保留）。
        scope.launch(Dispatchers.IO) {
            runCatching {
                val voiceDir = File(context.filesDir, "voice_captures")
                val removedPcm = VoicePcmHelper.cleanupOrphanPcm(voiceDir)
                val removedWav = VoicePcmHelper.cleanupOrphanWav(
                    voiceDir,
                    capsuleRepository.listAllVoiceRecordingPaths(),
                )
                if (removedPcm + removedWav > 0) {
                    Log.d(TAG, "Orphan voice artifacts cleaned: pcm=$removedPcm wav=$removedWav")
                }
            }.onFailure { Log.e(TAG, "orphan voice cleanup failed", it) }
        }
    }

    /** Retry model extraction after failure. Called from the install overlay. */
    fun retryInstall() {
        if (!modelInstaller.hasBundledModel()) return
        _modelInstallState.value = ModelInstallState.Installing(0f)
        scope.launch(Dispatchers.IO) {
            modelInstaller.installBlocking { progress ->
                _modelInstallState.value = ModelInstallState.Installing(progress)
            }.onFailure { e ->
                _modelInstallState.value = ModelInstallState.Failed(e.message ?: "未知错误")
            }.onSuccess {
                _modelInstallState.value = ModelInstallState.Complete
            }
        }
    }

    /** Skip model installation — proceed to WebView without voice support. */
    fun skipInstall() {
        _modelInstallState.value = ModelInstallState.NotNeeded
    }

    // ── v2 RPC（唯一异步入口；经 WebChannel 的 ChannelRpcHandle 进入 rpcForChannel） ──

    private suspend fun dispatchRpc(method: String, params: JSONObject, channel: WebChannel): Any? {
        return when (method) {
            "webReady" -> {
                webReady = true
                channel.markReady()
                CaptureHostPerf.mark("web_ready")
                mainHandler.post { replayBufferedEvents() }
                JSONObject().put("replayed", 0)
            }
            "getCapsuleDates" -> getCapsuleDatesRpc(params)
            "listCapsuleItemsByDate" -> listCapsuleItemsByDateRpc(params, archived = false)
            "listArchivedItemsByDate" -> listCapsuleItemsByDateRpc(params, archived = true)
            "getCapsulesByDate" -> getCapsulesByDateRpc(params)
            "getArchivedCapsulesByDate" -> getArchivedCapsulesByDateRpc(params)
            "getCapsule" -> getCapsuleRpc(params)
            "saveCapsule" -> saveCapsuleRpc(params)
            "deleteCapsule" -> deleteCapsuleRpc(params)
            "permanentlyDeleteCapsule" -> permanentlyDeleteCapsuleRpc(params)
            "restoreCapsule" -> restoreCapsuleRpc(params)
            "togglePinned" -> togglePinnedRpc(params)
            "toggleFavorite" -> toggleFavoriteRpc(params)
            "searchCapsules" -> searchCapsulesRpc(params)
            "getArchivedCapsuleDates" -> getArchivedCapsuleDatesRpc()
            "getTodoItems" -> getTodoItemsRpc(params)
            "addTodoItem" -> addTodoItemRpc(params)
            "updateTodoItem" -> updateTodoItemRpc(params)
            "toggleTodoItem", "setTodoDone" -> setTodoDoneRpc(params)
            "deleteTodoItem" -> deleteTodoItemRpc(params)
            "reorderTodoItems" -> reorderTodoItemsRpc(params)
            "getMediaItems" -> getMediaItemsRpc(params)
            "attachMediaItems" -> attachMediaItemsRpc(params)
            "deleteMedia" -> deleteMediaRpc(params)
            "pickMedia" -> pickMediaRpc(params, channel)
            "getPermissionStatus" -> getPermissionStatusRpc(params)
            "requestPermission" -> requestPermissionRpc(params, channel)
            "openPermissionSettings" -> openPermissionSettingsRpc(params)
            "getSettings" -> getSettingsRpc()
            "updateSettings" -> updateSettingsRpc(params)
            "startVoiceCapture" -> startVoiceCaptureRpc()
            "stopVoiceCapture" -> stopVoiceCaptureRpc()
            "getVoiceCaptureState" -> getVoiceCaptureStateRpc(params)
            "isVoiceModelInstalled" -> isVoiceModelInstalledRpc()
            "ensureVoiceEngine" -> ensureVoiceEngineRpc()
            "closeCaptureHost" -> closeCaptureHostRpc(params)
            "debugStartVoiceCaptureHost" -> debugStartVoiceCaptureHostRpc()
            "getVoiceWaveform" -> getVoiceWaveformRpc(params)
            "playVoice" -> playVoiceRpc(params)
            "pauseVoice" -> pauseVoiceRpc()
            "seekVoice" -> seekVoiceRpc(params)
            "openVoiceExternally" -> openVoiceExternallyRpc(params)
            "getAppInfo" -> JSONObject()
                .put("bridgeVersion", 2)
                .put(
                    "debuggable",
                    (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
                )
            else -> throw IllegalArgumentException("unknown_rpc_method:$method")
        }
    }

    private fun replayBufferedEvents() {
        val buffered = synchronized(pendingEvents) {
            val copy = pendingEvents.toList()
            pendingEvents.clear()
            copy
        }
        for ((event, payload) in buffered) {
            dispatchEvent(event, payload)
        }
        if (buffered.isNotEmpty()) Log.i(TAG, "webReady_replayed events=${buffered.size}")
    }

    // ── RPC 实现 ─────────────────────────────────────────────────────────────────

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getDefault()
    }

    private fun localDate(epochMillis: Long): String = dateFormat.format(Date(epochMillis))

    private fun dayWindow(date: String): Pair<Long, Long>? {
        val dayStart = runCatching { dateFormat.parse(date)!!.time }.getOrNull() ?: return null
        return dayStart to dayStart + 24 * 60 * 60 * 1000
    }

    private suspend fun getCapsuleDatesRpc(params: JSONObject): JSONArray {
        val filter = params.optString("type", "").takeIf { it.isNotBlank() }
        val dates = runCatching {
            capsuleRepository.observeActiveDesc().first()
                .filter { filter == null || it.capsuleType == filter }
                .groupBy { localDate(it.createdAt) }
                .map { (date, capsules) ->
                    JSONObject().put("date", date).put("count", capsules.size)
                }
                .sortedByDescending { it.getString("date") }
        }.getOrDefault(emptyList())
        return JSONArray(dates)
    }

    /** α2：按日分页轻量 DTO（CapsuleListItem，preview ≤200 字符）。 */
    private suspend fun listCapsuleItemsByDateRpc(params: JSONObject, archived: Boolean): JSONObject {
        val date = params.optString("date", "")
        val (dayStart, dayEnd) = dayWindow(date)
            ?: return JSONObject().put("items", JSONArray()).put("hasMore", false)
        val limit = params.optInt("limit", 50).coerceIn(1, 200)
        val offset = params.optInt("offset", 0).coerceAtLeast(0)
        val rows = if (archived) {
            capsuleRepository.listDeletedItemsByDate(dayStart, dayEnd, limit, offset)
        } else {
            capsuleRepository.listActiveItemsByDate(dayStart, dayEnd, limit, offset)
        }
        val items = rows.map { it.toListItemJson() }
        return JSONObject()
            .put("items", JSONArray(items))
            .put("hasMore", rows.size >= limit)
    }

    private suspend fun getCapsulesByDateRpc(params: JSONObject): JSONArray {
        val filter = params.optString("type", "").takeIf { it.isNotBlank() }
        val (dayStart, dayEnd) = dayWindow(params.optString("date", "")) ?: return JSONArray()
        val result = capsuleRepository.observeActiveDesc().first()
            .filter { c ->
                c.createdAt in dayStart until dayEnd &&
                    (filter == null || c.capsuleType == filter)
            }
            .map { capsuleToJson(it) }
        return JSONArray(result)
    }

    private suspend fun getArchivedCapsulesByDateRpc(params: JSONObject): JSONArray {
        val (dayStart, dayEnd) = dayWindow(params.optString("date", "")) ?: return JSONArray()
        val result = capsuleRepository.observeDeletedDesc().first()
            .filter { (it.deletedAt ?: it.createdAt) in dayStart until dayEnd }
            .map { capsuleToJson(it) }
        return JSONArray(result)
    }

    private suspend fun getArchivedCapsuleDatesRpc(): JSONArray {
        val dates = capsuleRepository.observeDeletedDesc().first()
            .groupBy { localDate(it.deletedAt ?: it.createdAt) }
            .map { (date, capsules) ->
                JSONObject().put("date", date).put("count", capsules.size)
            }
            .sortedByDescending { it.getString("date") }
        return JSONArray(dates)
    }

    private suspend fun getCapsuleRpc(params: JSONObject): JSONObject? {
        val id = params.optString("id", "")
        if (id.isBlank()) return null
        val capsule = capsuleRepository.getById(id) ?: return null
        val todos = capsuleRepository.listTodoItemsSync(id)
        val media = capsuleRepository.listMediaItemsSync(id)
        return capsuleToJson(capsule)
            .put(
                "todoItems",
                JSONArray(todos.map { todoToJson(it.id, it.content, it.isDone, it.sortOrder) }),
            )
            .put(
                "mediaItems",
                JSONArray(
                    media.map {
                        mediaToJson(it.id, it.uri, it.mimeType, it.width, it.height, it.sizeBytes, it.sortOrder)
                    },
                ),
            )
    }

    /**
     * 带基线保存（25 号 X3 / X6）：正文 + 类型 + 输入法 + 来源行 + 媒体轨一段事务落库，
     * 待办行随正文自动同步——`todoItems` 入参已忽略（行是正文的投影，X2）。
     * 显式带 `baseContent` 时校验基线，不符抛 `conflict_capsule_updated`；缺省 = 兼容期盲写。
     */
    private suspend fun saveCapsuleRpc(params: JSONObject): JSONObject {
        val capsuleJson = params.optJSONObject("capsule") ?: params
        val id = capsuleJson.optString("id", "").trim()
        val content = capsuleJson.optString("content", "")
        val type = capsuleJson.optString("capsuleType", CapsuleTypeValues.BLUE).ifBlank { CapsuleTypeValues.BLUE }
        val inputMethod = capsuleJson.optString("inputMethod", "manual").ifBlank { "manual" }
        val source = capsuleJson.optString("source", "web").ifBlank { "web" }
        val attributionSource = capsuleJson.optString("attributionSource", "").takeIf { it.isNotBlank() }
        val baseContent = if (capsuleJson.has("baseContent")) capsuleJson.optString("baseContent", "") else null
        val mediaArr = capsuleJson.optJSONArray("mediaItems")

        val media = mediaArr?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val rawUri = o.optString("uri", "").trim()
                if (rawUri.isEmpty()) return@mapNotNull null
                val mime = o.optString("mimeType", "image/*")
                // 快照回传的 /media/<name> 同源地址 → 还原为附件库真实文件路径
                val localized = localizeMediaUri(rawUri, mime)
                MediaDraft(
                    uri = localized.uri,
                    mimeType = localized.mimeType,
                    width = o.optInt("width", -1).takeIf { it > 0 },
                    height = o.optInt("height", -1).takeIf { it > 0 },
                    sizeBytes = o.optLong("sizeBytes", -1).takeIf { it > 0 } ?: localized.sizeBytes,
                )
            }
        }.orEmpty()

        val outcome = capsuleRepository.saveCapsule(
            CapsuleSaveDraft(
                id = id.ifBlank { null },
                content = content,
                capsuleType = type,
                inputMethod = inputMethod,
                source = source,
                attributionSource = attributionSource,
                // 显式传入 mediaItems（含空数组=清空）才触碰媒体轨
                mediaItems = if (mediaArr != null) media else null,
                baseContent = baseContent,
            ),
        ).getOrElse { throw it }
        val saved = when (outcome) {
            is CapsuleSaveOutcome.Conflict -> throw CapsuleSaveConflictException(outcome.current)
            is CapsuleSaveOutcome.Saved -> outcome.capsule
        }

        // 语音产物补挂（S4，旧链路 pending 同款）：本次录音 WAV → voiceRecordingPath。
        attachPendingVoiceWav(saved.id)

        val persisted = capsuleRepository.getById(saved.id)
        emitDataChanged(reason = "save", capsule = persisted)
        return JSONObject()
            .put("id", saved.id)
            .put("updatedAt", persisted?.updatedAt ?: saved.updatedAt)
            // 落库正文（服务端 trim 过）：客户端以它为下一次保存的基线，避免「发出去的和存下来的不一样」
            .put("content", persisted?.content ?: saved.content)
    }

    /** 本次会话录音 WAV 挂到刚保存的胶囊；final 尚未回调时在保存协程内同步转换，避免竞态丢产物。 */
    private suspend fun attachPendingVoiceWav(savedId: String) {
        voicePcmMutex.withLock {
            val wav = pendingVoiceWavPath
                ?: activeVoicePcmFile?.let { pcm ->
                    runCatching { VoicePcmHelper.convertPcmFileToWavPath(pcm) }.getOrNull()
                }
                ?: return@withLock
            pendingVoiceWavPath = null
            activeVoicePcmFile = null
            runCatching { capsuleRepository.updateVoiceRecordingPath(savedId, wav) }
                .onFailure { Log.w(TAG, "attach_voice_wav_failed id=$savedId", it) }
        }
    }

    /** SPA 请求关闭悬浮录入宿主（CaptureHostActivity 注入 hostCloser；主界面误调为 no-op）。
     *  reason 判别位见 [CaptureCloseReason]：saved=保存成功关窗（宿主侧触发保存触感）。 */
    private fun closeCaptureHostRpc(params: JSONObject): JSONObject {
        val reason = CaptureCloseReason.fromParams(params)
        val closer = hostCloser
        if (closer != null) mainHandler.post { closer(reason) }
        return JSONObject()
    }

    /**
     * 调试入口（设置 · 调试页）：以音量键语音会话**完全相同**的 intent 启动悬浮录入宿主
     * （ACTION_CAPTURE + source=volume_key + mode=voice），用于绕过手势本身、人工验证
     * 「触发 → 宿主 onStart → startVoiceCaptureForTrigger → 流式转写 → 定稿落盘」链路。
     * 背景：ColorOS 在系统层消费 adb 注入的音量键，无障碍 key filter 收不到，物理长按
     * 之外这是唯一的链路触发手段。仅 Debug 构建放行（入口按钮同款门控，双保险）。
     */
    private fun debugStartVoiceCaptureHostRpc(): JSONObject {
        val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (!debuggable) return errJson("debug_only")
        val traceId = "debug_${System.currentTimeMillis()}"
        val intent = Intent(ACTION_CAPTURE).apply {
            setPackage(context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRIGGER_SOURCE_NAV, TRIGGER_SOURCE_VOLUME_KEY)
            putExtra(EXTRA_TRIGGER_TRACE_ID, traceId)
            putExtra(EXTRA_CAPTURE_MODE, CAPTURE_MODE_VOICE)
            // CapturePerf 零点 = 模拟触发时刻（与物理手势时间线同构可比）
            putExtra(EXTRA_TRIGGER_EVENT_UPTIME_MS, android.os.SystemClock.uptimeMillis())
        }
        return runCatching {
            context.startActivity(intent)
            JSONObject().put("traceId", traceId)
        }.getOrElse {
            Log.w(TAG, "debug launch capture host failed", it)
            errJson("launch_failed:${it.message ?: "unknown"}")
        }
    }

    private suspend fun deleteCapsuleRpc(params: JSONObject): JSONObject {
        val id = params.optString("id", "")
        capsuleRepository.softDeleteById(id).getOrElse { throw it }
        emitDataChanged("delete", capsuleRepository.getById(id))
        return JSONObject()
    }

    private suspend fun permanentlyDeleteCapsuleRpc(params: JSONObject): JSONObject {
        capsuleRepository.deleteHardById(params.optString("id", ""))
        emitDataChanged("purge", null)
        return JSONObject()
    }

    private suspend fun restoreCapsuleRpc(params: JSONObject): JSONObject {
        val id = params.optString("id", "")
        capsuleRepository.restoreById(id).getOrElse { throw it }
        emitDataChanged("restore", capsuleRepository.getById(id))
        return JSONObject()
    }

    private suspend fun togglePinnedRpc(params: JSONObject): JSONObject {
        val id = params.optString("id", "")
        capsuleRepository.togglePinned(id).getOrElse { throw it }
        emitDataChanged("pin", capsuleRepository.getById(id))
        return JSONObject().put("isPinned", capsuleRepository.getById(id)?.isPinned ?: false)
    }

    private suspend fun toggleFavoriteRpc(params: JSONObject): JSONObject {
        val id = params.optString("id", "")
        capsuleRepository.toggleFavorite(id).getOrElse { throw it }
        emitDataChanged("favorite", capsuleRepository.getById(id))
        return JSONObject().put("isFavorite", capsuleRepository.getById(id)?.isFavorite ?: false)
    }

    private suspend fun searchCapsulesRpc(params: JSONObject): JSONObject {
        val raw = params.optString("query", "").trim()
        if (raw.isEmpty()) return JSONObject().put("ids", JSONArray())
        val ftsQuery = raw.split(Regex("\\s+")).joinToString(" ") { "$it*" }
        val ids = capsuleRepository.searchActiveCapsuleIds(ftsQuery = ftsQuery, likeQuery = raw)
        return JSONObject().put("ids", JSONArray(ids))
    }

    private suspend fun getTodoItemsRpc(params: JSONObject): JSONObject {
        val id = params.optString("capsuleId", "")
        val todos = capsuleRepository.listTodoItemsSync(id)
        return JSONObject().put(
            "items",
            JSONArray(todos.map { todoToJson(it.id, it.content, it.isDone, it.sortOrder) }),
        )
    }

    /**
     * 待办 RPC（25 号 §6.5）：全部是「正文变换」——待办行是正文的投影，由仓库在同一事务里同步。
     * 按序号寻址（第 index 条任务行，X4）；非 ORANGE 胶囊没有待办（X9）。
     */
    private suspend fun transformTodo(capsuleId: String, transform: (FlashCapsule) -> String): FlashCapsule? =
        capsuleRepository.transformContent(capsuleId) { capsule ->
            if (capsule.capsuleType != CapsuleTypeValues.ORANGE) throw TodoCapsuleNotOrangeException(capsuleId)
            transform(capsule)
        }.getOrElse { throw it }

    private suspend fun addTodoItemRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val text = params.optString("text", "")
        val saved = transformTodo(capsuleId) { TaskLines.add(it.content, text) } ?: return JSONObject()
        emitDataChanged("todoAdd", capsuleRepository.getById(capsuleId))
        return JSONObject().put("order", TaskLines.parse(saved.content).size - 1)
    }

    private suspend fun updateTodoItemRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val index = params.getInt("index")
        val text = params.optString("text", "")
        val saved = transformTodo(capsuleId) { TaskLines.setText(it.content, index, text) } ?: return JSONObject()
        emitDataChanged("todoUpdate", capsuleRepository.getById(capsuleId))
        return JSONObject()
    }

    /**
     * `setTodoDone{capsuleId,index,done,expectedText?}`：显式目标态，重复调用幂等（W3）。
     * `toggleTodoItem` 是它的别名——不带 `done` 时按库内现值取反。
     * 事件由仓库发布（`dataChanged{reason:"todo", todoChanges}`），这里不再重复发。
     */
    private suspend fun setTodoDoneRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val index = params.getInt("index")
        val expectedText = params.optString("expectedText", "").takeIf { it.isNotBlank() }
        val done = if (params.has("done")) {
            params.getBoolean("done")
        } else {
            val rows = capsuleRepository.listTodoItemsSync(capsuleId).sortedBy { it.sortOrder }
            if (index !in rows.indices) throw IndexOutOfBoundsException("todo_index:$index")
            !rows[index].isDone
        }
        val change = capsuleRepository.setTodoDone(capsuleId, index, done, expectedText).getOrElse { throw it }
        return JSONObject().put("applied", change != null)
    }

    private suspend fun deleteTodoItemRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val index = params.getInt("index")
        val saved = transformTodo(capsuleId) { TaskLines.remove(it.content, index) } ?: return JSONObject()
        emitDataChanged("todoDelete", capsuleRepository.getById(capsuleId))
        return JSONObject()
    }

    private suspend fun reorderTodoItemsRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val from = params.getInt("from")
        val to = params.getInt("to")
        val saved = transformTodo(capsuleId) { TaskLines.move(it.content, from, to) } ?: return JSONObject()
        emitDataChanged("todoReorder", capsuleRepository.getById(capsuleId))
        return JSONObject()
    }

    private suspend fun getMediaItemsRpc(params: JSONObject): JSONObject {
        val id = params.optString("capsuleId", "")
        val media = capsuleRepository.listMediaItemsSync(id)
        return JSONObject().put(
            "items",
            JSONArray(
                media.map {
                    mediaToJson(it.id, it.uri, it.mimeType, it.width, it.height, it.sizeBytes, it.sortOrder)
                },
            ),
        )
    }

    private suspend fun attachMediaItemsRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val arr = params.optJSONArray("items") ?: JSONArray()
        val drafts = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val rawUri = o.optString("uri", "").trim()
            if (rawUri.isEmpty()) return@mapNotNull null
            val mime = o.optString("mimeType", "image/*")
            val localized = localizeMediaUri(rawUri, mime)
            MediaDraft(
                uri = localized.uri,
                mimeType = localized.mimeType,
                width = o.optInt("width", -1).takeIf { it > 0 },
                height = o.optInt("height", -1).takeIf { it > 0 },
                sizeBytes = o.optLong("sizeBytes", -1).takeIf { it > 0 } ?: localized.sizeBytes,
            )
        }
        val beforeIds = capsuleRepository.listMediaItemsSync(capsuleId).map { it.id }.toSet()
        capsuleRepository.appendMediaItems(capsuleId, drafts).getOrElse { throw it }
        emitDataChanged("mediaAttach", capsuleRepository.getById(capsuleId))
        // 回传已入库条目（uri 为同源 /media/ 地址）——SPA 内联插入必须用它，不能用 content:// 原 URI。
        // `added` 显式给出本次新增行，供编辑组件只插入新图（去重/并发时不能靠数组下标猜）。
        val media = capsuleRepository.listMediaItemsSync(capsuleId)
        val added = media.filter { it.id !in beforeIds }
        fun itemsJson(rows: List<com.minddump.core.domain.CapsuleMediaItem>) = JSONArray(
            rows.map {
                mediaToJson(it.id, it.uri, it.mimeType, it.width, it.height, it.sizeBytes, it.sortOrder)
            },
        )
        return JSONObject()
            .put("items", itemsJson(media))
            .put("added", itemsJson(added))
    }

    /**
     * SPA 传入的媒体 URI 归一：
     * - `content://`（系统相册选择）→ 立刻拷入附件库（SHA-256 去重），返回真实文件路径；
     * - `/media/<name>`（SPA 快照回传的同源地址）→ 还原为 attachments/<name> 文件路径；
     * - `file://` 原样交给仓库层处理（仓库会 stage 附件库外文件）。
     * 同时把占位 mime（image 通配）解析为真实类型，供附件库决定扩展名。
     */
    private suspend fun localizeMediaUri(rawUri: String, requestedMime: String): LocalizedMedia {
        if (rawUri.startsWith("/media/")) {
            val name = runCatching {
                java.net.URLDecoder.decode(rawUri.removePrefix("/media/"), "UTF-8")
            }.getOrNull() ?: return LocalizedMedia(rawUri, requestedMime, null)
            val file = java.io.File(java.io.File(context.filesDir, "attachments"), name)
            return LocalizedMedia(file.absolutePath, resolveMime(requestedMime, name), null)
        }
        if (rawUri.startsWith("content://")) {
            val parsed = android.net.Uri.parse(rawUri)
            val resolverMime = runCatching { context.contentResolver.getType(parsed) }.getOrNull()
                ?.takeIf { it.contains("/") && !it.endsWith("/*") }
            val realMime = resolverMime ?: resolveMime(requestedMime, displayName(parsed) ?: rawUri)
            val input = context.contentResolver.openInputStream(parsed)
                ?: throw IllegalStateException("media_open_failed:$rawUri")
            val staged = com.minddump.core.data.media.AttachmentStore(context.filesDir)
                .stage(input, realMime)
                .getOrElse { throw it }
            // 统一存绝对路径（不用 file:/// URI），避免同一文件多拼写导致附件 GC 误删
            val canonicalUri = java.io.File(context.filesDir, staged.relativePath).canonicalFile.absolutePath
            Log.i(TAG, "media_staged source=$rawUri target=$canonicalUri mime=${staged.mimeType} bytes=${staged.sizeBytes}")
            return LocalizedMedia(canonicalUri, staged.mimeType, staged.sizeBytes)
        }
        return LocalizedMedia(rawUri, resolveMime(requestedMime, rawUri), null)
    }

    private data class LocalizedMedia(val uri: String, val mimeType: String, val sizeBytes: Long?)

    private fun displayName(uri: android.net.Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    /** 占位 mime（image 通配）→ 真实 mime：先问 ContentResolver，再按文件名后缀兜底。 */
    private fun resolveMime(requested: String, nameHint: String): String {
        if (!requested.endsWith("/*")) return requested
        val lower = nameHint.lowercase()
        return when {
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".gif") -> "image/gif"
            lower.endsWith(".bmp") -> "image/bmp"
            lower.endsWith(".heic") -> "image/heic"
            lower.endsWith(".heif") -> "image/heif"
            lower.endsWith(".avif") -> "image/avif"
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".wav") -> "audio/wav"
            else -> if (requested.startsWith("image/")) "image/jpeg" else requested
        }
    }

    private suspend fun deleteMediaRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val index = params.optInt("index", -1)
        val mediaId = params.optLong("mediaId", -1L)
        val targetId = if (mediaId > 0) {
            mediaId
        } else {
            val items = capsuleRepository.listMediaItemsSync(capsuleId)
            items.getOrNull(index)?.id ?: throw IndexOutOfBoundsException("media_index:$index")
        }
        capsuleRepository.removeMediaItem(targetId).getOrElse { throw it }
        emitDataChanged("mediaDelete", capsuleRepository.getById(capsuleId))
        return JSONObject()
    }

    /** α2（C-5 修复）：真 ActivityResult 桥 —— 结果以 `mediaPicked {uris,requestId,source}` 事件回传。
     *  launcher 闭包属于发起 rpc 的通道宿主（双 WebView 并存时不串台）。 */
    private fun pickMediaRpc(params: JSONObject, channel: WebChannel): JSONObject {
        val source = params.optString("source", "gallery")
        val requestId = params.optString("requestId", "").trim().ifBlank { null }
        if (source == "camera") {
            if (!permissionStatusReader.read(PermissionId.CAMERA).granted) {
                throw IllegalStateException("camera_permission_denied")
            }
            val camera = channel.mediaPickerCamera ?: throw IllegalStateException("media_camera_not_available")
            pendingPick = PendingPick(requestId, source)
            mainHandler.post { camera() }
            return JSONObject().put("pending", true).put("source", "camera")
        }
        val picker = channel.mediaPicker ?: throw IllegalStateException("media_picker_not_available")
        pendingPick = PendingPick(requestId, "gallery")
        mainHandler.post { picker() }
        return JSONObject().put("pending", true).put("source", "gallery")
    }

    /** pickMedia 的选择结果回传（由 WebView 的 ActivityResult 回调调用）；空列表表示用户取消。 */
    fun emitMediaPicked(uris: List<String>) {
        val request = pendingPick
        pendingPick = null
        val payload = JSONObject().put("uris", JSONArray(uris))
        request?.requestId?.let { payload.put("requestId", it) }
        request?.source?.let { payload.put("source", it) }
        emit("mediaPicked", payload.toString())
    }

    // ── 权限中心（08 号 §4 / 06 号计划） ───────────────────────────────────────────

    private fun getPermissionStatusRpc(params: JSONObject): JSONObject {
        val ids = PermissionStatusJson.parseIds(params.optJSONArray("ids"))
        val snapshot = permissionStatusReader.read(ids ?: PermissionId.entries.toList())
        return PermissionStatusJson.toJson(snapshot)
    }

    private suspend fun requestPermissionRpc(params: JSONObject, channel: WebChannel): JSONObject {
        val id = permissionId(params)
        val status = permissionStatusReader.read(id)
        if (status.action != PermissionAction.REQUEST) {
            throw IllegalArgumentException("permission_not_requestable")
        }
        val host = channel.permissionHost ?: throw IllegalStateException("no_activity_host")
        val result = try {
            withTimeout(PERMISSION_REQUEST_TIMEOUT_MS) { host.request(id) }
        } catch (_: TimeoutCancellationException) {
            throw IllegalStateException("permission_request_cancelled")
        } catch (_: kotlinx.coroutines.CancellationException) {
            throw IllegalStateException("permission_request_cancelled")
        }
        val item = permissionStatusReader.read(id)
        val resultName = when {
            result.granted -> "granted"
            result.permanentlyDenied -> "permanently_denied"
            else -> "denied"
        }
        return JSONObject()
            .put("result", resultName)
            .put("item", PermissionStatusJson.itemToJson(item))
    }

    private fun openPermissionSettingsRpc(params: JSONObject): JSONObject {
        val id = permissionId(params)
        if (!permissionSettingsNavigator.open(id)) {
            throw IllegalStateException("settings_unavailable")
        }
        return JSONObject()
            .put("opened", true)
            .put("item", PermissionStatusJson.itemToJson(permissionStatusReader.read(id)))
    }

    private fun permissionId(params: JSONObject): PermissionId =
        PermissionId.fromWire(params.optString("id", ""))
            ?: throw IllegalArgumentException("unknown_permission")

    // ── α3 设置通道（08 号 §6.2 双方法 JSON 通道；设置持久化 = DataStore） ─────────

    private suspend fun getSettingsRpc(): JSONObject = settingsToJson(settingsStore.settingsFlow.first())

    private suspend fun updateSettingsRpc(params: JSONObject): JSONObject {
        val store = settingsStore
        val patch = params.optJSONObject("patch") ?: params
        if (patch.has("isVolumeTriggerEnabled")) store.setVolumeTriggerEnabled(patch.getBoolean("isVolumeTriggerEnabled"))
        if (patch.has("longPressThresholdMs")) store.setLongPressThresholdMs(patch.getLong("longPressThresholdMs"))
        if (patch.has("volumeTriggerKey")) store.setVolumeTriggerKey(VolumeTriggerKey.fromDbValue(patch.getString("volumeTriggerKey")))
        if (patch.has("volumeHoldAutorecordArmMs")) store.setVolumeHoldAutorecordArmMs(patch.getLong("volumeHoldAutorecordArmMs"))
        if (patch.has("volumeKeyKeyboardThresholdMs")) store.setKeyboardThresholdMs(patch.getLong("volumeKeyKeyboardThresholdMs"))
        if (patch.has("autoCleanupImages")) store.setAutoCleanupImages(patch.getBoolean("autoCleanupImages"))
        if (patch.has("showSmartSidebarHandle")) store.setShowSmartSidebarHandle(patch.getBoolean("showSmartSidebarHandle"))
        // 智能侧边栏布局（21 号 §3.4）：侧边/把手垂直位；面板宽高自适应（coerce 在 Store 层）。
        if (patch.has("smartSidebarSide")) store.setSmartSidebarSide(patch.getString("smartSidebarSide"))
        if (patch.has("smartSidebarHandleYPct")) {
            store.setSmartSidebarHandleYPct(patch.getDouble("smartSidebarHandleYPct").toFloat())
        }
        // 把手外观（23 号 §12.10：参考 ColorOS 浮标设置）。
        if (patch.has("handleDisplayMode")) store.setHandleDisplayMode(patch.getString("handleDisplayMode"))
        if (patch.has("handleSizeScale")) store.setHandleSizeScale(patch.getDouble("handleSizeScale").toFloat())
        if (patch.has("handleOpacity")) store.setHandleOpacity(patch.getDouble("handleOpacity").toFloat())
        // α3：外观字段先经 AppearanceSettingsJson.applyPatch coerce，再落 Store（越界/非法值吸收）。
        val appearance = AppearanceSettingsJson.applyPatch(patch, store.settingsFlow.first())
        if (patch.has("glassAlpha")) store.setGlassAlpha(appearance.glassAlpha)
        if (patch.has("theme")) store.setTheme(appearance.theme)
        if (patch.has("defaultCapsuleType")) store.setDefaultCapsuleType(appearance.defaultCapsuleType)
        return settingsToJson(store.settingsFlow.first())
    }

    private fun settingsToJson(s: TriggerSettings): JSONObject {
        val thresholds = JSONObject()
            .put("tTriggerMs", s.longPressThresholdMs)
            .put("tTriggerMinMs", MIN_LONG_PRESS_THRESHOLD_MS)
            .put("tTriggerMaxMs", MAX_LONG_PRESS_THRESHOLD_MS)
            .put("tKbMs", s.volumeKeyKeyboardThresholdMs)
            .put("tKbMinMs", MIN_VOLUME_KEY_KEYBOARD_THRESHOLD_MS)
            .put("tKbMaxMs", MAX_VOLUME_KEY_KEYBOARD_THRESHOLD_MS)
            .put("tLatchMs", s.volumeHoldAutorecordArmMs)
            .put("tLatchMaxMs", MAX_VOLUME_HOLD_AUTORECORD_ARM_MS)
        // α3：外观三字段（glassAlpha/theme/defaultCapsuleType）经 AppearanceSettingsJson 纯映射下发。
        val appearance = AppearanceSettingsJson.toJson(s)
        return JSONObject()
            .put("isVolumeTriggerEnabled", s.isVolumeTriggerEnabled)
            .put("volumeTriggerKey", s.volumeTriggerKey.dbValue)
            .put("longPressThresholdMs", s.longPressThresholdMs)
            .put("volumeHoldAutorecordArmMs", s.volumeHoldAutorecordArmMs)
            .put("volumeKeyKeyboardThresholdMs", s.volumeKeyKeyboardThresholdMs)
            .put("autoCleanupImages", s.autoCleanupImages)
            .put("showSmartSidebarHandle", s.showSmartSidebarHandle)
            .put("smartSidebarSide", s.smartSidebarSide)
            .put("smartSidebarHandleYPct", s.smartSidebarHandleYPct.toDouble())
            .put("handleDisplayMode", s.handleDisplayMode)
            .put("handleSizeScale", s.handleSizeScale.toDouble())
            .put("handleOpacity", s.handleOpacity.toDouble())
            .put("glassAlpha", appearance.getDouble("glassAlpha"))
            .put("glassAlphaMin", appearance.getDouble("glassAlphaMin"))
            .put("glassAlphaMax", appearance.getDouble("glassAlphaMax"))
            .put("theme", appearance.getString("theme"))
            .put("defaultCapsuleType", appearance.getString("defaultCapsuleType"))
            .put("thresholds", thresholds)
    }

    // ── 语音（v2 rpc 形态；模型安装由独立状态机承担） ─────────────────────────────

    private fun startVoiceCaptureRpc(): JSONObject {
        if (!permissionStatusReader.read(PermissionId.MICROPHONE).granted) {
            throw IllegalStateException("mic_permission_denied")
        }
        val vc = sherpaVoiceCapture ?: return errJson("voice_capture_not_available")
        if (!vc.isModelInstalled()) return errJson("model_not_installed")
        startVoiceCaptureInternal(vc, traceId = null)
        return JSONObject()
    }

    /**
     * 音量键语音模式：MainActivity 在 onStart 调用，先于 WebView/vditor 就绪开录。
     * 若用户在 UI 就绪前已松手，不再启动（避免幽灵录音），SPA 回落到键盘输入。
     */
    fun startVoiceCaptureForTrigger(traceId: String) {
        if (lastEndedVoiceTraceId == traceId) {
            emitVoiceError("released_before_ready")
            return
        }
        val vc = sherpaVoiceCapture ?: run {
            emitVoiceError("voice_capture_not_available")
            return
        }
        if (!permissionStatusReader.read(PermissionId.MICROPHONE).granted) {
            emitVoiceError("mic_permission_denied")
            return
        }
        if (!vc.isModelInstalled()) {
            emitVoiceError("model_not_installed")
            return
        }
        startVoiceCaptureInternal(vc, traceId)
    }

    /**
     * 会话结束后启动引擎空闲卸载倒计时：SenseVoice 会话常驻数百 MB，闲置即还。
     * 新会话（含手势触发预载）会取消本任务；卸载后下次触发由预载路径重载，
     * 开麦从不等引擎（`allowStartBeforeEngineReady`），用户可感差异仅为首条 partial 稍晚。
     * Debug 构建用 60s TTL 便于实体机 meminfo 验证。
     */
    private fun scheduleEngineUnload() {
        engineUnloadJob?.cancel()
        val ttl = if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            ENGINE_IDLE_UNLOAD_DEBUG_MS
        } else {
            ENGINE_IDLE_UNLOAD_RELEASE_MS
        }
        engineUnloadJob = scope.launch {
            kotlinx.coroutines.delay(ttl)
            val capture = sherpaVoiceCapture ?: return@launch
            runCatching { capture.unloadEngine() }
                .onSuccess { unloaded ->
                    if (unloaded) Log.i(TAG, "voice_engine_unloaded_after_idle ttlMs=$ttl")
                }
                .onFailure { Log.e(TAG, "voice_engine_unload_failed", it) }
        }
    }

    private fun cancelEngineUnload() {
        engineUnloadJob?.cancel()
        engineUnloadJob = null
    }

    /**
     * 开启**连续流式**语音会话（语音流式转写一期），冻结契约：
     * - `voicePartial`：全量快照（已确认前缀+当前尾窗）+ 会话内单调 seq（从 1 起）+
     *   engine 标记，Web 端以 replace 语义整体覆盖显示；定稿也会先镜像一条 text 相同的
     *   partial（旧消费者兼容，Web 端天然去重）。
     * - `voiceFinal`：stop 后 [WindowedStreamDecoder] 的权威定稿，载荷不变。
     * - 引擎加载不门控开麦：[VoiceCapture.ensureEngineLoaded] 仅并行预加载；
     *   decoder 的 decode 注入缝对未就绪引擎返回 null 静默跳过——AI 两阶段引擎替换
     *   只需换引擎实现，本类无需改动。早松手（引擎就绪前）不再走 released_before_ready
     *   分支：stop→定稿→voiceFinal 语义更正确（入口 [startVoiceCaptureForTrigger] 的
     *   lastEndedVoiceTraceId 守卫保留）。
     */
    private fun startVoiceCaptureInternal(vc: VoiceCapture, traceId: String?) {
        if (voiceTriggerActive || vc.isRecording.value) return
        // 播放与录音互斥（前稿 R4）：开录前强制暂停播放器（保留进度）。
        voicePlayback.pause()
        voiceTriggerActive = true
        voiceTriggerTraceId = traceId
        cancelEngineUnload()
        // S4：录音产物 PCM 落盘（目录沿用旧浮层链路 voice_captures/ 约定）。
        synchronized(lastFinalLock) { lastFinalText = null; lastFinalTraceId = null }
        pendingVoiceWavPath = null
        // 开录前清扫孤儿 PCM（本进程崩溃残留等）：此刻活动会话的 PCM 尚未创建，一律安全可删。
        VoicePcmHelper.cleanupOrphanPcm(File(context.filesDir, "voice_captures"))
        val pcmFile = File(context.filesDir, "voice_captures").apply { mkdirs() }
            .let { File(it, "web_${System.currentTimeMillis()}.pcm") }
        activeVoicePcmFile = pcmFile
        // 引擎并行预加载（仅日志，不门控开麦、不复位会话状态）。
        scope.launch {
            runCatching { vc.ensureEngineLoaded() }
                .onSuccess { CaptureHostPerf.mark("engine_ready") }
                .onFailure { Log.e(TAG, "ensureEngineLoaded failed", it) }
        }
        var partialSeq = 0
        val started = vc.startContinuousRecording(
            onPartialText = { text ->
                partialSeq += 1
                emit(
                    "voicePartial",
                    """{"text":${JSONObject.quote(text)},"seq":$partialSeq,"engine":"sensevoice"}""",
                )
            },
            onFinalText = { text ->
                val traceId = voiceTriggerTraceId
                synchronized(lastFinalLock) {
                    lastFinalText = text
                    lastFinalTraceId = traceId
                    lastFinalAt = System.currentTimeMillis()
                }
                emit(
                    "voiceFinal",
                    JSONObject()
                        .put("text", text)
                        .put("traceId", traceId ?: JSONObject.NULL)
                        .toString(),
                )
                voiceTriggerActive = false
                voiceTriggerTraceId = null
                scheduleEngineUnload()
                finalizeVoicePcmToWav()
            },
            onError = {
                // 识别失败也保留音频产物（07 号 §5「不丢失已录制的音频」）
                emitVoiceError("recognition_failed")
                voiceTriggerActive = false
                voiceTriggerTraceId = null
                scheduleEngineUnload()
                finalizeVoicePcmToWav()
            },
            onInputLevel = { level ->
                emit("voiceLevel", """{"level":$level}""")
            },
            onInputPcmSamples = null,
            pcmPreviewSamples = 0,
            pcmOutputFile = pcmFile,
            allowStartBeforeEngineReady = true,
        )
        if (!started) {
            voiceTriggerActive = false
            finalizeVoicePcmToWav()
            emitVoiceError("voice_start_failed")
        }
    }

    /** 会话结束（final/错误/早松手/兜底）后：PCM→WAV（<1600 字节无效录音自动丢弃）→ pending 挂载。 */
    private fun finalizeVoicePcmToWav() {
        scope.launch {
            voicePcmMutex.withLock {
                val pcm = activeVoicePcmFile ?: return@withLock
                activeVoicePcmFile = null
                pendingVoiceWavPath = runCatching {
                    VoicePcmHelper.convertPcmFileToWavPath(pcm)
                }.getOrNull()
                if (pendingVoiceWavPath == null) pcm.delete()
            }
        }
    }

    private fun stopVoiceCaptureInternal() {
        val vc = sherpaVoiceCapture ?: return
        runCatching { vc.stopRecording() }
    }

    /** 宿主关闭等场景的兜底：立即停止任何形态的录音（含 latched），并落 WAV 产物。 */
    fun stopVoiceCaptureIfActive() {
        if (!voiceTriggerActive && sherpaVoiceCapture?.isRecording?.value != true) return
        voiceTriggerActive = false
        voiceTriggerTraceId = null
        scheduleEngineUnload()
        stopVoiceCaptureInternal()
        finalizeVoicePcmToWav()
    }

    /** 宿主未保存而关闭时丢弃未消费的录音产物，避免串挂到下一次无关的 saveCapsule。 */
    fun discardPendingVoiceArtifact() {
        scope.launch {
            voicePcmMutex.withLock {
                pendingVoiceWavPath?.let { wav -> runCatching { File(wav).delete() } }
                pendingVoiceWavPath = null
                activeVoicePcmFile?.delete()
                activeVoicePcmFile = null
            }
        }
    }

    private fun stopVoiceCaptureRpc(): JSONObject {
        val vc = sherpaVoiceCapture ?: return errJson("voice_capture_not_available")
        vc.stopRecording()
        return JSONObject()
    }

    private fun getVoiceCaptureStateRpc(params: JSONObject): JSONObject {
        val consume = params.optBoolean("consumeLastFinal", false)
        val (text, trace, at) = synchronized(lastFinalLock) {
            Triple(lastFinalText, lastFinalTraceId, lastFinalAt)
        }
        if (consume) {
            synchronized(lastFinalLock) { lastFinalText = null; lastFinalTraceId = null }
        }
        val freshText = text?.takeIf { System.currentTimeMillis() - at < LAST_FINAL_FRESH_MS }
        return JSONObject()
            .put("active", voiceTriggerActive || sherpaVoiceCapture?.isRecording?.value == true)
            .put("traceId", voiceTriggerTraceId ?: JSONObject.NULL)
            .put("endedTraceId", lastEndedVoiceTraceId ?: JSONObject.NULL)
            .put("lastFinalText", freshText ?: JSONObject.NULL)
            .put("lastFinalTraceId", trace ?: JSONObject.NULL)
    }

    private fun emitVoiceError(code: String) {
        emit("voiceError", JSONObject().put("error", code).toString())
    }

    private fun emitVolumeSession(type: String, event: VolumeGestureEvent) {
        val payload = JSONObject()
            .put("type", type)
            .put("traceId", event.traceId)
        when (event) {
            is VolumeGestureEvent.KeyUp -> payload
                .put("latched", event.latched)
                .put("totalHoldMs", event.totalHoldMs)
            is VolumeGestureEvent.Latched -> payload.put("latched", true)
            is VolumeGestureEvent.StopTap -> payload.put("latched", false)
            else -> Unit
        }
        emit("volumeSession", payload.toString())
    }

    private fun isVoiceModelInstalledRpc(): JSONObject =
        JSONObject().put("installed", sherpaVoiceCapture?.isModelInstalled() == true)

    private fun ensureVoiceEngineRpc(): JSONObject {
        val vc = sherpaVoiceCapture ?: return errJson("voice_capture_not_available")
        scope.launch { runCatching { vc.ensureEngineLoaded() } }
        return JSONObject()
    }

    private fun errJson(code: String): JSONObject = JSONObject().put("error", code)

    // ── 录音波形条与播放（ui/编辑页录音波形条-生成逻辑与交互设计.html §5）─────────
    //
    // 播放契约承前稿（ui/编辑器待办联动与录音处理-交互重设计.html §3.3）：全局单实例
    // 播放器、事件按 capsuleId 归属、播放与录音互斥（R4）。本稿新增波形数据与外部打开。

    /** 全局单实例播放控制器；voicePlayback 事件广播全部通道（非前台专属）。 */
    private val voicePlayback: VoicePlaybackController by lazy {
        VoicePlaybackController(context, mainHandler) { emit("voicePlayback", it.toString()) }
    }

    /** 波形条数据源：sidecar 直读（cached）或 legacy WAV 懒算补写（computed）；WAV 缺失切 error 空态。 */
    private suspend fun getVoiceWaveformRpc(params: JSONObject): JSONObject {
        val path = capsulePathFor(params) ?: return JSONObject().put("ok", false).put("reason", "file_missing")
        val (sidecar, source) = withContext(Dispatchers.IO) { VoicePcmHelper.getOrComputePeaks(File(path)) }
            ?: return JSONObject().put("ok", false).put("reason", "peaks_failed")
        val arr = JSONArray()
        sidecar.peaks.forEach { arr.put(it) }
        return JSONObject()
            .put("ok", true)
            .put("source", source)
            .put("bars", sidecar.bars)
            .put("durMs", sidecar.durationMs)
            .put("peaks", arr)
    }

    private suspend fun capsulePathFor(params: JSONObject): String? {
        val capsuleId = params.optString("capsuleId", "")
        if (capsuleId.isBlank()) return null
        return capsuleRepository.getById(capsuleId)?.voiceRecordingPath
    }

    /** 播放该胶囊录音；换段 = 旧停新播（全局单实例）。 */
    private suspend fun playVoiceRpc(params: JSONObject): JSONObject {
        val path = capsulePathFor(params) ?: return errJson("file_missing")
        if (!File(path).isFile) return errJson("file_missing")
        voicePlayback.play(params.optString("capsuleId", ""), path)
        return JSONObject()
    }

    private fun pauseVoiceRpc(): JSONObject {
        voicePlayback.pause()
        return JSONObject()
    }

    private fun seekVoiceRpc(params: JSONObject): JSONObject {
        voicePlayback.seekTo(params.optInt("positionMs", 0))
        return JSONObject()
    }

    /**
     * 长按交给系统应用打开（§3.4）：FileProvider content URI + ACTION_VIEW audio/wav +
     * chooser。chooser 而非指定「录音机」——OEM 录音机普遍只录不放，让用户在全部
     * audio/wav 处理者中一次选定。触发前先出触觉 tick（§3.4 手势契约）。
     */
    private suspend fun openVoiceExternallyRpc(params: JSONObject): JSONObject {
        voicePlayback.hapticTick()
        val fail = { reason: String -> JSONObject().put("ok", false).put("reason", reason) }
        val path = capsulePathFor(params) ?: return fail("file_missing")
        val wav = File(path)
        if (!wav.isFile) return fail("file_missing")
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            wav,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "audio/wav")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        // 预检处理者（queries 已增补 ACTION_VIEW audio/*）；无处理者提前回 no_handler，
        // SPA toast「没有可用的音频应用」而不弹空 chooser。
        if (intent.resolveActivity(context.packageManager) == null) return fail("no_handler")
        val chooser = Intent.createChooser(intent, "用其他应用打开")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(chooser) }
            .fold(
                onSuccess = { JSONObject().put("ok", true) },
                onFailure = { fail("start_failed") },
            )
    }

    // ── α4 dataChanged 增量载荷 ─────────────────────────────────────────────────────

    private fun emitDataChanged(reason: String, capsule: FlashCapsule?) {
        val payload = JSONObject().put("reason", reason)
        if (capsule != null) {
            payload.put("capsuleIds", JSONArray().put(capsule.id))
            payload.put("dates", JSONArray().put(localDate(capsule.createdAt)))
        }
        emit("dataChanged", payload.toString())
    }

    /** 供 WebView 之外的入口（分享入库等）广播增量刷新（R-01 单一数据源）。 */
    fun notifyCapsuleChanged(reason: String, capsule: FlashCapsule?) = emitDataChanged(reason, capsule)

    // ── JSON 序列化 ────────────────────────────────────────────────────────────────

    private fun CapsuleListItemRow.toListItemJson(): JSONObject {
        // 先剥 markdown 图片/链接/任务标记再截断：否则截断会切断 ![](/media/…) 的右括号，
        // 前端 previewFromContent 正则匹配失败，原始 markdown 会泄漏到卡片预览。
        val plain = content
            .replace(Regex("!\\[([^\\]]*)\\]\\([^)]*\\)"), "$1")
            .replace(Regex("\\[([^\\]]*)\\]\\([^)]*\\)"), "$1")
            .replace(Regex("^\\s*[-*+]\\s+\\[( |x|X)\\]\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("^\\s*[-*+]\\s+", RegexOption.MULTILINE), "")
        val preview = if (plain.length > LIST_PREVIEW_MAX_CHARS) {
            plain.take(LIST_PREVIEW_MAX_CHARS) + "…"
        } else {
            plain
        }
        return JSONObject()
            .put("id", id)
            .put("content", preview)
            .put("capsuleType", capsuleType)
            .put("contentMode", contentMode)
            .put("inputMethod", inputMethod)
            .put("source", source)
            .put("attributionSource", attributionSource ?: JSONObject.NULL)
            .put("createdAt", createdAt)
            .put("updatedAt", updatedAt)
            .put("isPinned", isPinned)
            .put("isFavorite", isFavorite)
            .put("tags", parseTagsArray(tags))
            .put("relatedCapsuleId", relatedCapsuleId ?: JSONObject.NULL)
            .put("todoTotalCount", todoTotalCount)
            .put("todoCompletedCount", todoCompletedCount)
            .put("mediaCount", mediaCount)
            .put("firstMediaUri", firstMediaUri?.let { sameOriginMediaUrl(it) } ?: JSONObject.NULL)
            // 卡片微缩略图（前 4 张，同源 URL）；无附件则为空数组
            .put(
                "mediaPreviewUris",
                JSONArray(
                    (mediaUrisCsv ?: "")
                        .split('|')
                        .filter { it.isNotBlank() }
                        .map { sameOriginMediaUrl(it) },
                ),
            )
            .put("hasVoice", hasVoice)
    }

    private fun parseTagsArray(tagsJson: String?): JSONArray {
        if (tagsJson.isNullOrBlank()) return JSONArray()
        return runCatching { JSONArray(tagsJson) }.getOrDefault(JSONArray())
    }

    private fun capsuleToJson(c: FlashCapsule): JSONObject {
        return JSONObject()
            .put("id", c.id)
            .put("content", c.content)
            .put("capsuleType", c.capsuleType)
            .put("contentMode", c.contentMode)
            .put("inputMethod", c.inputMethod)
            .put("tags", parseTagsArray(c.tags))
            .put("source", c.triggerSource)
            .put("attributionSource", c.attributionSource ?: JSONObject.NULL)
            .put("voiceRecordingPath", c.voiceRecordingPath ?: JSONObject.NULL)
            .put("isPinned", c.isPinned)
            .put("isFavorite", c.isFavorite)
            .put("relatedCapsuleId", c.relatedCapsuleId ?: JSONObject.NULL)
            .put("createdAt", c.createdAt)
            .put("updatedAt", c.updatedAt)
    }

    private fun todoToJson(id: Long, text: String, completed: Boolean, order: Int): JSONObject =
        JSONObject()
            .put("id", id)
            .put("text", text)
            .put("completed", completed)
            .put("order", order)

    /** file://（filesDir/attachments/…）→ 同源 /media/<fileName>，供 WebView <img> 直接加载。 */
    private fun sameOriginMediaUrl(uri: String): String {
        val base = context.filesDir.canonicalPath
        val attachmentsRoot = java.io.File(context.filesDir, "attachments").canonicalPath
        val path = runCatching { android.net.Uri.parse(uri).path }.getOrNull() ?: return uri
        val canonical = runCatching { java.io.File(path).canonicalPath }.getOrNull() ?: return uri
        if (!canonical.startsWith(attachmentsRoot + java.io.File.separator)) return uri
        val name = canonical.removePrefix(attachmentsRoot + java.io.File.separator)
        return "/media/" + java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
    }

    private fun mediaToJson(
        id: Long,
        uri: String,
        mimeType: String,
        width: Int?,
        height: Int?,
        sizeBytes: Long?,
        order: Int,
    ): JSONObject =
        JSONObject()
            .put("id", id)
            .put("uri", sameOriginMediaUrl(uri))
            .put("mimeType", mimeType)
            .put("width", width ?: JSONObject.NULL)
            .put("height", height ?: JSONObject.NULL)
            .put("sizeBytes", sizeBytes ?: JSONObject.NULL)
            .put("order", order)

    /** 把字符串作为 JS 字符串字面量安全内联。 */
    private fun jstring(value: String): String = JSONObject.quote(value)

    fun dispose() {
        scope.cancel()
    }
}
