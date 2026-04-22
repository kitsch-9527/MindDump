package com.example.minddump.feature.capture.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.minddump.R

/**
 * Primary text field for quick capture surfaces (thin wrapper for consistent reuse).
 */
@Composable
fun QuickCaptureInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(stringResource(R.string.flash_note_input_label)) },
        textStyle = MaterialTheme.typography.bodyLarge,
        minLines = 3,
    )
}
