package com.example.minddump.feature.flashnote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minddump.R
import kotlin.math.abs
import kotlin.math.roundToInt

private val MdToolbarBg = Color(0xEB2E3E57)
private val MdCapsuleYellow = Color(0xFFF5B942)
private val MdCapsulePurple = Color(0xFF9D7CF7)
private val MdCapsuleBlue = Color(0xFF4DA3FF)
private val MdCapsuleRed = Color(0xFFFF6B6B)
private val MdCapsuleIndigo = Color(0xFF5D7CFA)
private val MdTextOnColor = Color(0xFFFFFFFF)
private val MdStrokeCapsule = Color.White.copy(alpha = 0.32f)

private enum class CapsuleTone {
    Yellow,
    Purple,
    Blue,
    Red,
    Indigo
}

private enum class CapsuleActionKind {
    Arrow,
    Send,
    Check
}

private data class CapsuleRowUiModel(
    val capsuleId: Long,
    val text: String,
    val tone: CapsuleTone,
    val action: CapsuleActionKind,
    val selected: Boolean = false,
)

private fun OverlayCapsuleItem.toRowUi(): CapsuleRowUiModel {
    val tones = CapsuleTone.entries
    val tone = tones[(capsuleId % tones.size).toInt()]
    val action = if (hasUpcomingReminder) CapsuleActionKind.Send else CapsuleActionKind.Arrow
    return CapsuleRowUiModel(capsuleId, content, tone, action, selected = false)
}

internal enum class OverlayDemoState {
    Expanded,
    Collapsed,
}

internal fun defaultOverlayDemoInitialState(): OverlayDemoState = OverlayDemoState.Expanded

private fun CapsuleTone.toColor(): Color = when (this) {
    CapsuleTone.Yellow -> MdCapsuleYellow
    CapsuleTone.Purple -> MdCapsulePurple
    CapsuleTone.Blue -> MdCapsuleBlue
    CapsuleTone.Red -> MdCapsuleRed
    CapsuleTone.Indigo -> MdCapsuleIndigo
}

@Composable
fun FlashCapsulePrototypeDemoScreen(
    items: List<OverlayCapsuleItem>,
    onNavigateBack: () -> Unit,
    onOpenCapsuleDetail: (Long) -> Unit,
) {
    var overlayState by remember { mutableStateOf(defaultOverlayDemoInitialState()) }

    BackHandler(onBack = onNavigateBack)

    Box(modifier = Modifier.fillMaxSize()) {
        OverlayPanelPrototype(
            overlayState = overlayState,
            items = items,
            onCollapse = { overlayState = OverlayDemoState.Collapsed },
            onExpand = { overlayState = OverlayDemoState.Expanded },
            onCapsuleClick = onOpenCapsuleDetail,
        )
    }
}

