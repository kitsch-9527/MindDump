package com.example.minddump.feature.flashnote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.ui.theme.CapsuleDisplaySurfaceMode
import com.example.minddump.feature.capsule.ui.theme.CapsuleOverlayStylePalette
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTokens
import com.example.minddump.feature.capsule.ui.theme.HomeStyleAlpha
import com.example.minddump.feature.capsule.ui.theme.HomeStyleTokens
import com.example.minddump.feature.capsule.ui.theme.capsuleModeVisualTokens
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor

private val OverlayHomeCardShadow =
    capsuleModeVisualTokens(CapsuleDisplaySurfaceMode.HomePaper).cardShadow

private val OverlayPanelContentWidth = 296.dp
private val OverlayToolbarHeight = 44.dp
private val OverlayToolbarCorner = 16.dp
private val OverlayToolbarIconSize = 18.dp
private val OverlayToolbarIconButtonSize = 40.dp

private fun overlayTypeSortRank(capsuleType: String): Int = when (capsuleType) {
    CapsuleTypeValues.RED -> 0 // 重要
    CapsuleTypeValues.ORANGE -> 1 // 待办
    else -> 2 // 其他
}

/** 工具条展开/收起：仅作用于红色「重要」与待办模式胶囊。 */
private fun overlayToolbarBulkExpandTarget(item: OverlayCapsuleItem): Boolean =
    item.capsuleType == CapsuleTypeValues.RED ||
        item.contentMode == ContentModeValues.TODO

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
fun FlashCapsulePrototypeDemoScreen(
    items: List<OverlayCapsuleItem>,
    onNavigateBack: () -> Unit,
    /** 工具条齿轮：进入应用主界面并结束本悬浮窗 Activity。 */
    onToolbarOpenMainApp: () -> Unit = {},
    /** 工具条「+」：打开与长按音量键相同的悬浮快速输入（不自动按住录音）。 */
    onToolbarQuickInput: () -> Unit = {},
    /** 收起态待办方框：切换某条 todo 的完成状态（写入 DB）。 */
    onTodoItemDoneChange: (itemId: Long, isDone: Boolean) -> Unit = { _, _ -> },
    /** 长按胶囊：在主应用内打开对应胶囊详情。 */
    onCapsuleOpenInApp: (capsuleId: Long) -> Unit = {},
    rootModifier: Modifier = Modifier.fillMaxSize(),
) {
    BackHandler(onBack = onNavigateBack)

    Box(modifier = rootModifier) {
        val outsideTapSource = remember { MutableInteractionSource() }
        Box(
            Modifier
                .matchParentSize()
                .clickable(
                    interactionSource = outsideTapSource,
                    indication = null,
                ) { onNavigateBack() },
        )
        OverlayPanelPrototype(
            items = items,
            onCollapse = onNavigateBack,
            onToolbarOpenMainApp = onToolbarOpenMainApp,
            onToolbarQuickInput = onToolbarQuickInput,
            onTodoItemDoneChange = onTodoItemDoneChange,
            onCapsuleOpenInApp = onCapsuleOpenInApp,
        )
    }
}

