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
import com.example.minddump.R
import com.example.minddump.a11y.recovery.model.BootRecoveryState
import com.example.minddump.a11y.recovery.model.RecoveryState
import com.example.minddump.settings.AutostartPermissionStatus
import com.example.minddump.settings.MAX_VOLUME_HOLD_AUTORECORD_ARM_MS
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
    onVolumeHoldAutorecordArmChanged: (Long) -> Unit,
    onAutoCleanupImagesChanged: (Boolean) -> Unit,
    onManualCleanupImagesClick: () -> Unit,
    isManualCleanupInProgress: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onShowFallbackEntry: () -> Unit,
    bootRecoveryState: BootRecoveryState,
    bootRecoveryLastCheckLabel: String,
    onOpenBootRecoveryAction: () -> Unit,
    hasOverlayPermission: Boolean,
    onOpenOverlaySettings: () -> Unit,
    onTestOverlayClick: () -> Unit,
    onTestOverlayOnDesktopClick: () -> Unit,
    onOpenFlashCapsulePrototype: () -> Unit,
    onOpenSpeechRecognitionTest: () -> Unit,
    autostartPermissionStatus: AutostartPermissionStatus,
    canOpenAutostartSettings: Boolean,
    onOpenAutostartSettings: () -> Unit,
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
                            contentDescription = stringResource(R.string.capsule_list_back_cd)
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
            text = stringResource(R.string.trigger_settings_section_title),
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = stringResource(R.string.trigger_settings_section_subtitle),
            style = MaterialTheme.typography.bodyMedium
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.boot_recovery_status_card_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(
                        R.string.boot_recovery_status_last_state,
                        bootRecoveryStateLabel(bootRecoveryState)
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(
                        R.string.boot_recovery_status_last_check,
                        bootRecoveryLastCheckLabel
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                if (bootRecoveryNeedsAction(bootRecoveryState)) {
                    Button(onClick = onOpenBootRecoveryAction) {
                        Text(text = bootRecoveryActionLabel(bootRecoveryState))
                    }
                }
            }
        }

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
                    Text(stringResource(R.string.trigger_volume_key_listen_label))
                    Switch(
                        checked = settings.isVolumeTriggerEnabled,
                        onCheckedChange = onTriggerEnableChanged
                    )
                }
                Text(stringResource(R.string.trigger_volume_key_choice_title))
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
                        Text(stringResource(R.string.trigger_volume_key_down))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = settings.volumeTriggerKey == VolumeTriggerKey.VOLUME_UP,
                            onClick = { onTriggerKeyChanged(VolumeTriggerKey.VOLUME_UP) },
                            enabled = settings.isVolumeTriggerEnabled
                        )
                        Text(stringResource(R.string.trigger_volume_key_up))
                    }
                }
                Text(
                    text = stringResource(
                        R.string.trigger_long_press_threshold,
                        settings.longPressThresholdMs.toInt()
                    )
                )
                Slider(
                    value = settings.longPressThresholdMs.toFloat(),
                    onValueChange = { onThresholdChanged(it.toLong()) },
                    valueRange = 500f..800f,
                    enabled = settings.isVolumeTriggerEnabled
                )
                Text(
                    text = stringResource(R.string.trigger_volume_hold_autorecord_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = stringResource(R.string.trigger_volume_hold_autorecord_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = if (settings.volumeHoldAutorecordArmMs <= 0L) {
                        stringResource(R.string.trigger_volume_hold_autorecord_value_off)
                    } else {
                        stringResource(
                            R.string.trigger_volume_hold_autorecord_value_ms,
                            settings.volumeHoldAutorecordArmMs.toInt()
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.volumeHoldAutorecordArmMs.toFloat(),
                    onValueChange = { raw ->
                        val stepped =
                            ((raw / 50f).toLong() * 50L).coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS)
                        onVolumeHoldAutorecordArmChanged(stepped)
                    },
                    valueRange = 0f..MAX_VOLUME_HOLD_AUTORECORD_ARM_MS.toFloat(),
                    enabled = settings.isVolumeTriggerEnabled
                )
                Text(
                    text = if (isAccessibilityEnabled) "辅助功能状态: 已开启" else "辅助功能状态: 未开启",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_media_cleanup_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.settings_media_cleanup_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.settings_media_cleanup_auto_delete_label))
                    Switch(
                        checked = settings.autoCleanupImages,
                        onCheckedChange = onAutoCleanupImagesChanged
                    )
                }
                Button(
                    onClick = onManualCleanupImagesClick,
                    enabled = !isManualCleanupInProgress,
                ) {
                    Text(stringResource(R.string.settings_media_cleanup_manual_button))
                }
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
                    text = stringResource(R.string.autostart_permission_card_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = when (autostartPermissionStatus) {
                        AutostartPermissionStatus.LIKELY_ALLOWED ->
                            stringResource(R.string.autostart_permission_status_likely_allowed)
                        AutostartPermissionStatus.NEEDS_ATTENTION ->
                            stringResource(R.string.autostart_permission_status_needs_attention)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(
                        if (canOpenAutostartSettings) {
                            R.string.autostart_permission_card_body_with_jump
                        } else {
                            R.string.autostart_permission_card_body_generic
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onOpenAutostartSettings) {
                    Text(
                        stringResource(
                            if (canOpenAutostartSettings) {
                                R.string.autostart_permission_open_settings
                            } else {
                                R.string.autostart_permission_open_battery_settings
                            }
                        )
                    )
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
                    text = stringResource(R.string.settings_speech_test_card_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.settings_speech_test_card_body),
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onOpenSpeechRecognitionTest) {
                    Text(stringResource(R.string.settings_speech_test_open))
                }
            }
        }

        }
    }
}

@Composable
private fun bootRecoveryStateLabel(state: BootRecoveryState): String {
    if (state.lastBootCheckAt <= 0L) {
        return stringResource(R.string.boot_recovery_status_state_unknown)
    }
    return when (state.lastRecoveryState) {
        RecoveryState.HEALTHY -> stringResource(R.string.boot_recovery_status_state_healthy)
        RecoveryState.A11Y_DISABLED -> stringResource(R.string.boot_recovery_status_state_a11y_disabled)
        RecoveryState.A11Y_ENABLED_BUT_NO_KEY_FILTER ->
            stringResource(R.string.boot_recovery_status_state_a11y_filter_missing)
        RecoveryState.NOTIFICATION_BLOCKED ->
            stringResource(R.string.boot_recovery_status_state_notification_blocked)
    }
}

private fun bootRecoveryNeedsAction(state: BootRecoveryState): Boolean {
    if (state.lastBootCheckAt <= 0L) return false
    return state.lastRecoveryState != RecoveryState.HEALTHY
}

@Composable
private fun bootRecoveryActionLabel(state: BootRecoveryState): String {
    return when (state.lastRecoveryState) {
        RecoveryState.A11Y_DISABLED,
        RecoveryState.A11Y_ENABLED_BUT_NO_KEY_FILTER ->
            stringResource(R.string.boot_recovery_status_action_open_accessibility)
        RecoveryState.NOTIFICATION_BLOCKED ->
            stringResource(R.string.boot_recovery_status_action_open_notifications)
        RecoveryState.HEALTHY ->
            stringResource(R.string.boot_recovery_status_action_open_accessibility)
    }
}
