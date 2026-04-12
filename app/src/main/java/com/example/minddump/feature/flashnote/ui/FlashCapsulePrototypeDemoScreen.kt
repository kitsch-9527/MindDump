package com.example.minddump.feature.flashnote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.ui.theme.CapsuleTypesForSelection
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MdToolbarBg = Color(0xEB2E3E57)
private val MdTextOnColor = Color(0xFFFFFFFF)
private val MdStrokeCapsule = Color.White.copy(alpha = 0.32f)
private val OverlayPanelContentWidth = 296.dp

private fun overlayCapsulePreviewText(item: OverlayCapsuleItem): String {
    val raw = item.content.trim()
    if (raw.isEmpty()) return "（空内容）"
    val firstLine = raw.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() } ?: "（空内容）"
    return if (item.contentMode == ContentModeValues.TODO) {
        "Todo · $firstLine"
    } else {
        firstLine
    }
}

@Composable
private fun rememberOverlayDetailDateFormat(): SimpleDateFormat {
    return remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    }
}

@Composable
fun FlashCapsulePrototypeDemoScreen(
    items: List<OverlayCapsuleItem>,
    onNavigateBack: () -> Unit,
    onOpenCapsuleDetail: (Long) -> Unit,
    rootModifier: Modifier = Modifier.fillMaxSize(),
) {
    BackHandler(onBack = onNavigateBack)

    Box(modifier = rootModifier) {
        OverlayPanelPrototype(
            items = items,
            onCollapse = onNavigateBack,
            onCapsuleClick = onOpenCapsuleDetail,
        )
    }
}

@Composable
private fun OverlayPanelPrototype(
    items: List<OverlayCapsuleItem>,
    onCollapse: () -> Unit,
    onCapsuleClick: (Long) -> Unit,
) {
    var expandedCapsuleId by remember { mutableLongStateOf(-1L) }
    val expandedIdOrNull = expandedCapsuleId.takeIf { it >= 0L }

    LaunchedEffect(items) {
        val id = expandedIdOrNull
        if (id != null && items.none { it.capsuleId == id }) {
            expandedCapsuleId = -1L
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val contentH = maxHeight
        val contentW = maxWidth
        val panelTopPad = contentH * 0.1f
        val panelEndPad = contentW * 8f / 390f
        val toolbarH = 32.dp
        val panelMaxH = contentH * 0.78f
        val gapToolbarStack = 8.dp
        val listHeight = (panelMaxH - toolbarH - gapToolbarStack).coerceAtLeast(48.dp)

        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = panelTopPad, end = panelEndPad)
                .width(OverlayPanelContentWidth)
                .height(panelMaxH),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OverlayToolbar(
                    onSettings = { },
                    onAdd = { },
                    onQuick = { },
                    onCollapse = onCollapse,
                    enabled = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.flash_capsule_prototype_capsule_format_hint),
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MdToolbarBg.copy(alpha = 0.84f))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                )
                val listDesc =
                    stringResource(R.string.flash_capsule_prototype_accessibility_capsule_list)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(listHeight)
                        .semantics { contentDescription = listDesc },
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items, key = { it.capsuleId }) { item ->
                        val expanded = item.capsuleId == expandedIdOrNull
                        OverlayCapsuleFlashCard(
                            item = item,
                            expanded = expanded,
                            onToggleExpanded = {
                                expandedCapsuleId =
                                    if (expanded) -1L else item.capsuleId
                            },
                            onOpenInApp = { onCapsuleClick(item.capsuleId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayToolbar(
    onSettings: () -> Unit,
    onAdd: () -> Unit,
    onQuick: () -> Unit,
    onCollapse: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val toolbarDesc = stringResource(R.string.flash_capsule_prototype_accessibility_toolbar)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(10.dp),
                ambientColor = Color.Black.copy(alpha = 0.24f),
                spotColor = Color.Black.copy(alpha = 0.24f)
            )
            .clip(RoundedCornerShape(10.dp))
            .background(MdToolbarBg)
            .padding(horizontal = 8.dp)
            .semantics { contentDescription = toolbarDesc },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        val iconMod = Modifier.size(14.dp)
        val btnMod = Modifier.size(28.dp)
        ToolbarIconButton(
            onClick = onSettings,
            enabled = enabled,
            modifier = btnMod
        ) {
            Icon(Icons.Filled.Settings, null, modifier = iconMod, tint = Color.White.copy(alpha = 0.88f))
        }
        ToolbarIconButton(onClick = onAdd, enabled = enabled, modifier = btnMod) {
            Icon(Icons.Filled.Add, null, modifier = iconMod, tint = Color.White.copy(alpha = 0.88f))
        }
        ToolbarIconButton(onClick = onQuick, enabled = enabled, modifier = btnMod) {
            Icon(Icons.Filled.Bolt, null, modifier = iconMod, tint = Color.White.copy(alpha = 0.88f))
        }
        ToolbarIconButton(onClick = onCollapse, enabled = enabled, modifier = btnMod) {
            Icon(Icons.Filled.ChevronLeft, null, modifier = iconMod, tint = Color.White.copy(alpha = 0.88f))
        }
    }
}

@Composable
private fun ToolbarIconButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.clip(RoundedCornerShape(6.dp))
    ) {
        content()
    }
}

