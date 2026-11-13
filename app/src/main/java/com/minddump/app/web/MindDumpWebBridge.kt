package com.minddump.app.web

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.MediaDraft
import com.minddump.core.data.TodoLineDraft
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
import com.minddump.core.voice.SherpaOnnxModelInstaller
import com.minddump.core.voice.VoiceCapture
import dagger.hilt.android.qualifiers.ApplicationContext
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    private val sherpaVoiceCapture: VoiceCapture? = null,
) {
    private val modelInstaller = SherpaOnnxModelInstaller(context)

    companion object {
        private const val TAG = "MindDumpWebBridge"
        private const val MAX_BUFFERED_EVENTS = 32
        private const val LIST_PREVIEW_MAX_CHARS = 200
        private val EVENT_BUFFERING_WHITE_LIST = setOf("trigger", "dataChanged")
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rpcCounter = AtomicLong(0)

    private val _modelInstallState = MutableStateFlow<ModelInstallState>(ModelInstallState.Idle)
    val modelInstallState: StateFlow<ModelInstallState> = _modelInstallState.asStateFlow()

    /** Native → JS 事件与 rpc 回填统一经此 evaluate 通道（WebView 注入）。 */
    var onEvaluateJs: ((String) -> Unit)? = null

    var eventDispatcher: ((String, String) -> Unit)? = null

    fun emit(event: String, payload: String = "{}") {
        val dispatch: (() -> Unit)? = if (!webReady && event in EVENT_BUFFERING_WHITE_LIST) {
            synchronized(pendingEvents) {
                if (pendingEvents.size >= MAX_BUFFERED_EVENTS) pendingEvents.removeFirst()
                pendingEvents.addLast(event to payload)
            }
            null
        } else {
            { eventDispatcher?.invoke(event, payload) }
        }
        if (dispatch != null) mainHandler.post(dispatch)
    }

    /** α2 `pickMedia`：真 ActivityResult 桥（WebView 注入 launcher），
     *  选毕以 `mediaPicked {uris:[…]}` 事件回传 SPA。 */
    var mediaPicker: (() -> Unit)? = null

    private val pendingEvents = ArrayDeque<Pair<String, String>>()

    @Volatile
    private var webReady = false

    init {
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

    // ── v2 RPC（唯一异步入口） ─────────────────────────────────────────────────────

    @JavascriptInterface
    fun rpc(json: String) {
        val request = runCatching { JSONObject(json) }.getOrNull() ?: return
        val id = request.optLong("id", rpcCounter.incrementAndGet())
        val method = request.optString("method", "")
        val params = request.optJSONObject("params") ?: JSONObject()
        scope.launch {
            val response = JSONObject()
            try {
                val result = dispatchRpc(method, params)
                response.put("id", id)
                response.put("ok", true)
                response.put("result", result ?: JSONObject.NULL)
            } catch (t: Throwable) {
                Log.e(TAG, "rpc $method failed", t)
                response.put("id", id)
                response.put("ok", false)
                response.put("error", t.message ?: t.javaClass.simpleName)
            }
            val responseJson = response.toString()
            mainHandler.post {
                onEvaluateJs?.invoke("window.__mdBridgeResult && window.__mdBridgeResult($id, ${jstring(responseJson)})")
                    ?: Log.w(TAG, "onEvaluateJs missing (WebView not attached)")
            }
        }
    }

    private suspend fun dispatchRpc(method: String, params: JSONObject): Any? {
        return when (method) {
            "webReady" -> {
                webReady = true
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
            "toggleTodoItem" -> toggleTodoItemRpc(params)
            "deleteTodoItem" -> deleteTodoItemRpc(params)
            "reorderTodoItems" -> reorderTodoItemsRpc(params)
            "getMediaItems" -> getMediaItemsRpc(params)
            "attachMediaItems" -> attachMediaItemsRpc(params)
            "deleteMedia" -> deleteMediaRpc(params)
            "pickMedia" -> pickMediaRpc()
            "getSettings" -> getSettingsRpc()
            "updateSettings" -> updateSettingsRpc(params)
            "startVoiceCapture" -> startVoiceCaptureRpc()
            "stopVoiceCapture" -> stopVoiceCaptureRpc()
            "isVoiceModelInstalled" -> isVoiceModelInstalledRpc()
            "ensureVoiceEngine" -> ensureVoiceEngineRpc()
            "getAppInfo" -> JSONObject().put("bridgeVersion", 2)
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
            eventDispatcher?.invoke(event, payload)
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

    /** α2（C-2 修复）：saveCapsule 全量持久化 —— content + todo 轨道 + 媒体 + 来源行。 */
    private suspend fun saveCapsuleRpc(params: JSONObject): JSONObject {
        val capsuleJson = params.optJSONObject("capsule") ?: params
        val id = capsuleJson.optString("id", "").trim()
        val content = capsuleJson.optString("content", "")
        val type = capsuleJson.optString("capsuleType", CapsuleTypeValues.BLUE).ifBlank { CapsuleTypeValues.BLUE }
        val inputMethod = capsuleJson.optString("inputMethod", "manual").ifBlank { "manual" }
        val source = capsuleJson.optString("source", "web").ifBlank { "web" }
        val attributionSource = capsuleJson.optString("attributionSource", "").takeIf { it.isNotBlank() }
        val todoArr = capsuleJson.optJSONArray("todoItems")
        val mediaArr = capsuleJson.optJSONArray("mediaItems")

        val todos = todoArr?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val text = o.optString("text", "").trim()
                if (text.isEmpty()) null else TodoLineDraft(text, o.optBoolean("completed", false))
            }
        }.orEmpty()

        val media = mediaArr?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val uri = o.optString("uri", "").trim()
                if (uri.isEmpty()) null else MediaDraft(
                    uri = uri,
                    mimeType = o.optString("mimeType", "image/*"),
                    width = o.optInt("width", -1).takeIf { it > 0 },
                    height = o.optInt("height", -1).takeIf { it > 0 },
                    sizeBytes = o.optLong("sizeBytes", -1).takeIf { it > 0 },
                )
            }
        }.orEmpty()

        val savedId: String = if (id.isEmpty()) {
            if (todos.isNotEmpty()) {
                capsuleRepository.insertTodoCapsule(
                    lines = todos,
                    capsuleType = type,
                    inputMethod = inputMethod,
                    source = source,
                ).getOrElse { throw it }
            } else {
                capsuleRepository.insertNew(
                    rawContent = content,
                    capsuleType = type,
                    inputMethod = inputMethod,
                    source = source,
                ).getOrElse { throw it }
            }
        } else {
            if (todos.isNotEmpty()) {
                capsuleRepository.replaceTodoItems(id, todos, type).getOrElse { throw it }
                id
            } else {
                capsuleRepository.updateExisting(id = id, rawContent = content, capsuleType = type)
                    .getOrElse { throw it }
                id
            }
        }

        // 媒体轨道：显式传入 mediaItems（含空数组=清空）才触碰；TODO 胶囊由 replaceMediaItems 拒绝
        if (mediaArr != null) {
            capsuleRepository.replaceMediaItems(savedId, media).getOrElse { throw it }
        }
        if (attributionSource != null) {
            capsuleRepository.updateAttributionSource(savedId, attributionSource)
        }

        emitDataChanged(reason = "save", capsule = capsuleRepository.getById(savedId))
        return JSONObject().put("id", savedId)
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

    private suspend fun addTodoItemRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val text = params.optString("text", "").trim()
        if (text.isEmpty()) throw IllegalArgumentException("empty_todo_text")
        val capsule = capsuleRepository.getById(capsuleId)
            ?: throw IllegalStateException("capsule_not_found:$capsuleId")
        val existing = capsuleRepository.listTodoItemsSync(capsuleId)
        capsuleRepository.replaceTodoItems(
            capsuleId,
            existing.map { TodoLineDraft(it.content, it.isDone) } + TodoLineDraft(text, false),
            capsule.capsuleType,
        ).getOrElse { throw it }
        emitDataChanged("todoAdd", capsuleRepository.getById(capsuleId))
        return JSONObject().put("order", existing.size)
    }

    private suspend fun updateTodoItemRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val index = params.getInt("index")
        val text = params.optString("text", "").trim()
        val capsule = capsuleRepository.getById(capsuleId)
            ?: throw IllegalStateException("capsule_not_found:$capsuleId")
        val todos = capsuleRepository.listTodoItemsSync(capsuleId)
        if (index !in todos.indices) throw IndexOutOfBoundsException("todo_index:$index")
        if (text.isEmpty()) throw IllegalArgumentException("empty_todo_text")
        val lines = todos.mapIndexed { i, t ->
            if (i == index) TodoLineDraft(text, t.isDone) else TodoLineDraft(t.content, t.isDone)
        }
        capsuleRepository.replaceTodoItems(capsuleId, lines, capsule.capsuleType).getOrElse { throw it }
        emitDataChanged("todoUpdate", capsuleRepository.getById(capsuleId))
        return JSONObject()
    }

    private suspend fun toggleTodoItemRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val index = params.getInt("index")
        val todos = capsuleRepository.listTodoItemsSync(capsuleId)
        if (index !in todos.indices) throw IndexOutOfBoundsException("todo_index:$index")
        capsuleRepository.toggleTodoItemDone(todos[index].id, !todos[index].isDone).getOrElse { throw it }
        emitDataChanged("todoToggle", capsuleRepository.getById(capsuleId))
        return JSONObject()
    }

    private suspend fun deleteTodoItemRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val index = params.getInt("index")
        val capsule = capsuleRepository.getById(capsuleId)
            ?: throw IllegalStateException("capsule_not_found:$capsuleId")
        val todos = capsuleRepository.listTodoItemsSync(capsuleId)
        if (index !in todos.indices) throw IndexOutOfBoundsException("todo_index:$index")
        val lines = todos.filterIndexed { i, _ -> i != index }
            .map { TodoLineDraft(it.content, it.isDone) }
        if (lines.isEmpty()) {
            capsuleRepository.convertTodoCapsuleToNote(capsuleId, CapsuleTypeValues.BLUE)
                .getOrElse { throw it }
        } else {
            capsuleRepository.replaceTodoItems(capsuleId, lines, capsule.capsuleType)
                .getOrElse { throw it }
        }
        emitDataChanged("todoDelete", capsuleRepository.getById(capsuleId))
        return JSONObject()
    }

    private suspend fun reorderTodoItemsRpc(params: JSONObject): JSONObject {
        val capsuleId = params.optString("capsuleId", "")
        val from = params.getInt("from")
        val to = params.getInt("to")
        val capsule = capsuleRepository.getById(capsuleId)
            ?: throw IllegalStateException("capsule_not_found:$capsuleId")
        val todos = capsuleRepository.listTodoItemsSync(capsuleId)
        if (from !in todos.indices || to !in todos.indices) {
            throw IndexOutOfBoundsException("todo_index:$from/$to")
        }
        val mutable = todos.toMutableList()
        val item = mutable.removeAt(from)
        mutable.add(to, item)
        capsuleRepository.replaceTodoItems(
            capsuleId,
            mutable.map { TodoLineDraft(it.content, it.isDone) },
            capsule.capsuleType,
        ).getOrElse { throw it }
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
            val uri = o.optString("uri", "").trim()
            if (uri.isEmpty()) null else MediaDraft(
                uri = uri,
                mimeType = o.optString("mimeType", "image/*"),
                width = o.optInt("width", -1).takeIf { it > 0 },
                height = o.optInt("height", -1).takeIf { it > 0 },
                sizeBytes = o.optLong("sizeBytes", -1).takeIf { it > 0 },
            )
        }
        capsuleRepository.appendMediaItems(capsuleId, drafts).getOrElse { throw it }
        emitDataChanged("mediaAttach", capsuleRepository.getById(capsuleId))
        return JSONObject()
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

    /** α2（C-5 修复）：真 ActivityResult 桥 —— 结果以 `mediaPicked {uris}` 事件回传。 */
    private fun pickMediaRpc(): JSONObject {
        val picker = mediaPicker ?: throw IllegalStateException("media_picker_not_available")
        mainHandler.post { picker() }
        return JSONObject().put("pending", true)
    }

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
        return JSONObject()
            .put("isVolumeTriggerEnabled", s.isVolumeTriggerEnabled)
            .put("volumeTriggerKey", s.volumeTriggerKey.dbValue)
            .put("longPressThresholdMs", s.longPressThresholdMs)
            .put("volumeHoldAutorecordArmMs", s.volumeHoldAutorecordArmMs)
            .put("volumeKeyKeyboardThresholdMs", s.volumeKeyKeyboardThresholdMs)
            .put("autoCleanupImages", s.autoCleanupImages)
            .put("showSmartSidebarHandle", s.showSmartSidebarHandle)
            .put("thresholds", thresholds)
    }

    // ── 语音（v2 rpc 形态；模型安装由独立状态机承担） ─────────────────────────────

    private fun startVoiceCaptureRpc(): JSONObject {
        val vc = sherpaVoiceCapture ?: return errJson("voice_capture_not_available")
        if (!vc.isModelInstalled()) return errJson("model_not_installed")
        // TA-04：引擎加载移到 IO 协程（原 runBlocking 在 Main 上会卡 UI 数秒）；录音本身在主线程启动。
        scope.launch {
            runCatching {
                vc.ensureEngineLoaded()
                mainHandler.post {
                    vc.startRecording(
                        onPartialText = { text -> emit("voicePartial", """{"text":${JSONObject.quote(text)}}""") },
                        onFinalText = { text -> emit("voiceFinal", """{"text":${JSONObject.quote(text)}}""") },
                        onError = { emit("voiceError", """{"error":"recognition_failed"}""") },
                        onInputLevel = { level -> emit("voiceLevel", """{"level":$level}""") },
                        onInputPcmSamples = null,
                        pcmPreviewSamples = 0,
                        pcmOutputFile = null,
                    )
                }
            }.onFailure { Log.e(TAG, "startVoiceCapture failed", it) }
        }
        return JSONObject()
    }

    private fun stopVoiceCaptureRpc(): JSONObject {
        val vc = sherpaVoiceCapture ?: return errJson("voice_capture_not_available")
        vc.stopRecording()
        return JSONObject()
    }

    private fun isVoiceModelInstalledRpc(): JSONObject =
        JSONObject().put("installed", sherpaVoiceCapture?.isModelInstalled() == true)

    private fun ensureVoiceEngineRpc(): JSONObject {
        val vc = sherpaVoiceCapture ?: return errJson("voice_capture_not_available")
        scope.launch { runCatching { vc.ensureEngineLoaded() } }
        return JSONObject()
    }

    private fun errJson(code: String): JSONObject = JSONObject().put("error", code)

    // ── α4 dataChanged 增量载荷 ─────────────────────────────────────────────────────

    private fun emitDataChanged(reason: String, capsule: FlashCapsule?) {
        val payload = JSONObject().put("reason", reason)
        if (capsule != null) {
            payload.put("capsuleIds", JSONArray().put(capsule.id))
            payload.put("dates", JSONArray().put(localDate(capsule.createdAt)))
        }
        emit("dataChanged", payload.toString())
    }

    // ── JSON 序列化 ────────────────────────────────────────────────────────────────

    private fun CapsuleListItemRow.toListItemJson(): JSONObject {
        val preview = if (content.length > LIST_PREVIEW_MAX_CHARS) {
            content.take(LIST_PREVIEW_MAX_CHARS) + "…"
        } else {
            content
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