@Composable
private fun OverlayPanelPrototype(
    overlayState: OverlayDemoState,
    items: List<OverlayCapsuleItem>,
    onCollapse: () -> Unit,
    onExpand: () -> Unit,
    onCapsuleClick: (Long) -> Unit,
) {
    val density = LocalDensity.current
    var collapsedPillOffsetPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val contentH = maxHeight
        val contentW = maxWidth
        val panelTopPad = contentH * 0.1f
        val panelEndPad = contentW * 8f / 390f
        val slideXPx = remember(contentW, density) {
            with(density) { (contentW * 12f / 360f).toPx().roundToInt() }
        }
        val toolbarH = 32.dp
        val panelMaxH = contentH * 0.78f
        val gapToolbarStack = 8.dp
        val listHeight = (panelMaxH - toolbarH - gapToolbarStack).coerceAtLeast(48.dp)
        val thresholdPx = remember(contentW, density) {
            with(density) {
                maxOf(6.dp.toPx(), (contentW * 8f / 360f).toPx())
            }
        }
        val bottomMarginPx = remember(contentW, density) {
            with(density) { (contentW * 12f / 360f).toPx() }
        }
        val pillHeightPx = remember(density) { with(density) { 40.dp.toPx() } }
        val panelTopPx = remember(panelTopPad, density) { with(density) { panelTopPad.toPx() } }
        val maxPillOffsetPx = remember(contentH, bottomMarginPx, pillHeightPx, panelTopPx, density) {
            with(density) {
                (contentH.toPx() - bottomMarginPx - pillHeightPx - panelTopPx).coerceAtLeast(0f)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = panelTopPad, end = panelEndPad)
                .width(160.dp)
                .height(panelMaxH),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = overlayState != OverlayDemoState.Collapsed,
                enter = fadeIn(tween(160, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(160, easing = FastOutSlowInEasing)) { slideXPx },
                exit = fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                    slideOutHorizontally(tween(120, easing = FastOutSlowInEasing)) { slideXPx }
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
                        enabled = overlayState == OverlayDemoState.Expanded,
                        modifier = Modifier
                    )
                    val listDesc =
                        stringResource(R.string.flash_capsule_prototype_accessibility_capsule_list)
                    LazyColumn(
                        modifier = Modifier
                            .width(160.dp)
                            .height(listHeight)
                            .semantics { contentDescription = listDesc },
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items, key = { it.capsuleId }) { item ->
                            val row = item.toRowUi()
                            CapsuleRow(
                                item = row,
                                onClick = { onCapsuleClick(item.capsuleId) },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = overlayState == OverlayDemoState.Collapsed,
                enter = fadeIn(tween(160, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(120, easing = FastOutSlowInEasing))
            ) {
                CollapsedPill(
                    onExpand = onExpand,
                    offsetYPx = collapsedPillOffsetPx,
                    onOffsetYPxChange = { collapsedPillOffsetPx = it },
                    thresholdPx = thresholdPx,
                    maxOffsetPx = maxPillOffsetPx,
                    modifier = Modifier
                )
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
            .width(132.dp)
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
private fun CapsuleRow(
    item: CapsuleRowUiModel,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val ringPx = 2.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clickable(onClick = onClick)
            .shadow(
                elevation = 6.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.18f),
                spotColor = Color.Black.copy(alpha = 0.18f)
            )
            .clip(shape)
            .background(item.tone.toColor())
            .border(1.dp, MdStrokeCapsule, shape)
            .padding(start = 12.dp, end = 8.dp)
            .then(
                if (item.selected) {
                    Modifier.border(ringPx, Color.White.copy(alpha = 0.4f), shape)
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = item.text,
            color = MdTextOnColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            lineHeight = 15.6.sp
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            CapsuleActionIcon(kind = item.action)
        }
    }
}

@Composable
private fun CapsuleActionIcon(kind: CapsuleActionKind) {
    val tint = MdTextOnColor
    when (kind) {
        CapsuleActionKind.Arrow -> Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(10.dp),
            tint = tint
        )
        CapsuleActionKind.Send -> Icon(
            Icons.AutoMirrored.Outlined.Send,
            contentDescription = null,
            modifier = Modifier.size(10.dp),
            tint = tint
        )
        CapsuleActionKind.Check -> Icon(
            Icons.Outlined.Check,
            contentDescription = null,
            modifier = Modifier.size(10.dp),
            tint = tint
        )
    }
}

@Composable
private fun CollapsedPill(
    onExpand: () -> Unit,
    offsetYPx: Float,
    onOffsetYPxChange: (Float) -> Unit,
    thresholdPx: Float,
    maxOffsetPx: Float,
    modifier: Modifier = Modifier
) {
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }
    var dragStartMargin by remember { mutableFloatStateOf(0f) }
    var draggingBeyondThreshold by remember { mutableStateOf(false) }
    val latestOffsetPx = rememberUpdatedState(offsetYPx)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .offset { IntOffset(0, offsetYPx.roundToInt()) }
            .pointerInput(thresholdPx, maxOffsetPx) {
                detectVerticalDragGestures(
                    onDragStart = {
                        accumulatedDrag = 0f
                        dragStartMargin = latestOffsetPx.value
                        draggingBeyondThreshold = false
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        accumulatedDrag += dragAmount
                        if (abs(accumulatedDrag) >= thresholdPx) {
                            draggingBeyondThreshold = true
                            onOffsetYPxChange((dragStartMargin + accumulatedDrag).coerceIn(0f, maxOffsetPx))
                        }
                    },
                    onDragEnd = {
                        if (abs(accumulatedDrag) < thresholdPx) {
                            onExpand()
                        }
                        draggingBeyondThreshold = false
                    },
                    onDragCancel = {
                        draggingBeyondThreshold = false
                    }
                )
            }
            .height(40.dp)
            .shadow(10.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(MdToolbarBg)
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
            .alpha(if (draggingBeyondThreshold) 0.9f else 1f)
            .padding(horizontal = 14.dp)
    ) {
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = Color.White
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.flash_capsule_prototype_collapsed_label),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
