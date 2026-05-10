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
import androidx.activity.viewModels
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
import com.minddump.service.EXTRA_CAPSULE_OVERLAY_FALLBACK_HINT
import com.minddump.service.EXTRA_TRIGGER_SOURCE
import com.minddump.service.EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS
import com.minddump.service.EXTRA_VOLUME_HOLD_SESSION_ID
import com.minddump.service.EXTRA_VOLUME_HOLD_VOICE
import com.minddump.service.ServiceDependencies
import com.minddump.service.TRIGGER_SOURCE_VOLUME_KEY
import com.minddump.service.flashnote.FlashNoteViewModel
import com.minddump.service.flashnote.FlashNoteViewModelFactory
import com.minddump.service.flashnote.ui.FlashNoteOverlayContent
import java.io.File
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class FlashNoteOverlayActivity : ComponentActivity() {

    private var cameraOutputUri: Uri? = null
    private var cameraOutputFile: File? = null

    private val vm: FlashNoteViewModel by viewModels {
        FlashNoteViewModelFactory(
            application,
            initialEditNoteId = null,
            newNoteSource = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE)
                ?: TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ServiceDependencies.init(applicationContext)

        vm.setVolumeHoldAutoRecordArmMs(
            intent?.getLongExtra(EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS, 0L) ?: 0L,
        )
        vm.bindVolumeHoldSession(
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
                val draft by vm.draft.collectAsState()
                val todoRows by vm.todoRows.collectAsState()
                val mediaItems by vm.noteMediaItems.collectAsState()
                val errorMessage by vm.errorMessage.collectAsState()
                val capsuleType by vm.selectedCapsuleType.collectAsState()
                val isVoiceRecording by vm.isVoiceListening.collectAsState()
                val volumeHold by vm.volumeHoldParams.collectAsState()

                val pickVisualMedia = rememberLauncherForActivityResult(
                    ActivityResultContracts.PickMultipleVisualMedia(),
                ) { uris -> vm.onAddPickedMedia(uris) }

                val takePicture = rememberLauncherForActivityResult(
                    ActivityResultContracts.TakePicture(),
                ) { success ->
                    val uri = cameraOutputUri
                    val file = cameraOutputFile
                    if (success && uri != null) {
                        vm.onAddPickedMedia(listOf(uri))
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
                ) { granted -> if (granted) vm.onVoiceToggle() }

                // Volume hold voice auto-start
                LaunchedEffect(volumeHold) {
                    val (req, sid) = volumeHold
                    if (!req || sid <= 0L) return@LaunchedEffect
                    when (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)) {
                        PackageManager.PERMISSION_GRANTED -> vm.startVolumeHoldVoiceCapture()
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
                            noteText = draft,
                            onNoteChange = { vm.onDraftChange(it) },
                            selectedCapsuleType = capsuleType,
                            onCapsuleTypeChange = { vm.onSelectedCapsuleTypeChange(it) },
                            todoRows = todoRows,
                            onTodoRowTextChange = vm::onTodoRowTextChange,
                            onTodoRowToggle = vm::onTodoRowToggle,
                            onAddTodoRow = vm::onAddTodoRow,
                            mediaItems = mediaItems,
                            onRemoveMedia = vm::onRemoveMedia,
                            isVoiceAvailable = true,
                            isVoiceRecording = isVoiceRecording,
                            onVoiceToggle = {
                                when {
                                    ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED -> vm.onVoiceToggle()
                                    else -> requestRecordAudio.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onMediaPick = {
                                pickVisualMedia.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onMediaCamera = { tryStartCamera(takePicture, requestCamera) },
                            errorMessage = errorMessage,
                            onSave = {
                                lifecycleScope.launch {
                                    vm.flushOverlayDraftNow()
                                    if (vm.errorMessage.value == null) {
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
        vm.setVolumeHoldAutoRecordArmMs(
            intent.getLongExtra(EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS, 0L),
        )
        runBlocking { vm.resetOverlaySessionForNewTrigger() }
        vm.bindVolumeHoldSession(
            intent.getBooleanExtra(EXTRA_VOLUME_HOLD_VOICE, false),
            intent.getLongExtra(EXTRA_VOLUME_HOLD_SESSION_ID, -1L),
        )
        pulseTriggerFeedback()
    }

    override fun onDestroy() {
        discardPendingCameraOutput()
        super.onDestroy()
    }

    override fun onStop() {
        runBlocking { vm.flushOverlayDraftNow() }
        super.onStop()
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