@Composable
private fun OverlayPanelPrototype(
    items: List<OverlayCapsuleItem>,
    onCollapse: () -> Unit,
    onToolbarOpenMainApp: () -> Unit,
    onToolbarQuickInput: () -> Unit,
    onTodoItemDoneChange: (Long, Boolean) -> Unit,
    onCapsuleOpenInApp: (capsuleId: Long) -> Unit,
) {
    val sortedItems = remember(items) { items.sortedBy { overlayTypeSortRank(it.capsuleType) } }
    var expandedCapsuleId by remember { mutableLongStateOf(-1L) }
    var expandAllTodoCapsules by remember { mutableStateOf(false) }
    val expandedIdOrNull = expandedCapsuleId.takeIf { it >= 0L }

    LaunchedEffect(sortedItems) {
        val id = expandedIdOrNull
        if (id != null && sortedItems.none { it.capsuleId == id }) {
            expandedCapsuleId = -1L
        }
        if (expandAllTodoCapsules && sortedItems.none { overlayToolbarBulkExpandTarget(it) }) {
            expandAllTodoCapsules = false
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val contentH = maxHeight
        val contentW = maxWidth
        val panelTopPad = contentH * 0.1f
        val panelEndPad = contentW * 8f / 390f
        val toolbarH = OverlayToolbarHeight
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
                    onSettings = onToolbarOpenMainApp,
                    onAdd = onToolbarQuickInput,
                    expandAllTodosActive = expandAllTodoCapsules,
                    onExpandAllTodos = {
                        expandAllTodoCapsules = !expandAllTodoCapsules
                        if (expandAllTodoCapsules) {
                            expandedCapsuleId = -1L
                        }
                    },
                    onCollapse = onCollapse,
                    enabled = true,
                    modifier = Modifier.fillMaxWidth(),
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
                    items(sortedItems, key = { it.capsuleId }) { item ->
                        val expanded =
                            (expandAllTodoCapsules && overlayToolbarBulkExpandTarget(item)) ||
                                (item.capsuleId == expandedIdOrNull)
                        OverlayCapsuleFlashCard(
                            item = item,
                            expanded = expanded,
                            onTodoItemDoneChange = onTodoItemDoneChange,
                            onOpenInApp = { onCapsuleOpenInApp(item.capsuleId) },
                            onToggleExpanded = {
                                if (expandAllTodoCapsules && overlayToolbarBulkExpandTarget(item)) {
                                    expandAllTodoCapsules = false
                                    expandedCapsuleId = -1L
                                } else {
                                    if (expandAllTodoCapsules) expandAllTodoCapsules = false
                                    expandedCapsuleId =
                                        if (expanded) -1L else item.capsuleId
                                }
                            },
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
    expandAllTodosActive: Boolean,
    onExpandAllTodos: () -> Unit,
    onCollapse: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val toolbarDesc = stringResource(R.string.flash_capsule_prototype_accessibility_toolbar)
    val settingsCd = stringResource(R.string.flash_capsule_prototype_accessibility_open_main_app)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(OverlayToolbarHeight)
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(OverlayToolbarCorner),
                ambientColor = OverlayHomeCardShadow,
                spotColor = OverlayHomeCardShadow,
            )
            .clip(RoundedCornerShape(OverlayToolbarCorner))
            .background(HomeStyleTokens.topBarBackground)
            .padding(horizontal = 8.dp)
            .semantics { contentDescription = toolbarDesc },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        val iconMod = Modifier.size(OverlayToolbarIconSize)
        val btnMod = Modifier.size(OverlayToolbarIconButtonSize)
        ToolbarIconButton(
            onClick = onSettings,
            enabled = enabled,
            modifier = btnMod
        ) {
            Icon(
                Icons.Filled.Settings,
                contentDescription = settingsCd,
                modifier = iconMod,
                tint = HomeStyleTokens.topBarForeground.copy(
                    alpha = HomeStyleAlpha.iconOnStrongSurface,
                ),
            )
        }
        ToolbarIconButton(onClick = onAdd, enabled = enabled, modifier = btnMod) {
            Icon(
                Icons.Filled.Add,
                null,
                modifier = iconMod,
                tint = HomeStyleTokens.topBarForeground.copy(
                    alpha = HomeStyleAlpha.iconOnStrongSurface,
                ),
            )
        }
        val expandCd = if (expandAllTodosActive) {
            stringResource(R.string.flash_capsule_prototype_accessibility_collapse_all_todos)
        } else {
            stringResource(R.string.flash_capsule_prototype_accessibility_expand_all_todos)
        }
        ToolbarIconButton(onClick = onExpandAllTodos, enabled = enabled, modifier = btnMod) {
            Icon(
                imageVector = if (expandAllTodosActive) Icons.Filled.UnfoldLess else Icons.Filled.UnfoldMore,
                contentDescription = expandCd,
                modifier = iconMod,
                tint = HomeStyleTokens.topBarForeground.copy(
                    alpha = HomeStyleAlpha.iconOnStrongSurface,
                ),
            )
        }
        ToolbarIconButton(onClick = onCollapse, enabled = enabled, modifier = btnMod) {
            Icon(
                Icons.Filled.ChevronLeft,
                null,
                modifier = iconMod,
                tint = HomeStyleTokens.topBarForeground.copy(
                    alpha = HomeStyleAlpha.iconOnStrongSurface,
                ),
            )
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
        modifier = modifier.clip(RoundedCornerShape(8.dp))
    ) {
        content()
    }
}

@Composable
private fun CompactTodoCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    toggleContentDescription: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(
                1.5.dp,
                CapsuleOverlayStylePalette.onTintedCapsuleCheckboxBorder,
                RoundedCornerShape(4.dp),
            )
            .background(
                if (checked) {
                    CapsuleOverlayStylePalette.onTintedCapsuleCheckboxFill
                } else {
                    Color.Transparent
                },
            )
            .semantics { contentDescription = toggleContentDescription }
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = HomeStyleTokens.primaryOnPaper,
            )
        }
    }
}

