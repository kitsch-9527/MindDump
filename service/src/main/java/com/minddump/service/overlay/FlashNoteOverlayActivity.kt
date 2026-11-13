package com.minddump.service.overlay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.lifecycleScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.media.AttachmentStore
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import com.minddump.service.EXTRA_CAPSULE_OVERLAY_FALLBACK_HINT
import com.minddump.service.EXTRA_TRIGGER_SOURCE
import com.minddump.service.EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS
import com.minddump.service.EXTRA_VOLUME_HOLD_SESSION_ID
import com.minddump.service.EXTRA_VOLUME_HOLD_VOICE
import com.minddump.service.TRIGGER_SOURCE_VOLUME_KEY
import com.minddump.service.flashnote.FlashNoteSessionManager
import com.minddump.service.flashnote.ui.FlashNoteOverlayContent
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

@AndroidEntryPoint
class FlashNoteOverlayActivity : ComponentActivity() {

    @Inject lateinit var capsuleRepository: CapsuleRepository
    @Inject lateinit var attachmentStore: AttachmentStore

    private var cameraOutputUri: Uri? = null
    private var cameraOutputFile: File? = null

    private lateinit var manager: FlashNoteSessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Restore camera output state after config change / process death
        savedInstanceState?.let { state ->
            val uri = state.getString(STATE_CAMERA_URI)
            cameraOutputUri = uri?.let { Uri.parse(it) }
            val path = state.getString(STATE_CAMERA_FILE)
            cameraOutputFile = path?.let { File(it) }
        }

        val voiceCapture = try { SherpaOfflineVoiceCapture(this) } catch (_: Exception) { null }

        manager = FlashNoteSessionManager(
            appContext = this,
            capsuleRepository = capsuleRepository,
            attachmentStore = attachmentStore,
            voiceCapture = voiceCapture,
            initialEditNoteId = null,
            enableOverlayAutoSave = true,
        )

        manager.setSourceLabel(
            intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: TRIGGER_SOURCE_VOLUME_KEY,
        )
        manager.setSpeechRecognizerHost(this)
        manager.setVolumeHoldAutoRecordArmMs(
            intent?.getLongExtra(EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS, 0L) ?: 0L,
        )
        manager.bindVolumeHoldSession(
            intent?.getBooleanExtra(EXTRA_VOLUME_HOLD_VOICE, false) == true,
            intent?.getLongExtra(EXTRA_VOLUME_HOLD_SESSION_ID, -1L) ?: -1L,
        )

        configureWindow()
        pulseTriggerFeedback()

        if (intent?.getBooleanExtra(EXTRA_CAPSULE_OVERLAY_FALLBACK_HINT, false) == true) {
            Toast.makeText(this, "叠加层不可用", Toast.LENGTH_SHORT).show()
        }

        setContent {
            MaterialTheme {
                val context = LocalContext.current
                val state by manager.uiState.collectAsState()

                val pickVisualMedia = rememberLauncherForActivityResult(
                    ActivityResultContracts.PickMultipleVisualMedia(),
                ) { uris -> manager.onAddPickedMedia(uris) }

                val takePicture = rememberLauncherForActivityResult(
                    ActivityResultContracts.TakePicture(),
                ) { success ->
                    val uri = cameraOutputUri
                    val file = cameraOutputFile
                    if (success && uri != null) {
                        manager.onAddPickedMedia(listOf(uri))
                    }
                    cameraOutputUri = null
                    cameraOutputFile?.delete()
                    cameraOutputFile = null
                }

                val requestCamera = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted) {
                        buildCameraOutputOrNull()?.let { (uri, file) ->
                            cameraOutputUri = uri
                            cameraOutputFile = file
                            takePicture.launch(uri)
                        }
                    } else {
                        discardPendingCameraOutput()
                    }
                }

