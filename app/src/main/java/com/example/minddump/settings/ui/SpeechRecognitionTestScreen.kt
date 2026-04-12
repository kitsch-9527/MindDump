package com.example.minddump.settings.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.minddump.R
import com.example.minddump.core.ui.findActivityOrNull
import com.example.minddump.feature.quickinput.VoiceRecognitionManager
import com.example.minddump.settings.speech.SherpaOnnxModelInstaller
import com.example.minddump.settings.speech.SherpaPhase
import com.example.minddump.settings.speech.SpeechRecognitionTestViewModel

private enum class MicGrantAction {
    SystemListen,
    SherpaListen,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeechRecognitionTestScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val activity = context.findActivityOrNull()
    val vm: SpeechRecognitionTestViewModel = viewModel(
        factory = ViewModelProvider.AndroidViewModelFactory.getInstance(application),
    )
    val sherpa by vm.sherpaUi.collectAsState()

    LaunchedEffect(Unit) {
        vm.ensureRecognizerLoadedIfModelPresent()
        if (!SherpaOnnxModelInstaller.isModelInstalled(application) &&
            SherpaOnnxModelInstaller.hasBundledModelArchive(application)
        ) {
            vm.downloadSherpaModel()
        }
    }

    DisposableEffect(vm) {
        onDispose {
            vm.stopSherpaRecording()
        }
    }

    val scroll = rememberScrollState()
    var partial by remember { mutableStateOf("") }
    var finals by remember { mutableStateOf("") }
    var systemListening by remember { mutableStateOf(false) }
    val voiceUnavailable = stringResource(R.string.speech_test_voice_unavailable)
    val needPermissionToast = stringResource(R.string.speech_test_need_mic_permission)
    val startFailedToast = stringResource(R.string.speech_test_start_failed)

    var pendingMicAction by remember { mutableStateOf<MicGrantAction?>(null) }

    val voice = remember(context) {
        VoiceRecognitionManager(
            context = context,
            onPartialText = { partial = it },
            onFinalText = { text ->
                partial = ""
                finals = if (finals.isBlank()) text else finals + "\n" + text
            },
            onError = {
                systemListening = false
                partial = ""
                Toast.makeText(
                    context,
                    context.getString(R.string.speech_test_error_code, it),
                    Toast.LENGTH_SHORT,
                ).show()
            },
        )
    }

    DisposableEffect(voice) {
        onDispose { voice.stopListening() }
    }

