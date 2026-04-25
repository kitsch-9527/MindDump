package com.example.minddump.feature.flashnote.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.ui.components.CapsuleCard
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTextStyleTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTokens
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeInputLeadingA11y
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CapsuleOverlayFeedContent(
    items: List<OverlayCapsuleItem>,
    visibleProgress: Float,
    onDismiss: () -> Unit,
) {
    val slideProgress by animateFloatAsState(
        targetValue = visibleProgress,
        animationSpec = tween(
            durationMillis = CapsuleUiTokens.Motion.Duration.Medium,
            easing = CapsuleUiTokens.Motion.Curve.Decelerate,
        ),
        label = "capsuleFeedSlide",
    )
    val density = LocalDensity.current
    val slidePx = with(density) { 56.dp.toPx() }
    val dateFormat = remember {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    }

    CapsuleCard(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = (1f - slideProgress) * slidePx
                alpha = slideProgress
            }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.capsule_overlay_feed_title),
                style = CapsuleUiTextStyleTokens.capsuleTitle(),
            )
            if (items.isEmpty()) {
                Text(
                    text = stringResource(R.string.capsule_overlay_feed_empty),
                    style = CapsuleUiTextStyleTokens.capsuleMeta(),
                    color = CapsuleUiColorTokens.textSecondary(),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items, key = { it.capsuleId }) { item ->
                        OverlayFeedRow(item = item, dateFormat = dateFormat)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = CapsuleUiColorTokens.textPrimary(),
                        disabledContentColor = CapsuleUiColorTokens.textDisabled(),
                    ),
                ) {
                    Text(stringResource(R.string.capsule_close))
                }
            }
        }
    }
}

@Composable
private fun OverlayFeedRow(
    item: OverlayCapsuleItem,
    dateFormat: SimpleDateFormat,
) {
    val accent = capsuleTypeColor(item.capsuleType)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = capsuleTypeIcon(item.capsuleType),
            contentDescription = capsuleTypeInputLeadingA11y(item.capsuleType),
            tint = accent,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.content,
                style = MaterialTheme.typography.bodySmall,
                color = CapsuleUiColorTokens.textPrimary(),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.hasUpcomingReminder) {
                val at = item.nextActiveReminderAtMillis ?: return@Column
                Text(
                    text = stringResource(
                        R.string.capsule_overlay_feed_reminder_label,
                        dateFormat.format(Date(at)),
                    ),
                    style = CapsuleUiTextStyleTokens.capsuleMeta(),
                    color = CapsuleUiColorTokens.textSecondary(),
                )
            }
        }
    }
}