                val requestRecordAudio = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted -> if (granted) manager.onVoiceToggle() }

                // Volume hold voice auto-start
                LaunchedEffect(state.volumeHoldVoiceRequested, state.volumeHoldSessionId) {
                    val req = state.volumeHoldVoiceRequested
                    val sid = state.volumeHoldSessionId
                    if (!req || sid <= 0L) return@LaunchedEffect
                    when (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)) {
                        PackageManager.PERMISSION_GRANTED -> manager.startVolumeHoldVoiceCapture()
                        else -> requestRecordAudio.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }

                // Outside tap dismiss
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { finish() },
                        ),
                ) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 48.dp)) {
                        FlashNoteOverlayContent(
                            noteText = state.draft,
                            onNoteChange = { manager.onDraftChange(it) },
                            selectedCapsuleType = state.capsuleType,
                            onCapsuleTypeChange = { manager.onSelectedCapsuleTypeChange(it) },
                            todoRows = state.todoRows,
                            onTodoRowTextChange = manager::onTodoRowTextChange,
                            onTodoRowToggle = manager::onTodoRowToggle,
                            onAddTodoRow = manager::onAddTodoRow,
                            mediaItems = state.noteMediaItems,
                            onRemoveMedia = manager::onRemoveMedia,
                            isVoiceAvailable = true,
                            isVoiceRecording = state.isVoiceRecording,
                            voiceWaveform = state.voiceWaveform,
                            onVoiceToggle = {
                                when {
                                    ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED -> manager.onVoiceToggle()
                                    else -> requestRecordAudio.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onMediaPick = {
                                pickVisualMedia.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onMediaCamera = { tryStartCamera(takePicture, requestCamera) },
                            errorMessage = state.errorMessage,
                            onSave = {
                                lifecycleScope.launch {
                                    manager.flushOverlayDraftNow()
                                    if (state.errorMessage == null) {
                                        Toast.makeText(this@FlashNoteOverlayActivity, "已保存", Toast.LENGTH_SHORT).show()
                                        finish()
                                    }
                                }
                            },
                            onCancel = { finish() },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        manager.setVolumeHoldAutoRecordArmMs(
            intent.getLongExtra(EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS, 0L),
        )
        runBlocking { manager.resetSessionForNewTrigger() }
        manager.bindVolumeHoldSession(
            intent.getBooleanExtra(EXTRA_VOLUME_HOLD_VOICE, false),
            intent.getLongExtra(EXTRA_VOLUME_HOLD_SESSION_ID, -1L),
        )
        pulseTriggerFeedback()
    }

    override fun onDestroy() {
        manager.setSpeechRecognizerHost(null)
        manager.dispose()
        if (isFinishing) discardPendingCameraOutput()
        super.onDestroy()
    }

    override fun onStop() {
        runBlocking { manager.flushOverlayDraftNow() }
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        cameraOutputFile?.absolutePath?.let { outState.putString(STATE_CAMERA_FILE, it) }
        cameraOutputUri?.toString()?.let { outState.putString(STATE_CAMERA_URI, it) }
    }

    private fun configureWindow() {
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.setWindowAnimations(0)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        val nightMode = (resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        window.statusBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.navigationBarColor = Color.TRANSPARENT
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !nightMode
            isAppearanceLightNavigationBars = !nightMode
        }
    }

    private fun tryStartCamera(
        takePicture: ActivityResultLauncher<Uri>,
        requestCamera: ActivityResultLauncher<String>,
    ) {
        discardPendingCameraOutput()
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)) {
            Toast.makeText(this, "相机不可用", Toast.LENGTH_SHORT).show()
            return
        }
        if (Intent(MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(packageManager) == null) {
            Toast.makeText(this, "没有相机应用", Toast.LENGTH_SHORT).show()
            return
        }
        val out = buildCameraOutputOrNull() ?: return
        cameraOutputUri = out.first
        cameraOutputFile = out.second
        when {
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED -> takePicture.launch(out.first)
            else -> requestCamera.launch(Manifest.permission.CAMERA)
        }
    }

    private fun buildCameraOutputOrNull(): Pair<Uri, File>? {
        val dir = File(cacheDir, "flashnote_camera").apply { mkdirs() }
        return try {
            val file = File(dir, "IMG_${System.currentTimeMillis()}.jpg")
            file.createNewFile()
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            uri to file
        } catch (_: Exception) { null }
    }

    private fun discardPendingCameraOutput() {
        cameraOutputFile?.delete()
        cameraOutputUri = null
        cameraOutputFile = null
    }

    companion object {
        private const val STATE_CAMERA_URI = "camera_output_uri"
        private const val STATE_CAMERA_FILE = "camera_output_file"
    }

    private fun pulseTriggerFeedback() {
        val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE),
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(45)
        }
    }
}
