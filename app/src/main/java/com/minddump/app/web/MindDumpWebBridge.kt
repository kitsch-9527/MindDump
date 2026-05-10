package com.minddump.app.web

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.webkit.JavascriptInterface
import androidx.core.content.ContextCompat
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.TodoLineDraft
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.editor.CapsuleTypeDelegate
import com.minddump.core.editor.CapsuleTypeOption
import com.minddump.core.editor.MediaDelegate
import com.minddump.core.editor.NoteImage
import com.minddump.core.editor.VoiceDelegate
import com.minddump.core.domain.FlashCapsule
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import com.minddump.core.voice.SherpaOnnxModelInstaller
import com.minddump.service.settings.AccessibilityStatusChecker
import com.minddump.service.settings.AutostartPermissionHelper
import com.minddump.service.settings.OverlayPermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * JavaScript bridge exposed as `__mdBridge` in the WebView.
 *
 * All capsule CRUD methods use synchronous @JavascriptInterface return values
 * (bridging coroutines via runBlocking). Settings and voice capture use the
 * internal [scope] for async work.
 */
@Singleton
class MindDumpWebBridge @Inject constructor(
    @ApplicationContext private val context: Context,
    private val capsuleRepository: CapsuleRepository,
    private val settingsStore: TriggerSettingsStore,
    private val sherpaVoiceCapture: SherpaOfflineVoiceCapture,
) {
    companion object {
        private const val TAG = "MindDumpWebBridge"
    }

    var eventDispatcher: ((String, String) -> Unit)? = null

    fun emit(event: String, payload: String = "{}") {
        eventDispatcher?.invoke(event, payload)
    }

    /** Call a JS function by name with optional string arguments. Dispatches as a 'callJs' event. */
    fun callJs(method: String, vararg args: String) {
        val jsonArgs = JSONArray(args).toString()
        emit("callJs", """{"method":"$method","args":$jsonArgs}""")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())

    // =========================================================================
    // Capsule CRUD
    // =========================================================================

    @JavascriptInterface
    fun getCapsuleDates(filterJson: String): String {
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }
            val filter = parseFilter(filterJson)
            val dates = runBlocking {
                capsuleRepository.observeActiveDesc().first()
                    .filter { filter == null || it.capsuleType == filter }
                    .groupBy { fmt.format(java.util.Date(it.createdAt)) }
                    .keys
                    .sortedDescending()
            }
            JSONArray(dates).toString()
        } catch (e: Exception) {
            Log.e(TAG, "getCapsuleDates failed", e)
            "[]"
        }
    }

    @JavascriptInterface
    fun getCapsulesByDate(date: String, filterJson: String): String {
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }
            val dayStart = fmt.parse(date)!!.time
            val dayEnd = dayStart + 24 * 60 * 60 * 1000
            val filter = parseFilter(filterJson)

            val result = runBlocking {
                capsuleRepository.observeActiveDesc().first()
                    .filter { c ->
                        c.createdAt in dayStart until dayEnd &&
                            (filter == null || c.capsuleType == filter)
                    }
                    .map { capsuleToJson(it) }
            }
            JSONArray(result).toString()
        } catch (e: Exception) {
            Log.e(TAG, "getCapsulesByDate failed", e)
            "[]"
        }
    }

    @JavascriptInterface
    fun getCapsule(id: String): String {
        return try {
            val capsule = runBlocking { capsuleRepository.getById(id) }
            if (capsule != null) {
                capsuleToJson(capsule).toString()
            } else {
                "null"
            }
        } catch (e: Exception) {
            Log.e(TAG, "getCapsule failed", e)
            "null"
        }
    }

    @JavascriptInterface
    fun saveCapsule(json: String): String {
        return try {
            val obj = JSONObject(json)
            val id = obj.optString("id", "")
            val content = obj.optString("content", "")
            val type = obj.optString("capsuleType", CapsuleTypeValues.BLUE)
            val source = obj.optString("source", "web")

            val result = if (id.isEmpty()) {
                val newId = runBlocking {
                    capsuleRepository.insertNew(
                        rawContent = content,
                        capsuleType = type,
                        inputMethod = InputMethodValues.MANUAL,
                        source = source.ifBlank { "web" },
                    )
                }
                // Persist attribution source for new capsules
                if (obj.has("attributionSource") && newId.isSuccess) {
                    val attrSrc = obj.optString("attributionSource", "").takeIf { !it.isNullOrBlank() }
                    newId.onSuccess { cid ->
                        runBlocking { capsuleRepository.updateAttributionSource(cid, attrSrc) }
                    }
                }
                newId
            } else {
                runBlocking {
                    capsuleRepository.updateExisting(
                        id = id,
                        rawContent = content,
                        capsuleType = type,
                    )
                }.also { result ->
                    // Persist attribution source for updated capsules
                    if (obj.has("attributionSource") && result.isSuccess) {
                        val attrSrc = obj.optString("attributionSource", "").takeIf { !it.isNullOrBlank() }
                        runBlocking { capsuleRepository.updateAttributionSource(id, attrSrc) }
                    }
                }
            }

            result.fold(
                onSuccess = { newId ->
                    JSONObject().apply { put("id", newId) }.toString()
                },
                onFailure = { e ->
                    Log.e(TAG, "saveCapsule failed", e)
                    JSONObject().apply { put("error", e.message) }.toString()
                },
            )
        } catch (e: Exception) {
            Log.e(TAG, "saveCapsule parse failed", e)
            JSONObject().apply { put("error", e.message) }.toString()
        }
    }

    @JavascriptInterface
    fun deleteCapsule(id: String): String {
        runBlocking { capsuleRepository.softDeleteById(id) }
        return "{}"
    }

    @JavascriptInterface
    fun permanentlyDeleteCapsule(id: String): String {
        runBlocking { capsuleRepository.deleteHardById(id) }
        return "{}"
    }

    @JavascriptInterface
    fun permanentlyDeleteAllArchived(): String {
        runBlocking { capsuleRepository.deleteHardAllArchived() }
        return "{}"
    }

    @JavascriptInterface
    fun restoreCapsule(id: String): String {
        runBlocking { capsuleRepository.restoreById(id) }
        return "{}"
    }

    // =========================================================================
    // Todo items
    // =========================================================================

    @JavascriptInterface
    fun addTodoItem(capsuleId: String, text: String): String {
        return try {
            runBlocking {
                val capsule = capsuleRepository.getById(capsuleId) ?: return@runBlocking "null"
                val existingTodos = capsuleRepository.listTodoItemsSync(capsuleId)
                val lines = existingTodos.map {
                    TodoLineDraft(it.content, it.isDone)
                } + TodoLineDraft(text, false)
                capsuleRepository.replaceTodoItems(capsuleId, lines, capsule.capsuleType)
                capsuleToJson(capsuleRepository.getById(capsuleId)!!).toString()
            }
        } catch (e: Exception) {
            Log.e(TAG, "addTodoItem failed", e)
            "null"
        }
    }

    @JavascriptInterface
    fun toggleTodoItem(capsuleId: String, index: Int): String {
        return try {
            runBlocking {
                val todos = capsuleRepository.listTodoItemsSync(capsuleId)
                if (index in todos.indices) {
                    capsuleRepository.toggleTodoItemDone(todos[index].id, !todos[index].isDone)
                }
                capsuleToJson(capsuleRepository.getById(capsuleId)!!).toString()
            }
        } catch (e: Exception) {
            Log.e(TAG, "toggleTodoItem failed", e)
            "null"
        }
    }

    @JavascriptInterface
    fun updateTodoItem(capsuleId: String, index: Int, text: String): String {
        return try {
            runBlocking {
                val todos = capsuleRepository.listTodoItemsSync(capsuleId)
                if (index in todos.indices) {
                    val updated = todos.toMutableList().also {
                        it[index] = it[index].copy(content = text)
                    }
                    val lines = updated.map { TodoLineDraft(it.content, it.isDone) }
                    capsuleRepository.replaceTodoItems(capsuleId, lines, CapsuleTypeValues.ORANGE)
                }
                capsuleToJson(capsuleRepository.getById(capsuleId)!!).toString()
            }
        } catch (e: Exception) {
            Log.e(TAG, "updateTodoItem failed", e)
            "null"
        }
    }

    @JavascriptInterface
    fun deleteTodoItem(capsuleId: String, index: Int): String {
        return try {
            runBlocking {
                val todos = capsuleRepository.listTodoItemsSync(capsuleId)
                if (index in todos.indices) {
                    val lines = todos.filterIndexed { i, _ -> i != index }
                        .map { TodoLineDraft(it.content, it.isDone) }
                    capsuleRepository.replaceTodoItems(capsuleId, lines, CapsuleTypeValues.ORANGE)
                }
                capsuleToJson(capsuleRepository.getById(capsuleId)!!).toString()
            }
        } catch (e: Exception) {
            Log.e(TAG, "deleteTodoItem failed", e)
            "null"
        }
    }

    @JavascriptInterface
    fun reorderTodoItems(capsuleId: String, fromIndex: Int, toIndex: Int): String {
        return try {
            runBlocking {
                val todos = capsuleRepository.listTodoItemsSync(capsuleId)
                if (fromIndex in todos.indices && toIndex in todos.indices) {
                    val mutable = todos.toMutableList()
                    val item = mutable.removeAt(fromIndex)
                    mutable.add(toIndex, item)
                    val lines = mutable.map { TodoLineDraft(it.content, it.isDone) }
                    capsuleRepository.replaceTodoItems(capsuleId, lines, CapsuleTypeValues.ORANGE)
                }
                capsuleToJson(capsuleRepository.getById(capsuleId)!!).toString()
            }
        } catch (e: Exception) {
            Log.e(TAG, "reorderTodoItems failed", e)
            "null"
        }
    }

    // =========================================================================
    // Media
    // =========================================================================

    @JavascriptInterface
    fun pickMedia(): String {
        // Media picking needs Activity context — handled via event from Android side
        return "[]"
    }

    @JavascriptInterface
    fun uploadMedia(path: String, mimeType: String): String {
        return try {
            JSONObject().apply { put("uri", path) }.toString()
        } catch (e: Exception) {
            Log.e(TAG, "uploadMedia failed", e)
            "{}"
        }
    }

    @JavascriptInterface
    fun deleteMedia(capsuleId: String, mediaIndex: Int): String {
        return try {
            runBlocking {
                val items = capsuleRepository.observeMediaItems(capsuleId).first()
                if (mediaIndex in items.indices) {
                    capsuleRepository.removeMediaItem(items[mediaIndex].id)
                }
            }
            "{}"
        } catch (e: Exception) {
            Log.e(TAG, "deleteMedia failed", e)
            "{}"
        }
    }

    // =========================================================================
    // App settings
    // =========================================================================

    @JavascriptInterface
    fun getAppSettings(): String {
        return JSONObject().apply {
            put("theme", "light")
            put("defaultCapsuleType", "BLUE")
            put("markdownEnabled", true)
        }.toString()
    }

    // =========================================================================
    // Archived (deleted) capsules
    // =========================================================================

    @JavascriptInterface
    fun getArchivedCapsuleDates(): String {
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }
            val dates = runBlocking {
                capsuleRepository.observeDeletedDesc().first()
                    .groupBy { fmt.format(java.util.Date(it.createdAt)) }
                    .keys
                    .sortedDescending()
            }
            JSONArray(dates).toString()
        } catch (e: Exception) {
            Log.e(TAG, "getArchivedCapsuleDates failed", e)
            "[]"
        }
    }

    @JavascriptInterface
    fun getArchivedCapsulesByDate(date: String): String {
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }
            val dayStart = fmt.parse(date)!!.time
            val dayEnd = dayStart + 24 * 60 * 60 * 1000

            val result = runBlocking {
                capsuleRepository.observeDeletedDesc().first()
                    .filter { it.createdAt in dayStart until dayEnd }
                    .map { capsuleToJson(it) }
            }
            JSONArray(result).toString()
        } catch (e: Exception) {
            Log.e(TAG, "getArchivedCapsulesByDate failed", e)
            "[]"
        }
    }

    // =========================================================================
    // NEW: Settings channel (TriggerSettingsStore-based)
    // =========================================================================

    @JavascriptInterface
    fun getSettings(): String {
        return try {
            val settings = runBlocking { settingsStore.settingsFlow.first() }
            settingsToJson(settings).toString()
        } catch (e: Exception) {
            Log.e(TAG, "getSettings failed", e)
            "{}"
        }
    }

    @JavascriptInterface
    fun updateSettings(json: String): String {
        return try {
            runBlocking { settingsStore.updateSettings(json) }
            "{}"
        } catch (e: Exception) {
            Log.e(TAG, "updateSettings failed", e)
            """{"error":"update_failed"}"""
        }
    }

    // =========================================================================
    // Permission check & settings navigation
    // =========================================================================

    @JavascriptInterface
    fun checkPermissions(): String {
        return try {
            val a11y = AccessibilityStatusChecker(context)
            val autostart = AutostartPermissionHelper.check(context)
            val notificationGranted = if (Build.VERSION.SDK_INT >= 33) {
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true

            val recordAudioGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            JSONObject().apply {
                put("accessibilityEnabled", a11y.isServiceEnabled() && a11y.canAccessKeyEvents())
                put("overlayPermissionGranted", OverlayPermissionHelper.canDrawOverlays(context))
                put("autostartStatus", autostart.status.name)
                put("autostartCanOpen", autostart.canOpenAutostartSettings)
                put("notificationPermissionGranted", notificationGranted)
                put("recordAudioGranted", recordAudioGranted)
            }.toString()
        } catch (e: Exception) {
            Log.e(TAG, "checkPermissions failed", e)
            "{}"
        }
    }

    @JavascriptInterface
    fun openPermissionSettings(type: String): String {
        return try {
            val intent = when (type) {
                "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                "overlay" -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                        return """{"error":"unsupported_api"}"""
                    }
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                }
                "notification" -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                "autostart" -> {
                    AutostartPermissionHelper.openAutostartSettings(context)
                    return "{}"
                }
                "microphone" -> {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                }
                else -> return """{"error":"unknown_type"}"""
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "{}"
        } catch (e: Exception) {
            Log.e(TAG, "openPermissionSettings failed", e)
            """{"error":"${e.message}"}"""
        }
    }

    // =========================================================================
    // Voice capture (Sherpa-ONNX offline ASR)
    // =========================================================================

    @JavascriptInterface
    fun startVoiceCapture(): String {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        )
        if (granted != PackageManager.PERMISSION_GRANTED) {
            emit("voicePermissionDenied", """{"reason":"RECORD_AUDIO not granted"}""")
            return """{"error":"permission_denied","type":"RECORD_AUDIO"}"""
        }
        if (!sherpaVoiceCapture.isModelInstalled()) {
            return JSONObject().apply {
                put("error", "model_not_installed")
            }.toString()
        }
        mainHandler.post {
            runBlocking { sherpaVoiceCapture.ensureEngineLoaded() }
            sherpaVoiceCapture.startRecording(
                onPartialText = { text ->
                    emit("voicePartial", """{"text":${JSONObject.quote(text)}}""")
                },
                onFinalText = { text ->
                    emit("voiceFinal", """{"text":${JSONObject.quote(text)}}""")
                },
                onError = {
                    emit("voiceError", """{"error":"recognition failed"}""")
                },
                onInputLevel = { level ->
                    emit("voiceLevel", """{"level":$level}""")
                },
            )
        }
        return "{}"
    }

    @JavascriptInterface
    fun stopVoiceCapture(): String {
        sherpaVoiceCapture.stopRecording()
        return "{}"
    }

    @JavascriptInterface
    fun isVoiceModelInstalled(): String {
        return JSONObject().apply {
            put("installed", sherpaVoiceCapture.isModelInstalled())
        }.toString()
    }

    @JavascriptInterface
    fun ensureVoiceEngine(): String {
        mainHandler.post {
            runBlocking { sherpaVoiceCapture.ensureEngineLoaded() }
        }
        return "{}"
    }

    @JavascriptInterface
    fun getVoiceModelInstallStatus(): String {
        return JSONObject().apply {
            if (sherpaVoiceCapture.isModelInstalled()) {
                put("phase", "ready")
            } else {
                put("phase", "idle")
            }
        }.toString()
    }

    @JavascriptInterface
    fun hasBundledModelArchive(): String {
        return JSONObject().apply {
            put("bundled", SherpaOnnxModelInstaller.hasBundledModelArchive(context))
        }.toString()
    }

    @JavascriptInterface
    fun installVoiceModel(): String {
        scope.launch {
            val appCtx = context
            val fromBundled =
                SherpaOnnxModelInstaller.hasBundledModelArchive(appCtx) &&
                    !SherpaOnnxModelInstaller.isModelInstalled(appCtx)
            if (fromBundled) {
                emit("voiceModelStatus", """{"phase":"extracting","percent":null}""")
            } else {
                emit("voiceModelStatus", """{"phase":"downloading","percent":0}""")
            }
            val result = SherpaOnnxModelInstaller.downloadAndExtract(appCtx) { raw ->
                mainHandler.post {
                    val statusJson = when (raw) {
                        SherpaOnnxModelInstaller.PROGRESS_INDETERMINATE_DOWNLOAD ->
                            """{"phase":"downloading","percent":null}"""
                        SherpaOnnxModelInstaller.PROGRESS_EXTRACTING ->
                            """{"phase":"extracting","percent":null}"""
                        else -> {
                            val pct = raw.coerceIn(0, 99)
                            """{"phase":"extracting","percent":$pct}"""
                        }
                    }
                    emit("voiceModelStatus", statusJson)
                }
            }
            result.fold(
                onSuccess = {
                    emit("voiceModelStatus", """{"phase":"initializing","percent":100}""")
                    val loaded = sherpaVoiceCapture.ensureEngineLoaded()
                    if (loaded) {
                        emit("voiceModelStatus", """{"phase":"ready","percent":100}""")
                    } else {
                        emit("voiceModelStatus", """{"phase":"error","error":"Engine init failed"}""")
                    }
                },
                onFailure = { e ->
                    emit("voiceModelStatus", """{"phase":"error","error":${JSONObject.quote(e.message ?: e.toString())}}""")
                },
            )
        }
        return "{}"
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    private fun parseFilter(json: String): String? {
        if (json.isBlank()) return null
        return try {
            JSONObject(json).optString("type", "").takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun capsuleToJson(c: FlashCapsule): JSONObject {
        val media = runBlocking { capsuleRepository.listMediaItemsSync(c.id) }
        val todos = runBlocking { capsuleRepository.listTodoItemsSync(c.id) }

        @Suppress("StringTemplate")
        Log.d(TAG, "capsuleToJson: ${c.id} media=${media.size} todos=${todos.size}")

        return JSONObject().apply {
            put("id", c.id)
            put("content", c.content)
            put("capsuleType", c.capsuleType)
            put("tags", JSONArray(c.tags ?: "[]"))
            put("source", c.triggerSource)
            put("attributionSource", c.attributionSource ?: JSONObject.NULL)
            put("todoItems", JSONArray(todos.map { todo ->
                JSONObject().apply {
                    put("id", todo.id)
                    put("text", todo.content)
                    put("completed", todo.isDone)
                    put("order", todo.sortOrder)
                    put("doneAt", todo.doneAt ?: JSONObject.NULL)
                }
            }))
            put("mediaItems", JSONArray(media.map { m ->
                JSONObject().apply {
                    put("uri", mediaUriForWebView(m.uri))
                    put("mimeType", m.mimeType)
                    put("isVoice", m.mimeType.startsWith("audio/"))
                    put("fileName", m.uri.substringAfterLast('/'))
                }
            }))
            put("createdAt", c.createdAt)
            put("updatedAt", c.updatedAt)
        }
    }

    /**
     * Converts a local [file://] URI to a custom [mdimg://] URL that the WebView
     * can load via [shouldInterceptRequest]. Non-file URIs pass through unchanged.
     */
    private fun mediaUriForWebView(localUri: String): String {
        if (localUri.startsWith("file://")) {
            return "mdimg://" + localUri.removePrefix("file://")
        }
        return localUri
    }

    private fun settingsToJson(settings: TriggerSettings): JSONObject {
        return JSONObject().apply {
            put("isVolumeTriggerEnabled", settings.isVolumeTriggerEnabled)
            put("longPressThresholdMs", settings.longPressThresholdMs)
            put("volumeTriggerKey", settings.volumeTriggerKey.dbValue)
            put("volumeHoldAutorecordArmMs", settings.volumeHoldAutorecordArmMs)
            put("autoCleanupImages", settings.autoCleanupImages)
            put("showSmartSidebarHandle", settings.showSmartSidebarHandle)
            put("enableFnsSync", settings.enableFnsSync)
            put("fnsServerUrl", settings.fnsServerUrl)
            put("fnsVault", settings.fnsVault)
            put("fnsToken", settings.fnsToken)
            put("syncMode", settings.syncMode.dbValue)
            put("notePathPrefix", settings.notePathPrefix)
            put("fnsClientDeviceName", settings.fnsClientDeviceName)
            put("fnsAutoSyncOnHomeOpen", settings.fnsAutoSyncOnHomeOpen)
            put("fnsAutoSyncOnEditorOpen", settings.fnsAutoSyncOnEditorOpen)
            put("fnsPeriodicSyncIntervalSeconds", settings.fnsPeriodicSyncIntervalSeconds)
            put("multiFileFormat", settings.multiFileFormat)
            put("enableTagsInFrontmatter", settings.enableTagsInFrontmatter)
            put("useFixedTag", settings.useFixedTag)
            put("fixedTag", settings.fixedTag)
        }
    }
}

/** Bridge delegate provider that forwards editor operations to the WebView JS bridge. */
class WebViewEditorDelegateProvider(
    private val bridge: MindDumpWebBridge,
) : CapsuleTypeDelegate, MediaDelegate, VoiceDelegate {

    override val options: List<CapsuleTypeOption> get() = CAPSULE_TYPE_OPTIONS.map {
        CapsuleTypeOption(key = it.first, label = it.second)
    }
    override var selected: String = CapsuleTypeValues.BLUE

    override fun onSelect(type: String) {
        selected = type
        bridge.emit("capsuleTypeChanged", """{"type":"$type"}""")
    }

    override val items: List<NoteImage> get() = emptyList()
    override fun onPickImages() {
        bridge.callJs("window.__editor?.onPickMedia")
    }
    override fun onTakePicture() {
        bridge.callJs("window.__editor?.onTakePicture")
    }
    override fun onRemove(index: Int) {
        bridge.callJs("window.__editor?.onMediaRemove", "$index")
    }

    override val isRecording: Boolean get() = false
    override val waveform: List<Float> get() = emptyList()
    override val recordingFilePath: String? get() = null
    override fun onToggle() {
        bridge.callJs("window.__editor?.onVoiceToggle")
    }

    companion object {
        private val CAPSULE_TYPE_OPTIONS = listOf(
            CapsuleTypeValues.BLUE to "闪念",
            CapsuleTypeValues.RED to "待办",
            CapsuleTypeValues.YELLOW to "灵感",
            CapsuleTypeValues.GREEN to "聊天",
            CapsuleTypeValues.ORANGE to "笔记",
        )
    }
}
