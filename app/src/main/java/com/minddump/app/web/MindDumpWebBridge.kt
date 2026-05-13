package com.minddump.app.web

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.webkit.JavascriptInterface
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.TodoLineDraft
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.domain.FlashCapsule
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import com.minddump.core.voice.SherpaOnnxModelInstaller
import com.minddump.service.settings.AccessibilityStatusChecker
import com.minddump.service.settings.AutostartPermissionHelper
import com.minddump.service.settings.OverlayPermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * Model installation state, surfaced via [MindDumpWebBridge.modelInstallState].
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
 * JavaScript bridge exposed as `__mdBridge` in the WebView.
 *
 * All capsule CRUD methods use synchronous @JavascriptInterface return values
 * (bridging coroutines via runBlocking). Settings and voice capture use the
 * internal [scope] for async work.
 */
@Singleton
class MindDumpWebBridge @Inject constructor(
    private val capsuleRepository: CapsuleRepository,
    private val settingsStore: TriggerSettingsStore,
    @ApplicationContext private val context: Context,
    private val accessibilityStatusChecker: AccessibilityStatusChecker,
    private val sherpaVoiceCapture: SherpaOfflineVoiceCapture? = null,
) {
    private val modelInstaller = SherpaOnnxModelInstaller(context)

    companion object {
        private const val TAG = "MindDumpWebBridge"
    }

    private val _modelInstallState = MutableStateFlow<ModelInstallState>(ModelInstallState.Idle)
    val modelInstallState: StateFlow<ModelInstallState> = _modelInstallState.asStateFlow()

    var eventDispatcher: ((String, String) -> Unit)? = null

    fun emit(event: String, payload: String = "{}") {
        eventDispatcher?.invoke(event, payload)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Auto-install model from bundled assets on first launch
    init {
        Log.d(TAG, "WebBridge init: installed=${modelInstaller.isInstalled()}, hasBundled=${modelInstaller.hasBundledModel()}")
        if (!modelInstaller.isInstalled() && modelInstaller.hasBundledModel()) {
            Log.d(TAG, "Starting auto model install from assets ...")
            _modelInstallState.value = ModelInstallState.Installing(0f)
            scope.launch(Dispatchers.IO) {
                modelInstaller.installBlocking { progress ->
                    _modelInstallState.value = ModelInstallState.Installing(progress)
                    Log.d(TAG, "Model install progress: $progress")
                }.onFailure { e ->
                    Log.e(TAG, "Auto model install failed", e)
                    _modelInstallState.value = ModelInstallState.Failed(e.message ?: "未知错误")
                }.onSuccess {
                    Log.d(TAG, "Auto model install completed successfully")
                    _modelInstallState.value = ModelInstallState.Complete
                }
            }
        } else {
            _modelInstallState.value = ModelInstallState.NotNeeded
        }
    }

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
    fun listActiveCapsules(): String {
        return try {
            val result = runBlocking {
                capsuleRepository.observeActiveDesc().first()
                    .map { capsuleToJson(it) }
            }
            JSONArray(result).toString()
        } catch (e: Exception) {
            Log.e(TAG, "listActiveCapsules failed", e)
            "[]"
        }
    }

    @JavascriptInterface
    fun saveCapsule(json: String): String {
        Log.d(TAG, "saveCapsule called with: $json")
        return try {
            val obj = JSONObject(json)
            val id = obj.optString("id", "")
            val content = obj.optString("content", "")
            val type = webColorToCoreType(obj.optString("capsuleType", CapsuleTypeValues.BLUE))
            val source = obj.optString("source", "web")

            val result = if (id.isEmpty()) {
                runBlocking {
                    capsuleRepository.insertNew(
                        rawContent = content,
                        capsuleType = type,
                        inputMethod = InputMethodValues.MANUAL,
                        source = source.ifBlank { "web" },
                    )
                }
            } else {
                runBlocking {
                    capsuleRepository.updateExisting(
                        id = id,
                        rawContent = content,
                        capsuleType = type,
                    )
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
    fun restoreCapsule(id: String): String {
        runBlocking { capsuleRepository.restoreById(id) }
        return "{}"
    }

    @JavascriptInterface
    fun togglePin(id: String): String {
        runBlocking { capsuleRepository.togglePinned(id) }
        return "{}"
    }

    // =========================================================================
    // Todo items
    // =========================================================================

    @JavascriptInterface
    fun replaceTodoItems(capsuleId: String, linesJson: String): String {
        return try {
            val lines = JSONArray(linesJson).let { arr ->
                (0 until arr.length()).map { i ->
                    val obj = arr.getJSONObject(i)
                    TodoLineDraft(
                        text = obj.optString("text", ""),
                        isDone = obj.optBoolean("completed", false),
                    )
                }
            }
            val capsule = runBlocking { capsuleRepository.getById(capsuleId) }
                ?: return """{"error":"capsule_not_found"}"""

            val result = runBlocking {
                capsuleRepository.replaceTodoItems(capsuleId, lines, capsule.capsuleType)
            }
            result.fold(
                onSuccess = { "{}" },
                onFailure = { e -> """{"error":"${e.message}"}""" },
            )
        } catch (e: Exception) {
            Log.e(TAG, "replaceTodoItems failed", e)
            """{"error":"${e.message}"}"""
        }
    }

    @JavascriptInterface
    fun toggleTodoDone(itemId: Long, isDone: Boolean): String {
        return try {
            val result = runBlocking { capsuleRepository.toggleTodoItemDone(itemId, isDone) }
            result.fold(
                onSuccess = { "{}" },
                onFailure = { e -> """{"error":"${e.message}"}""" },
            )
        } catch (e: Exception) {
            Log.e(TAG, "toggleTodoDone failed", e)
            """{"error":"${e.message}"}"""
        }
    }

    @JavascriptInterface
    fun addTodoItem(capsuleId: String, text: String): String {
        return try {
            val result = runBlocking {
                val capsule = capsuleRepository.getById(capsuleId) ?: return@runBlocking null
                val existingTodos = capsuleRepository.observeTodoItems(capsuleId).first()
                val lines = existingTodos.map {
                    TodoLineDraft(it.content, it.isDone)
                } + TodoLineDraft(text, false)
                capsuleRepository.replaceTodoItems(capsuleId, lines, capsule.capsuleType)
                existingTodos.size
            } ?: return "null"
            JSONObject().apply {
                put("text", text)
                put("completed", false)
                put("order", result)
            }.toString()
        } catch (e: Exception) {
            Log.e(TAG, "addTodoItem failed", e)
            "null"
        }
    }

    @JavascriptInterface
    fun toggleTodoItem(capsuleId: String, index: Int): String {
        return try {
            runBlocking {
                val todos = capsuleRepository.observeTodoItems(capsuleId).first()
                if (index in todos.indices) {
                    capsuleRepository.toggleTodoItemDone(todos[index].id, !todos[index].isDone)
                }
            }
            "{}"
        } catch (e: Exception) {
            Log.e(TAG, "toggleTodoItem failed", e)
            "{}"
        }
    }

    @JavascriptInterface
    fun updateTodoItem(capsuleId: String, index: Int, text: String): String {
        return try {
            runBlocking {
                val todos = capsuleRepository.observeTodoItems(capsuleId).first()
                if (index in todos.indices) {
                    val updated = todos.toMutableList().also {
                        it[index] = it[index].copy(content = text)
                    }
                    val lines = updated.map { TodoLineDraft(it.content, it.isDone) }
                    capsuleRepository.replaceTodoItems(capsuleId, lines, CapsuleTypeValues.ORANGE)
                }
            }
            "{}"
        } catch (e: Exception) {
            Log.e(TAG, "updateTodoItem failed", e)
            "{}"
        }
    }

    @JavascriptInterface
    fun deleteTodoItem(capsuleId: String, index: Int): String {
        return try {
            runBlocking {
                val todos = capsuleRepository.observeTodoItems(capsuleId).first()
                if (index in todos.indices) {
                    val filtered = todos.filterIndexed { i, _ -> i != index }
                    val lines = filtered.map { TodoLineDraft(it.content, it.isDone) }
                    capsuleRepository.replaceTodoItems(capsuleId, lines, CapsuleTypeValues.ORANGE)
                }
            }
            "{}"
        } catch (e: Exception) {
            Log.e(TAG, "deleteTodoItem failed", e)
            "{}"
        }
    }

    @JavascriptInterface
    fun reorderTodoItems(capsuleId: String, fromIndex: Int, toIndex: Int): String {
        return try {
            runBlocking {
                val todos = capsuleRepository.observeTodoItems(capsuleId).first()
                if (fromIndex in todos.indices && toIndex in todos.indices) {
                    val mutable = todos.toMutableList()
                    val item = mutable.removeAt(fromIndex)
                    mutable.add(toIndex, item)
                    val lines = mutable.map { TodoLineDraft(it.content, it.isDone) }
                    capsuleRepository.replaceTodoItems(capsuleId, lines, CapsuleTypeValues.ORANGE)
                }
            }
            "{}"
        } catch (e: Exception) {
            Log.e(TAG, "reorderTodoItems failed", e)
            "{}"
        }
    }

    // =========================================================================
    // Media
    // =========================================================================

    @JavascriptInterface
    fun addMedia(capsuleId: String, uri: String, mimeType: String): String {
        return try {
            val ext = guessExtension(mimeType)
            val fileName = "${UUID.randomUUID()}$ext"
            val targetDir = File(context.filesDir, "attachments")
            targetDir.mkdirs()
            val targetFile = File(targetDir, fileName)

            val sourceUri = Uri.parse(uri)
            if (uri.startsWith("data:")) {
                val base64 = uri.substringAfter(',')
                val bytes = Base64.getDecoder().decode(base64)
                FileOutputStream(targetFile).use { it.write(bytes) }
            } else {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    targetFile.outputStream().use { output -> input.copyTo(output) }
                } ?: run { targetFile.delete(); return """{"error":"cannot_read_source"}""" }
            }

            val fileUri = targetFile.toURI().toString()

            val capsule = runBlocking { capsuleRepository.getById(capsuleId) }
                ?: run { targetFile.delete(); return """{"error":"capsule_not_found"}""" }
            if (capsule.contentMode == ContentModeValues.TODO) {
                targetFile.delete()
                return """{"error":"todo_mode_media_not_supported"}"""
            }

            val result = runBlocking {
                capsuleRepository.addMedia(capsuleId, fileUri, mimeType, targetFile.length())
            }
            result.fold(
                onSuccess = { item ->
                    JSONObject().apply {
                        put("id", item.id)
                        put("uri", item.uri)
                        put("mimeType", item.mimeType)
                        put("sortOrder", item.sortOrder)
                    }.toString()
                },
                onFailure = { e ->
                    targetFile.delete()
                    """{"error":"${e.message}"}"""
                },
            )
        } catch (e: Exception) {
            Log.e(TAG, "addMedia failed", e)
            """{"error":"${e.message}"}"""
        }
    }

    @JavascriptInterface
    fun removeMedia(mediaId: Long): String {
        return try {
            val result = runBlocking { capsuleRepository.removeMediaItem(mediaId) }
            result.fold(
                onSuccess = { "{}" },
                onFailure = { e -> """{"error":"${e.message}"}""" },
            )
        } catch (e: Exception) {
            Log.e(TAG, "removeMedia failed", e)
            """{"error":"${e.message}"}"""
        }
    }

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
    fun listDeletedCapsules(): String {
        return try {
            val result = runBlocking {
                capsuleRepository.observeDeletedDesc().first()
                    .map { capsuleToJson(it) }
            }
            JSONArray(result).toString()
        } catch (e: Exception) {
            Log.e(TAG, "listDeletedCapsules failed", e)
            "[]"
        }
    }

    @JavascriptInterface
    fun deleteHardAllArchived(): String {
        return try {
            runBlocking { capsuleRepository.deleteHardAllArchived() }
            "{}"
        } catch (e: Exception) {
            Log.e(TAG, "deleteHardAllArchived failed", e)
            """{"error":"delete_failed"}"""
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
    // Voice capture
    // =========================================================================

    @Volatile
    private var voiceCaptureActive = false

    @JavascriptInterface
    fun startVoiceCapture(mode: String): String {
        val sv = sherpaVoiceCapture ?: return """{"error":"voice_unavailable"}"""
        if (voiceCaptureActive) return """{"error":"already_recording"}"""
        if (!sv.isModelInstalled()) return """{"error":"model_not_installed"}"""
        voiceCaptureActive = true
        val pcmTap = File(context.cacheDir, "web_voice_${System.currentTimeMillis()}.pcm")

        val isContinuous = mode == "continuous"
        val started = if (isContinuous) {
            sv.startContinuousRecording(
                pcmOutputFile = pcmTap,
                onPartialText = { text ->
                    val escaped = JSONObject.quote(text)
                    emit("voicePartial", """{"text":$escaped}""")
                },
                onError = {
                    voiceCaptureActive = false
                    emit("voiceError", """{"reason":"decode_failed"}""")
                },
                onInputLevel = { level ->
                    emit("voiceLevel", """{"level":$level}""")
                },
                allowStartBeforeEngineReady = true,
            )
        } else {
            sv.startRecording(
                onPartialText = { },
                onFinalText = { text ->
                    voiceCaptureActive = false
                    val escaped = JSONObject.quote(text)
                    emit("voiceFinal", """{"text":$escaped}""")
                    finalizeWebVoicePcmToWav(pcmTap)
                },
                onError = {
                    voiceCaptureActive = false
                    pcmTap.delete()
                    emit("voiceError", """{"reason":"decode_failed"}""")
                },
                onInputLevel = { level ->
                    emit("voiceLevel", """{"level":$level}""")
                },
                pcmOutputFile = pcmTap,
            )
        }
        if (!started) {
            voiceCaptureActive = false
            pcmTap.delete()
            return """{"error":"start_failed"}"""
        }
        return """{"status":"started","mode":"$mode"}"""
    }

    @JavascriptInterface
    fun stopVoiceCapture(): String {
        voiceCaptureActive = false
        sherpaVoiceCapture?.stopRecording()
        return "{}"
    }

    @JavascriptInterface
    fun playVoiceRecording(capsuleId: String): String {
        return try {
            val capsule = runBlocking { capsuleRepository.getById(capsuleId) }
                ?: return """{"error":"capsule_not_found"}"""
            val path = capsule.voiceRecordingPath
            if (path.isNullOrBlank()) return """{"error":"no_recording"}"""
            val file = File(path)
            if (!file.isFile) return """{"error":"file_not_found"}"""
            JSONObject().apply {
                put("path", path)
                put("uri", file.toURI().toString())
            }.toString()
        } catch (e: Exception) {
            Log.e(TAG, "playVoiceRecording failed", e)
            """{"error":"${e.message}"}"""
        }
    }

    @JavascriptInterface
    fun isModelInstalled(): String {
        return JSONObject().apply {
            put("installed", sherpaVoiceCapture?.isModelInstalled() ?: false)
        }.toString()
    }

    @JavascriptInterface
    fun startModelInstall(): String {
        if (sherpaVoiceCapture?.isModelInstalled() == true) return """{"status":"already_installed"}"""
        scope.launch(Dispatchers.IO) {
            modelInstaller.installBlocking { progress ->
                emit("modelInstallProgress", """{"progress":$progress}""")
            }.onFailure { e ->
                Log.e(TAG, "Model install failed", e)
                emit("modelInstallProgress", """{"progress":-1,"error":"${e.message}"}""")
            }
        }
        return """{"status":"started"}"""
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

    private fun finalizeWebVoicePcmToWav(pcm: File) {
        if (!pcm.isFile || pcm.length() < 1600L) { pcm.delete(); return }
        scope.launch(Dispatchers.IO) {
            try {
                val wav = File(pcm.parent, pcm.nameWithoutExtension + ".wav")
                com.minddump.service.flashnote.voice.VoiceRecordingPcmToWav
                    .convertPcm16MonoToWav(pcm, wav, 16_000)
                    .onFailure { pcm.delete(); return@launch }
                emit("voiceRecordingReady", """{"path":"${wav.absolutePath}"}""")
            } catch (_: Exception) { pcm.delete() }
        }
    }

    // =========================================================================
    // Permission check & request methods
    // =========================================================================

    @JavascriptInterface
    fun checkOverlayPermission(): String {
        return (try {
            OverlayPermissionHelper.canDrawOverlays(context)
        } catch (e: Exception) {
            Log.e(TAG, "checkOverlayPermission failed", e)
            false
        }).toString()
    }

    @JavascriptInterface
    fun requestOverlayPermission() {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "requestOverlayPermission failed", e)
        }
    }

    @JavascriptInterface
    fun checkAccessibilityService(): String {
        return (try {
            accessibilityStatusChecker.isServiceEnabled()
        } catch (e: Exception) {
            Log.e(TAG, "checkAccessibilityService failed", e)
            false
        }).toString()
    }

    @JavascriptInterface
    fun openAccessibilitySettings() {
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "openAccessibilitySettings failed", e)
        }
    }

    @JavascriptInterface
    fun checkAutostartPermission(): String {
        return (try {
            val result = AutostartPermissionHelper.check(context)
            result.status.name == "LIKELY_ALLOWED"
        } catch (e: Exception) {
            Log.e(TAG, "checkAutostartPermission failed", e)
            false
        }).toString()
    }

    @JavascriptInterface
    fun requestAutostartPermission() {
        try {
            AutostartPermissionHelper.openAutostartSettings(context)
        } catch (e: Exception) {
            Log.e(TAG, "requestAutostartPermission failed", e)
        }
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    /**
     * Maps legacy color-based capsule type names to the current [CapsuleType] enum names.
     * The SPA was built with the old color scheme (BLUE, RED, ORANGE, GREEN, PURPLE);
     * the core layer now uses semantic names (FLASH, IMPORTANT, TODO, CHAT, INSPIRATION).
     */
    private fun webColorToCoreType(type: String): String = when (type) {
        "BLUE" -> CapsuleType.FLASH.name
        "RED" -> CapsuleType.IMPORTANT.name
        "ORANGE" -> CapsuleType.TODO.name
        "GREEN" -> CapsuleType.CHAT.name
        "PURPLE" -> CapsuleType.INSPIRATION.name
        "FLASH", "IMPORTANT", "TODO", "CHAT", "INSPIRATION" -> type
        else -> type
    }

    /**
     * Maps current [CapsuleType] semantic names back to legacy color names for the SPA.
     */
    private fun coreTypeToWebColor(type: String): String = when (type) {
        "FLASH" -> "BLUE"
        "IMPORTANT" -> "RED"
        "TODO" -> "ORANGE"
        "CHAT" -> "GREEN"
        "INSPIRATION" -> "PURPLE"
        else -> type
    }

    /**
     * Bidirectional capsuleType mapping exposed to JavaScript.
     * - Web color name (RED, ORANGE, BLUE, GREEN, PURPLE) → Core semantic name
     * - Core semantic name (FLASH, IMPORTANT, TODO, CHAT, INSPIRATION) → Web color name
     */
    @JavascriptInterface
    fun mapCapsuleType(type: String): String {
        val forward = webColorToCoreType(type)
        if (forward != type) return forward
        val reverse = coreTypeToWebColor(type)
        if (reverse != type) return reverse
        return type
    }

    private fun parseFilter(json: String): String? {
        if (json.isBlank()) return null
        return try {
            JSONObject(json).optString("type", "").takeIf { it.isNotEmpty() }?.let { webColorToCoreType(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun capsuleToJson(c: FlashCapsule): JSONObject {
        return JSONObject().apply {
            put("id", c.id)
            put("content", c.content)
            put("capsuleType", coreTypeToWebColor(c.capsuleType))
            put("tags", JSONArray(c.tags ?: "[]"))
            put("source", c.triggerSource)
            put("attributionSource", c.attributionSource ?: JSONObject.NULL)
            put("voiceRecordingPath", c.voiceRecordingPath ?: JSONObject.NULL)
            put("todoItems", runBlocking {
                val todos = capsuleRepository.observeTodoItems(c.id).first()
                JSONArray(todos.map { JSONObject().apply {
                    put("text", it.content)
                    put("completed", it.isDone)
                    put("order", it.sortOrder)
                }})
            })
            put("mediaItems", runBlocking {
                val media = capsuleRepository.observeMediaItems(c.id).first()
                JSONArray(media.map { JSONObject().apply {
                    put("uri", it.uri)
                    put("mimeType", it.mimeType)
                    put("isVoice", it.mimeType.startsWith("audio/") || it.uri.endsWith(".wav"))
                }})
            })
            put("createdAt", c.createdAt)
            put("updatedAt", c.updatedAt)
            put("isPinned", c.isPinned)
        }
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

    private fun guessExtension(mimeType: String): String = when {
        mimeType.startsWith("image/") -> when {
            mimeType.contains("jpeg") || mimeType.contains("jpg") -> ".jpg"
            mimeType.contains("png") -> ".png"
            mimeType.contains("gif") -> ".gif"
            mimeType.contains("webp") -> ".webp"
            mimeType.contains("bmp") -> ".bmp"
            else -> ".img"
        }
        mimeType.startsWith("video/") -> when {
            mimeType.contains("mp4") -> ".mp4"
            mimeType.contains("webm") -> ".webm"
            mimeType.contains("3gpp") -> ".3gp"
            mimeType.contains("mkv") -> ".mkv"
            else -> ".vid"
        }
        mimeType.startsWith("audio/") -> when {
            mimeType.contains("mpeg") || mimeType.contains("mp3") -> ".mp3"
            mimeType.contains("wav") || mimeType.contains("wave") -> ".wav"
            mimeType.contains("ogg") || mimeType.contains("opus") -> ".ogg"
            mimeType.contains("aac") -> ".aac"
            mimeType.contains("flac") -> ".flac"
            else -> ".aud"
        }
        mimeType.contains("pdf") -> ".pdf"
        else -> ".bin"
    }
}