@Composable
private fun OverlayCollapsedTodoChecklistBlock(
    item: OverlayCapsuleItem,
    onTodoItemDoneChange: (Long, Boolean) -> Unit,
) {
    val lines = item.todoLines
    if (lines.isEmpty()) return

    val firstIncomplete = lines.firstOrNull { !it.isDone }
    if (firstIncomplete == null) {
        if (lines.size == 1) {
            val line = lines[0]
            val lineCd = stringResource(
                R.string.flash_capsule_prototype_todo_checkbox_cd,
                line.text.ifBlank { "…" },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactTodoCheckbox(
                    checked = true,
                    onCheckedChange = { onTodoItemDoneChange(line.itemId, it) },
                    toggleContentDescription = lineCd,
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text(
                    text = line.text.ifBlank { "（空）" },
                    modifier = Modifier.weight(1f),
                    color = HomeStyleTokens.topBarForeground,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = TextDecoration.LineThrough,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.flash_capsule_prototype_todo_all_done),
                modifier = Modifier.fillMaxWidth(),
                color = CapsuleOverlayStylePalette.onTintedCapsuleSecondaryLabelWarm,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }

    val showProgress = lines.size > 1
    val doneCount = lines.count { it.isDone }
    val total = lines.size
    val progressLabel =
        stringResource(R.string.todo_overlay_collapsed_progress, doneCount, total)
    val lineCd = stringResource(
        R.string.flash_capsule_prototype_todo_checkbox_cd,
        firstIncomplete.text.ifBlank { "…" },
    )
    if (showProgress) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = progressLabel,
                color = CapsuleOverlayStylePalette.onTintedCapsuleSecondaryLabelWarm,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                modifier = Modifier.padding(end = 6.dp),
            )
            Text(
                text = firstIncomplete.text.ifBlank { "（空）" },
                modifier = Modifier.weight(1f),
                color = HomeStyleTokens.topBarForeground,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactTodoCheckbox(
                checked = false,
                onCheckedChange = { onTodoItemDoneChange(firstIncomplete.itemId, it) },
                toggleContentDescription = lineCd,
                modifier = Modifier.padding(end = 6.dp),
            )
            Text(
                text = firstIncomplete.text.ifBlank { "（空）" },
                modifier = Modifier.weight(1f),
                color = HomeStyleTokens.topBarForeground,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OverlayExpandedTodoChecklistBlock(
    item: OverlayCapsuleItem,
    onTodoItemDoneChange: (Long, Boolean) -> Unit,
) {
    val lines = item.todoLines
    if (lines.isEmpty()) return

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(lines, key = { it.itemId }) { line ->
            val lineCd = stringResource(
                R.string.flash_capsule_prototype_todo_checkbox_cd,
                line.text.ifBlank { "…" },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactTodoCheckbox(
                    checked = line.isDone,
                    onCheckedChange = { onTodoItemDoneChange(line.itemId, it) },
                    toggleContentDescription = lineCd,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text(
                    text = line.text.ifBlank { "（空）" },
                    modifier = Modifier.weight(1f),
                    color = HomeStyleTokens.topBarForeground,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textDecoration = if (line.isDone) TextDecoration.LineThrough else null,
                )
            }
        }
    }
}

@Composable
private fun OverlayCapsuleFlashCard(
    item: OverlayCapsuleItem,
    expanded: Boolean,
    onTodoItemDoneChange: (Long, Boolean) -> Unit,
    onOpenInApp: () -> Unit,
    onToggleExpanded: () -> Unit,
) {
    val shape = CapsuleUiTokens.Shape.Panel
    val cardBg = capsuleTypeColor(item.capsuleType)
    val preview = overlayCapsulePreviewText(item)
    val fullBody = item.content.trim().ifEmpty { "（空内容）" }
    val cardInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = tween(
                    durationMillis = 220,
                    easing = FastOutSlowInEasing,
                ),
                alignment = Alignment.TopStart,
            )
            .shadow(
                elevation = 4.dp,
                shape = shape,
                ambientColor = OverlayHomeCardShadow,
                spotColor = OverlayHomeCardShadow,
            )
            .clip(shape)
            .background(cardBg)
            .border(1.dp, CapsuleOverlayStylePalette.capsuleHairlineOnTint, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .combinedClickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onToggleExpanded,
                onLongClick = onOpenInApp,
            ),
    ) {
        if (!expanded) {
            val collapsedTodoChecklist =
                item.contentMode == ContentModeValues.TODO && item.todoLines.isNotEmpty()
            if (collapsedTodoChecklist) {
                OverlayCollapsedTodoChecklistBlock(
                    item = item,
                    onTodoItemDoneChange = onTodoItemDoneChange,
                )
            } else {
                Text(
                    text = preview,
                    modifier = Modifier.fillMaxWidth(),
                    color = HomeStyleTokens.topBarForeground,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            if (item.contentMode == ContentModeValues.TODO && item.todoLines.isNotEmpty()) {
                OverlayExpandedTodoChecklistBlock(
                    item = item,
                    onTodoItemDoneChange = onTodoItemDoneChange,
                )
            } else {
                val textScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(textScroll),
                ) {
                    MarkdownReadOnlyPreview(
                        markdown = fullBody,
                        placeholder = stringResource(R.string.capsule_input_label),
                        modifier = Modifier.fillMaxWidth(),
                        onLongPress = onOpenInApp,
                        textColor = HomeStyleTokens.topBarForeground,
                        placeholderColor = HomeStyleTokens.topBarForeground.copy(
                            alpha = HomeStyleAlpha.placeholderOnStrongForeground,
                        ),
                    )
                }
            }
        }
    }
}
