package com.example.minddump.feature.flashnote.ui

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.ui.components.CapsuleColorPickerRow
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeInputLeadingA11y

@Composable
fun CapsuleOverlayContent(
    state: CapsuleOverlayUiState,
    visibleProgress: Float,
    onNoteChange: (String) -> Unit,
    onCapsuleTypeChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val slideProgress by animateFloatAsState(
        targetValue = visibleProgress,
        animationSpec = tween(durationMillis = 220),
        label = "capsuleSlide"
    )
    val density = LocalDensity.current
    val slidePx = with(density) { 48.dp.toPx() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = (1f - slideProgress) * slidePx
                alpha = slideProgress
            },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(
                alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.88f else 0.92f
            )
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.capsule_title),
                style = MaterialTheme.typography.titleMedium
            )
            CapsuleColorPickerRow(
                selectedType = state.selectedCapsuleType,
                onTypeChange = onCapsuleTypeChange,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            val accent = capsuleTypeColor(state.selectedCapsuleType)
            OutlinedTextField(
                value = state.noteText,
                onValueChange = onNoteChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 240.dp),
                enabled = !state.isSaving,
                minLines = 5,
                shape = RoundedCornerShape(18.dp),
                leadingIcon = {
                    Icon(
                        imageVector = capsuleTypeIcon(state.selectedCapsuleType),
                        contentDescription = capsuleTypeInputLeadingA11y(state.selectedCapsuleType),
                        tint = accent,
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = accent.copy(alpha = 0.42f),
                    cursorColor = accent,
                    focusedLeadingIconColor = accent,
                    unfocusedLeadingIconColor = accent.copy(alpha = 0.78f),
                ),
                label = { Text(stringResource(R.string.flash_note_input_label)) },
                isError = state.errorMessage != null,
                supportingText = state.errorMessage?.let { { Text(it) } }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCancel, enabled = !state.isSaving) {
                    Text(stringResource(R.string.capsule_close))
                }
                Button(
                    onClick = onSave,
                    enabled = !state.isSaving,
                    modifier = Modifier.widthIn(min = 96.dp)
                ) {
                    Text(stringResource(R.string.flash_note_save))
                }
            }
        }
    }
}
