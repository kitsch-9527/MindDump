package com.example.minddump.feature.capsule.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.minddump.feature.capsule.ui.theme.CapsuleTypesForSelection
import com.example.minddump.feature.capsule.ui.theme.capsuleSwatchIconTint
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import com.example.minddump.feature.capsule.ui.theme.capsuleTypePickerChipA11y

private val DefaultPickerCircleSize = 28.dp
private val DefaultPickerSpacing = 8.dp
private val DefaultStripWidth = 4.dp

@Composable
fun CapsuleColorPickerRow(
    selectedType: String,
    onTypeChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    types: List<String> = CapsuleTypesForSelection,
    enabled: Boolean = true,
    circleSize: Dp = DefaultPickerCircleSize,
    horizontalSpacing: Dp = DefaultPickerSpacing,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        types.forEach { type ->
            val selected = type == selectedType
            val chipA11y = capsuleTypePickerChipA11y(type)
            val iconSize = circleSize * 0.5f
            Box(
                modifier = Modifier
                    .size(circleSize)
                    .clip(CircleShape)
                    .semantics { contentDescription = chipA11y }
                    .background(capsuleTypeColor(type))
                    .then(
                        if (selected) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(enabled = enabled) { onTypeChange(type) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = capsuleTypeIcon(type),
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = capsuleSwatchIconTint(type),
                )
            }
        }
    }
}

@Composable
fun CapsuleStripCard(
    stripColor: Color,
    modifier: Modifier = Modifier,
    stripWidth: Dp = DefaultStripWidth,
    content: @Composable RowScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(stripWidth)
                    .fillMaxHeight()
                    .background(stripColor),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}