@Composable
private fun CapsuleTypeUpperStrip(
    selectedType: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CapsuleTypesForSelection.forEachIndexed { index, type ->
            if (index > 0) Spacer(Modifier.width(4.dp))
            val selected = type == selectedType
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(capsuleTypeColor(type))
                    .alpha(if (selected) 1f else 0.4f)
                    .then(
                        if (selected) {
                            Modifier.border(2.dp, Color.White.copy(alpha = 0.88f), CircleShape)
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = capsuleTypeIcon(type),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.95f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun OverlayCapsuleFlashCard(
    item: OverlayCapsuleItem,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onOpenInApp: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val cardBg = capsuleTypeColor(item.capsuleType)
    val preview = overlayCapsulePreviewText(item)
    val fullBody = item.content.trim().ifEmpty { "（空内容）" }
    val dateFormat = rememberOverlayDetailDateFormat()
    val metaColor = MdTextOnColor.copy(alpha = 0.78f)
    val metaFont = 11.sp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.22f),
            )
            .clip(shape)
            .background(cardBg)
            .border(1.dp, MdStrokeCapsule, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (!expanded) {
            Text(
                text = preview,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                color = MdTextOnColor,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onToggleExpanded) {
                    Text(
                        text = stringResource(R.string.flash_capsule_prototype_card_collapse),
                        color = MdTextOnColor,
                        fontSize = 12.sp,
                    )
                }
            }
            CapsuleTypeUpperStrip(
                selectedType = item.capsuleType,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Text(
                text = fullBody,
                color = MdTextOnColor,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 17.sp,
            )
            if (item.hasUpcomingReminder) {
                val at = item.nextActiveReminderAtMillis ?: 0L
                Text(
                    text = stringResource(
                        R.string.capsule_overlay_feed_reminder_label,
                        dateFormat.format(Date(at)),
                    ),
                    color = MdTextOnColor.copy(alpha = 0.85f),
                    fontSize = metaFont,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Text(
                text = stringResource(R.string.capsule_detail_source, item.source),
                color = metaColor,
                fontSize = metaFont,
                lineHeight = 14.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = stringResource(
                    R.string.capsule_detail_created,
                    dateFormat.format(Date(item.createdAt)),
                ),
                color = metaColor,
                fontSize = metaFont,
                lineHeight = 14.sp,
            )
            if (item.inputMethod.isNotBlank()) {
                Text(
                    text = item.inputMethod,
                    color = metaColor,
                    fontSize = metaFont,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            TextButton(
                onClick = onOpenInApp,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.flash_capsule_prototype_open_in_app),
                    color = MdTextOnColor,
                    fontSize = 12.sp,
                )
            }
        }
    }
}
