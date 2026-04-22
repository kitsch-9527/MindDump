package com.example.minddump.feature.flashnote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTextStyleTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTokens

/** Body text on in-app ruled paper (matches [MarkdownWysiwygEditor] notepad ink). */
private val LinedPaperTodoInk = Color(0xFF5D5046)

@Composable
fun FlashTodoChecklistSection(
    rows: List<FlashTodoEditorRow>,
    onRowTextChange: (rowId: Long, text: String) -> Unit,
    onRowToggle: (rowId: Long) -> Unit,
    onAddRow: () -> Unit,
    enabled: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    errorMessage: String?,
    /** When true, rows sit on ruled paper: borderless fields and warm ink text (in-app editor). */
    linedPaperStyle: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (!linedPaperStyle) Modifier.fillMaxHeight() else Modifier),
        verticalArrangement = Arrangement.spacedBy(if (linedPaperStyle) 6.dp else 2.dp),
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = row.isDone,
                    onCheckedChange = { onRowToggle(row.rowId) },
                    enabled = enabled && row.text.isNotBlank(),
                    colors = CheckboxDefaults.colors(
                        checkedColor = accentColor,
                        uncheckedColor = accentColor.copy(alpha = 0.55f),
                    ),
                )
                TodoRowTextField(
                    text = row.text,
                    onTextChange = { onRowTextChange(row.rowId, it) },
                    enabled = enabled,
                    accentColor = accentColor,
                    isError = errorMessage != null,
                    linedPaperStyle = linedPaperStyle,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 2.dp),
                )
            }
        }
        if (errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = CapsuleUiColorTokens.State.Error,
            )
        }
        TextButton(
            onClick = onAddRow,
            enabled = enabled,
            modifier = Modifier.align(Alignment.End),
        ) {
            Text(stringResource(R.string.todo_add_row))
        }
    }
}

@Composable
private fun TodoRowTextField(
    text: String,
    onTextChange: (String) -> Unit,
    enabled: Boolean,
    accentColor: Color,
    isError: Boolean,
    linedPaperStyle: Boolean,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = CapsuleUiTokens.Shape.Panel
    val borderColor = when {
        isError -> CapsuleUiColorTokens.State.Error
        focused -> accentColor
        else -> accentColor.copy(alpha = 0.42f)
    }
    val baseStyle = CapsuleUiTextStyleTokens.input()
    val ink = if (linedPaperStyle) {
        if (enabled) LinedPaperTodoInk else LinedPaperTodoInk.copy(alpha = 0.38f)
    } else {
        MaterialTheme.colorScheme.onSurface.let { if (enabled) it else it.copy(alpha = 0.38f) }
    }
    val textStyle = baseStyle.copy(color = ink)
    val paperFieldBorder = when {
        !linedPaperStyle -> borderColor
        isError -> CapsuleUiColorTokens.State.Error
        focused -> accentColor.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    val boxModifier = if (linedPaperStyle) {
        modifier
            .clip(RectangleShape)
            .border(1.dp, paperFieldBorder, RectangleShape)
            .background(Color.Transparent, RectangleShape)
    } else {
        modifier
            .clip(shape)
            .border(1.dp, borderColor, shape)
            .background(
                if (enabled) {
                    CapsuleUiColorTokens.surfaceInput()
                } else {
                    CapsuleUiColorTokens.surfaceInput().copy(alpha = 0.6f)
                },
                shape,
            )
    }
    Box(modifier = boxModifier) {
        BasicTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (linedPaperStyle) 4.dp else 10.dp,
                    vertical = if (linedPaperStyle) 8.dp else 10.dp,
                ),
            enabled = enabled,
            textStyle = textStyle,
            cursorBrush = SolidColor(accentColor),
            keyboardOptions = KeyboardOptions.Default,
            minLines = 1,
            maxLines = 4,
            interactionSource = interactionSource,
        )
    }
}