    val requestMic = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = null
        if (!granted) {
            Toast.makeText(context, needPermissionToast, Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        when (action) {
            MicGrantAction.SystemListen -> {
                val host = activity
                if (host == null) {
                    Toast.makeText(context, startFailedToast, Toast.LENGTH_SHORT).show()
                    return@rememberLauncherForActivityResult
                }
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    Toast.makeText(context, voiceUnavailable, Toast.LENGTH_SHORT).show()
                    return@rememberLauncherForActivityResult
                }
                systemListening = voice.startListening(host)
                if (!systemListening) {
                    Toast.makeText(context, startFailedToast, Toast.LENGTH_SHORT).show()
                }
            }
            MicGrantAction.SherpaListen -> {
                if (!vm.toggleSherpaRecording(true)) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.speech_test_sherpa_mic_start_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            null -> Unit
        }
    }

    fun hasMic(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun toggleSystemListen() {
        if (systemListening) {
            voice.stopListening()
            systemListening = false
            partial = ""
            return
        }
        when {
            !SpeechRecognizer.isRecognitionAvailable(context) ->
                Toast.makeText(context, voiceUnavailable, Toast.LENGTH_SHORT).show()
            !hasMic() -> {
                pendingMicAction = MicGrantAction.SystemListen
                requestMic.launch(Manifest.permission.RECORD_AUDIO)
            }
            activity == null ->
                Toast.makeText(context, startFailedToast, Toast.LENGTH_SHORT).show()
            else -> {
                systemListening = voice.startListening(activity)
                if (!systemListening) {
                    Toast.makeText(context, startFailedToast, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun toggleSherpaListen() {
        if (sherpa.phase == SherpaPhase.Recording) {
            vm.stopSherpaRecording()
            return
        }
        if (!hasMic()) {
            pendingMicAction = MicGrantAction.SherpaListen
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!vm.toggleSherpaRecording(hasMic())) {
            Toast.makeText(
                context,
                context.getString(R.string.speech_test_sherpa_mic_start_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.speech_test_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.flash_note_list_back_cd),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.speech_test_sherpa_offline_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.speech_test_sherpa_offline_body),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    when (sherpa.phase) {
                        SherpaPhase.Downloading ->
                            Text(stringResource(R.string.speech_test_sherpa_status_downloading))
                        SherpaPhase.Extracting ->
                            Text(stringResource(R.string.speech_test_sherpa_status_extracting))
                        SherpaPhase.InitializingEngine ->
                            Text(stringResource(R.string.speech_test_sherpa_status_loading_engine))
                        SherpaPhase.Ready ->
                            Text(stringResource(R.string.speech_test_sherpa_status_ready))
                        SherpaPhase.Recording ->
                            Text(stringResource(R.string.speech_test_sherpa_status_recording))
                        SherpaPhase.Error ->
                            Text(
                                sherpa.errorMessage
                                    ?: stringResource(R.string.speech_test_sherpa_status_error),
                                color = MaterialTheme.colorScheme.error,
                            )
                        SherpaPhase.Idle ->
                            Text(stringResource(R.string.speech_test_sherpa_status_idle))
                    }
                    // Snapshot percent once per frame: progress {} may run later (semantics); delegated
                    // sherpa.downloadPercent must not be read with !! inside the lambda.
                    val downloadPercentSnapshot = sherpa.downloadPercent
                    when {
                        sherpa.phase == SherpaPhase.Downloading && downloadPercentSnapshot != null -> {
                            val progressFraction =
                                downloadPercentSnapshot.coerceIn(0, 99) / 100f
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        sherpa.phase == SherpaPhase.Downloading && downloadPercentSnapshot == null ->
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        sherpa.phase == SherpaPhase.Extracting && downloadPercentSnapshot != null -> {
                            val progressFraction =
                                downloadPercentSnapshot.coerceIn(0, 99) / 100f
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        sherpa.phase == SherpaPhase.Extracting && downloadPercentSnapshot == null ->
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        sherpa.phase == SherpaPhase.InitializingEngine ->
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Button(
                        onClick = { vm.downloadSherpaModel() },
                        enabled = sherpa.phase != SherpaPhase.Downloading &&
                            sherpa.phase != SherpaPhase.Extracting &&
                            sherpa.phase != SherpaPhase.InitializingEngine &&
                            sherpa.phase != SherpaPhase.Recording,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.speech_test_sherpa_download_model))
                    }
                    Button(
                        onClick = { toggleSherpaListen() },
                        enabled = sherpa.phase == SherpaPhase.Ready || sherpa.phase == SherpaPhase.Recording,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (sherpa.phase == SherpaPhase.Recording) {
                                stringResource(R.string.speech_test_sherpa_stop)
                            } else {
                                stringResource(R.string.speech_test_sherpa_start)
                            },
                        )
                    }
                    Text(
                        text = stringResource(R.string.speech_test_sherpa_stream_label),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = sherpa.liveText.ifBlank { stringResource(R.string.speech_test_empty_hint) },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(R.string.speech_test_sherpa_history_label),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = sherpa.historyText.ifBlank { stringResource(R.string.speech_test_empty_hint) },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.speech_test_engine_heading),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.speech_test_engine_body),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Button(
                onClick = { toggleSystemListen() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (systemListening) {
                        stringResource(R.string.speech_test_stop)
                    } else {
                        stringResource(R.string.speech_test_start)
                    },
                )
            }

            Text(
                text = stringResource(R.string.speech_test_partial_label),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = partial.ifBlank { stringResource(R.string.speech_test_empty_hint) },
                style = MaterialTheme.typography.bodyLarge,
            )

            Text(
                text = stringResource(R.string.speech_test_final_label),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = finals.ifBlank { stringResource(R.string.speech_test_empty_hint) },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
