package com.example.minddump.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.minddump.settings.TriggerSettings

@Composable
fun TriggerSettingsScreen(
    settings: TriggerSettings,
    isAccessibilityEnabled: Boolean,
    onTriggerEnableChanged: (Boolean) -> Unit,
    onThresholdChanged: (Long) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onShowFallbackEntry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "快捷触发设置",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "启用后可长按音量下键进入快速记录",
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
                    Text("监听音量下键")
                    Switch(
                        checked = settings.isVolumeTriggerEnabled,
                        onCheckedChange = onTriggerEnableChanged
                    )
                }
                Text("长按阈值: ${settings.longPressThresholdMs}ms")
                Slider(
                    value = settings.longPressThresholdMs.toFloat(),
                    onValueChange = { onThresholdChanged(it.toLong()) },
                    valueRange = 500f..800f,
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
    }
}
