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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.style.TextDecoration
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
private val MdTodoCheckmarkOnFill = Color(0xFF2A3142)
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
    /** 工具条齿轮：进入应用主界面并结束本悬浮窗 Activity。 */
    onToolbarOpenMainApp: () -> Unit = {},
    /** 工具条「+」：打开悬浮快速输入（不自动录音）。 */
    onToolbarQuickInput: () -> Unit = {},
    /** 收起态待办方框：切换某条 todo 的完成状态（写入 DB）。 */
    onTodoItemDoneChange: (itemId: Long, isDone: Boolean) -> Unit = { _, _ -> },
    rootModifier: Modifier = Modifier.fillMaxSize(),
) {
    BackHandler(onBack = onNavigateBack)

    Box(modifier = rootModifier) {
        OverlayPanelPrototype(
            items = items,
            onCollapse = onNavigateBack,
            onCapsuleClick = onOpenCapsuleDetail,
            onToolbarOpenMainApp = onToolbarOpenMainApp,
            onToolbarQuickInput = onToolbarQuickInput,
            onTodoItemDoneChange = onTodoItemDoneChange,
        )
    }
}

@Composable
private fun OverlayPanelPrototype(
    items: List<OverlayCapsuleItem>,
    onCollapse: () -> Unit,
    onCapsuleClick: (Long) -> Unit,
    onToolbarOpenMainApp: () -> Unit,
    onToolbarQuickInput: () -> Unit,
    onTodoItemDoneChange: (Long, Boolean) -> Unit,
) {
    var expandedCapsuleId by remember { mutableLongStateOf(-1L) }
    var expandAllTodoCapsules by remember { mutableStateOf(false) }
    val expandedIdOrNull = expandedCapsuleId.takeIf { it >= 0L }

    LaunchedEffect(items) {
        val id = expandedIdOrNull
        if (id != null && items.none { it.capsuleId == id }) {
            expandedCapsuleId = -1L
        }
        if (expandAllTodoCapsules && items.none { it.contentMode == ContentModeValues.TODO }) {
            expandAllTodoCapsules = false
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
                    items(items, key = { it.capsuleId }) { item ->
                        val expanded =
                            (expandAllTodoCapsules && item.contentMode == ContentModeValues.TODO) ||
                                (item.capsuleId == expandedIdOrNull)
                        OverlayCapsuleFlashCard(
                            item = item,
                            expanded = expanded,
                            onTodoItemDoneChange = onTodoItemDoneChange,
                            onToggleExpanded = {
                                if (expandAllTodoCapsules && item.contentMode == ContentModeValues.TODO) {
                                    expandAllTodoCapsules = false
                                    expandedCapsuleId = -1L
                                } else {
                                    if (expandAllTodoCapsules) expandAllTodoCapsules = false
                                    expandedCapsuleId =
                                        if (expanded) -1L else item.capsuleId
                                }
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
            Icon(
                Icons.Filled.Settings,
                contentDescription = settingsCd,
                modifier = iconMod,
                tint = Color.White.copy(alpha = 0.88f),
            )
        }
        ToolbarIconButton(onClick = onAdd, enabled = enabled, modifier = btnMod) {
            Icon(Icons.Filled.Add, null, modifier = iconMod, tint = Color.White.copy(alpha = 0.88f))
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
                tint = Color.White.copy(alpha = 0.88f),
            )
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
            .border(1.5.dp, MdTextOnColor.copy(alpha = 0.82f), RoundedCornerShape(4.dp))
            .background(
                if (checked) MdTextOnColor.copy(alpha = 0.92f) else Color.Transparent,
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
                tint = MdTodoCheckmarkOnFill,
            )
        }
    }
}

@Composable
private fun OverlayCollapsedTodoChecklistBlock(
    item: OverlayCapsuleItem,
    onToggleExpanded: () -> Unit,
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
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleExpanded),
                    color = MdTextOnColor,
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
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                color = MdTextOnColor.copy(alpha = 0.92f),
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
                color = MdTextOnColor.copy(alpha = 0.92f),
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                modifier = Modifier.padding(end = 6.dp),
            )
            Text(
                text = firstIncomplete.text.ifBlank { "（空）" },
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onToggleExpanded),
                color = MdTextOnColor,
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
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onToggleExpanded),
                color = MdTextOnColor,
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
    if (lines.isNotEmpty()) {
        val scroll = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp)
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            lines.forEach { line ->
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
                        color = MdTextOnColor,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        textDecoration = if (line.isDone) TextDecoration.LineThrough else null,
                    )
                }
            }
        }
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
    onTodoItemDoneChange: (Long, Boolean) -> Unit,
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
            val collapsedTodoChecklist =
                item.contentMode == ContentModeValues.TODO && item.todoLines.isNotEmpty()
            if (collapsedTodoChecklist) {
                OverlayCollapsedTodoChecklistBlock(
                    item = item,
                    onToggleExpanded = onToggleExpanded,
                    onTodoItemDoneChange = onTodoItemDoneChange,
                )
            } else {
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
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CapsuleTypeUpperStrip(
                    selectedType = item.capsuleType,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onToggleExpanded) {
                    Text(
                        text = stringResource(R.string.flash_capsule_prototype_card_collapse),
                        color = MdTextOnColor,
                        fontSize = 12.sp,
                    )
                }
            }
            if (item.contentMode == ContentModeValues.TODO && item.todoLines.isNotEmpty()) {
                OverlayExpandedTodoChecklistBlock(
                    item = item,
                    onTodoItemDoneChange = onTodoItemDoneChange,
                )
            } else {
                Text(
                    text = fullBody,
                    color = MdTextOnColor,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                )
            }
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
