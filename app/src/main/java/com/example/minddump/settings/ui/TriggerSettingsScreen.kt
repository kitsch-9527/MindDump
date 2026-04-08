package com.example.minddump.settings.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.example.minddump.R
import com.example.minddump.settings.TriggerSettings
import com.example.minddump.settings.VolumeTriggerKey

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TriggerSettingsScreen(
    onBack: () -> Unit,
    settings: TriggerSettings,
    isAccessibilityEnabled: Boolean,
    onTriggerEnableChanged: (Boolean) -> Unit,
    onTriggerKeyChanged: (VolumeTriggerKey) -> Unit,
    onThresholdChanged: (Long) -> Unit,
    onVolumeIdleAutosaveMinutesChanged: (Int) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onShowFallbackEntry: () -> Unit,
    hasOverlayPermission: Boolean,
    onOpenOverlaySettings: () -> Unit,
    onTestOverlayClick: () -> Unit,
    onTestOverlayOnDesktopClick: () -> Unit,
    onOpenFlashCapsulePrototype: () -> Unit,
    isVolumeFgServiceRunning: Boolean,
    onStartVolumeFgService: () -> Unit,
    onStopVolumeFgService: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val scroll = rememberScrollState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.home_settings_cd)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.flash_note_list_back_cd)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        Text(
            text = "快捷触发设置",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "启用后可长按所选音量键进入快速记录",
            style = MaterialTheme.typography.bodyMedium
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("监听音量键")
                    Switch(
                        checked = settings.isVolumeTriggerEnabled,
                        onCheckedChange = onTriggerEnableChanged
                    )
                }
                Text("触发按键")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = settings.volumeTriggerKey == VolumeTriggerKey.VOLUME_DOWN,
                            onClick = { onTriggerKeyChanged(VolumeTriggerKey.VOLUME_DOWN) },
                            enabled = settings.isVolumeTriggerEnabled
                        )
                        Text("音量下键")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = settings.volumeTriggerKey == VolumeTriggerKey.VOLUME_UP,
                            onClick = { onTriggerKeyChanged(VolumeTriggerKey.VOLUME_UP) },
                            enabled = settings.isVolumeTriggerEnabled
                        )
                        Text("音量上键")
                    }
                }
                Text("长按阈值: ${settings.longPressThresholdMs}ms")
                Slider(
                    value = settings.longPressThresholdMs.toFloat(),
                    onValueChange = { onThresholdChanged(it.toLong()) },
                    valueRange = 500f..800f,
                    enabled = settings.isVolumeTriggerEnabled
                )
                Text(
                    text = stringResource(R.string.trigger_volume_idle_autosave_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = stringResource(R.string.trigger_volume_idle_autosave_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                val idleMinutes =
                    (settings.volumeIdleAutosaveMs / 60_000L).toInt().coerceIn(0, 30)
                Text(
                    text = if (idleMinutes == 0) {
                        stringResource(R.string.trigger_volume_idle_autosave_off)
                    } else {
                        stringResource(R.string.trigger_volume_idle_autosave_minutes, idleMinutes)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = idleMinutes.toFloat(),
                    onValueChange = {
                        onVolumeIdleAutosaveMinutesChanged(it.roundToInt().coerceIn(0, 30))
                    },
                    valueRange = 0f..30f,
                    steps = 29,
                    enabled = settings.isVolumeTriggerEnabled
                )
                Text(
                    text = if (isAccessibilityEnabled) "辅助功能状态: 已开启" else "辅助功能状态: 未开启",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (settings.isVolumeTriggerEnabled && !isAccessibilityEnabled) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("需要开启辅助功能才能监听按键。")
                    Button(onClick = onOpenAccessibilitySettings) {
                        Text("去开启辅助功能")
                    }
                }
            }
        }

        Button(onClick = onShowFallbackEntry) {
            Text("显示降级通知入口")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.overlay_permission_card_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (hasOverlayPermission) {
                            stringResource(R.string.overlay_permission_status_granted)
                        } else {
                            stringResource(R.string.overlay_permission_status_denied)
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (!hasOverlayPermission) {
                        Text(
                            text = stringResource(R.string.overlay_permission_card_body),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Button(onClick = onOpenOverlaySettings) {
                        Text(
                            if (hasOverlayPermission) {
                                stringResource(R.string.overlay_permission_open_system_settings)
                            } else {
                                stringResource(R.string.overlay_permission_open_settings)
                            }
                        )
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.overlay_test_button),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.overlay_test_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onTestOverlayClick) {
                    Text(stringResource(R.string.overlay_test_button))
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.overlay_desktop_test_button),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.overlay_desktop_test_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onTestOverlayOnDesktopClick) {
                    Text(stringResource(R.string.overlay_desktop_test_button))
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.flash_capsule_prototype_open),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.flash_capsule_prototype_settings_card_body),
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onOpenFlashCapsulePrototype) {
                    Text(stringResource(R.string.flash_capsule_prototype_open))
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.volume_fg_test_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.volume_fg_test_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = if (isVolumeFgServiceRunning) {
                        stringResource(R.string.volume_fg_test_status_running)
                    } else {
                        stringResource(R.string.volume_fg_test_status_stopped)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onStartVolumeFgService) {
                        Text(stringResource(R.string.volume_fg_test_start))
                    }
                    Button(onClick = onStopVolumeFgService) {
                        Text(stringResource(R.string.volume_fg_test_stop))
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Button(onClick = onRequestNotificationPermission) {
                        Text(stringResource(R.string.volume_fg_test_grant_notification))
                    }
                }
                Button(onClick = onOpenBatteryOptimizationSettings) {
                    Text(stringResource(R.string.volume_fg_test_open_battery))
                }
            }
        }
        }
    }
}
