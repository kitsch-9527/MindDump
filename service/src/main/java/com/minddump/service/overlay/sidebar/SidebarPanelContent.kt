package com.minddump.service.overlay.sidebar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Payment
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minddump.core.data.RecentCapsuleUi
import com.minddump.core.external.ExternalActions
import com.minddump.service.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

enum class SidebarToolBrand { WECHAT, ALIPAY, NEUTRAL }

data class SidebarToolUi(
    val action: ExternalActions,
    val label: String,
    val brand: SidebarToolBrand,
    val available: Boolean,
)

/** 勾掉撤销窗（OPEN.UNDO，23 号 §5.1/§3.4 W4）：数据已落库，纯 UI 态。 */
private const val UNDO_WINDOW_MS = 5_000L
private const val LEAVING_MS = 260
/** 剪贴板 ⎘ 青圈激活时长（Q12，约 900ms，controller 复位）。 */
internal const val CLIPBOARD_RING_MS = 900L
/** 新药丸弹入最近区高亮时长（Q9/Q12）。 */
private const val FLASH_HIGHLIGHT_MS = 1_200L

/** 面板展开/收起位切换过渡时长（Q10）。 */
private const val PANEL_TOP_TRANSITION_MS = 280

/**
 * 功能条钮的圆形视觉直径（「+」蓝实钮 / 剪贴板青 ring）：功能条收窄到与胶囊同高后，
 * 原 34dp 几乎顶满上下边，按比例内收；命中区仍为整格 40×36dp。
 */
private const val TOOL_BUTTON_VISUAL_DP = 28

/** 多行 / 展开态胶囊的圆角：沿用单行胶囊（36dp 高）的端帽曲率 18dp，圆圈勾选框不会被裁切。 */
private const val CAPSULE_CORNER_RADIUS_DP = 18

/**
 * 收起态下展开内容的高度上限（px）：一个很大的有限值，只为满足 `verticalScroll` 不接受无限高。
 * 必须是有限值且不超过 Compose `Constraints` 的可表示上限（约 26 万 px，超出会直接抛异常）。
 */
private const val COLLAPSED_BODY_MAX_PX = 1 shl 16

/**
 * 品牌行圆图标（2026-11-28 用户定案「去 label、图标放大、缩短间距」；真机走查「图标放大、保持间距」）：
 * 视觉圆 36→48dp、内部 glyph 20→28dp；命中格 = 圆 + 两侧各 2dp，格间 8dp——
 * 圆缘间距恒 12dp、圆心距 ≈60dp（原撑满面板 SpaceEvenly 时 ≈75dp）。
 */
private const val BRAND_ICON_VISUAL_DP = 48
private const val BRAND_ICON_GLYPH_DP = 28
private const val BRAND_ICON_TOUCH_DP = BRAND_ICON_VISUAL_DP + 4
private const val BRAND_ICON_GAP_DP = 8

/**
 * 智能侧边栏 v4 浮空胶囊面板（24 号 §1.1 S1–S12 / Q1–Q12）。
 *
 * 无卡背景（玻璃 Surface 退役）：透明捕获层（不压暗，点击空白关闭）+ 元素浮空。
 * 三区块自上而下：置顶功能胶囊（ToolRail 5 钮）→ 品牌快捷入口（BrandRow 4 圆图标）→
 * 胶囊内容显示（待办区 ○ 换壳 + 最近区胶囊 feed）。功能条 / 待办胶囊 / 最近胶囊同高同形
 * （[SidebarGeometry.CAPSULE_HEIGHT_DP]，2026-11-28 用户定案；待办与最近共壳 [CapsulePill]）。
 * 收起态只渲染 ToolRail：窗口仍全屏时功能条先滑到收起位（垂直对齐把手原位，Q10），
 * [windowCollapsed] 置位后窗口已收缩为胶囊大小、内容改用窗口坐标 (0,0)。
 * 把手与布局域不动（Z4 延续）。由 [SmartSidebarOverlayController] 放进 TYPE_ACCESSIBILITY_OVERLAY 窗口。
 */
@Composable
fun SidebarPanelContent(
    side: SidebarSide,
    panelMarginPx: Int,
    panelWidthPx: Int,
    railWidthPx: Int,
    topInsetPx: Int,
    bottomInsetPx: Int,
    /** 跟手滑出比例 0..1，以 lambda 传入：滑出过程每帧只更新图层属性，不重组整个面板。 */
    revealFraction: () -> Float,
    collapsed: Boolean,
    windowCollapsed: Boolean,
    collapsedTopPx: Int,
    tools: List<SidebarToolUi>,
    feedState: SidebarFeedState?,
    recentState: List<RecentCapsuleUi>?,
    flashCapsuleId: String?,
    clipboardRinging: Boolean,
    onToolClick: (SidebarToolUi) -> Unit,
    onCapture: () -> Unit,
    onClipboardCapture: () -> Unit,
    onToggleCollapse: () -> Unit,
    onCollapseSettled: () -> Unit,
    onLaunchInputBubble: () -> Unit,
    onVoiceHold: () -> Unit,
    onInbox: () -> Unit,
    onTrash: () -> Unit,
    onRecentOpenAll: () -> Unit,
    onTodoToggle: (capsuleId: String, ordinal: Int, expectedText: String, done: Boolean, onFailure: () -> Unit) -> Unit,
    onTodoOpen: (capsuleId: String) -> Unit,
    onTodoPlay: (capsuleId: String) -> Unit,
    onTodoOpenAll: () -> Unit,
    onRecentOpen: (capsuleId: String) -> Unit,
    onRecentCopy: (capsuleId: String) -> Unit,
    onRecentDelete: (capsuleId: String) -> Unit,
    onRecentPlay: (capsuleId: String) -> Unit,
    onClose: () -> Unit,
) {
    val density = LocalDensity.current
    val panelWidthDp = with(density) { panelWidthPx.toDp() }
    val railWidthDp = with(density) { railWidthPx.toDp() }
    val closeLabel = stringResource(R.string.sidebar_close)
    // 功能条贴把手侧：收起态（只剩功能条）与展开态的右缘/左缘一致，窗口收缩时不错位。
    val railSide: Alignment.Horizontal = if (side == SidebarSide.RIGHT) Alignment.End else Alignment.Start

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val metrics = SidebarScreenMetrics(
            widthPx = constraints.maxWidth,
            heightPx = constraints.maxHeight,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
        )
        val panelMaxHeight = (maxHeight - with(density) { (topInsetPx + bottomInsetPx).toDp() } - 32.dp)
            .coerceAtLeast(0.dp)

        // 展开态顶部（内容实测高度 → 垂直居中后上移 10% 屏高 + 安全区钳制）；
        // 收起态顶部 = controller 给定的收起位（把手原位钳制，Q10）。切换 280ms 过渡。
        var contentHeightPx by remember { mutableIntStateOf(0) }
        val expandedTopPx = SidebarGeometry.panelTopPx(
            metrics = metrics,
            panelHeightPx = contentHeightPx,
            density = density.density,
            verticalRaisePct = SidebarGeometry.PANEL_VERTICAL_RAISE_PCT,
        )
        val targetTopPx = if (collapsed) collapsedTopPx else expandedTopPx
        // 首帧（内容还没测到高度）不建动画状态：contentHeightPx 初值 0 会让顶部先落在屏幕中部，
        // 若带着动画状态，同帧测得真实高度后内容就要从屏幕中部「滑」到位（280ms）——
        // 每次开门都多一段不该有的纵向滑动。首帧本身不会被画出来（布局写入的高度会在同帧内
        // 触发重组 + 重排），直接用目标值即可；之后的高度变化 / 收起展开才走动画。
        val animatedTop: State<Int>? =
            if (contentHeightPx == 0 && !collapsed) {
                null
            } else {
                animateIntAsState(
                    targetValue = targetTopPx,
                    animationSpec = tween(PANEL_TOP_TRANSITION_MS, easing = LinearOutSlowInEasing),
                    label = "panelTop",
                )
            }
        val topPx = animatedTop?.value ?: targetTopPx

        // 收起落位：功能条滑到收起位即通知 controller 收缩窗口（见 toggleCollapse）。
        LaunchedEffect(collapsed, collapsedTopPx) {
            if (!collapsed) return@LaunchedEffect
            snapshotFlow { animatedTop?.value ?: targetTopPx }.first { it == collapsedTopPx }
            onCollapseSettled()
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // ── 透明捕获层（Q11）：不压暗，点击空白/返回关闭；收起态不渲染（胶囊外触摸归宿主） ──
            if (!collapsed) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = revealFraction().coerceIn(0f, 1f) }
                        .background(Color(SidebarVisualTokens.captureLayer()))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClose,
                        )
                        .semantics { contentDescription = closeLabel },
                )
            }

            // 面板视口：面板内容恒按面板宽测量、贴把手侧放置。窗口收缩成功能条大小后，
            // 超出窗口的部分被裁掉，但内容的测量约束没变（里面的文本不用重新排版）。
            PanelViewport(
                side = side,
                panelWidthPx = panelWidthPx,
                // 窗口已收缩为功能条大小：边距已由窗口摆位承担，这里不再叠。
                marginPx = if (windowCollapsed) 0 else panelMarginPx,
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        // 窗口已收缩为功能条大小：窗口坐标即胶囊坐标（y=0），不再叠收起位偏移。
                        .offset { IntOffset(0, if (windowCollapsed) 0 else topPx) }
                        .graphicsLayer {
                            // 跟手滑出（v2 保留）：fraction=0 完全在屏幕外，1 归位。
                            // 在图层 lambda 里读 revealFraction：滑出过程每帧只更新图层属性，不重组整个面板。
                            val reveal = revealFraction().coerceIn(0f, 1f)
                            translationX = panelWidthPx * (1f - reveal) *
                                (if (side == SidebarSide.RIGHT) 1f else -1f)
                            alpha = reveal
                        }
                        // 只记展开态的高度（收起态量到的是功能条）：再展开时位移动画一开始就有正确目标。
                        .onSizeChanged { if (!collapsed) contentHeightPx = it.height },
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // ── 区块 1 · 置顶功能胶囊（Q2/Q3：5 钮） ──────────────────
                        ToolRail(
                            width = railWidthDp,
                            clipboardRinging = clipboardRinging,
                            collapsed = collapsed,
                            modifier = Modifier.align(railSide),
                            onCapture = onCapture,
                            onClipboardCapture = onClipboardCapture,
                            onToggleCollapse = onToggleCollapse,
                            onLaunchInputBubble = onLaunchInputBubble,
                            onVoiceHold = onVoiceHold,
                        )

                        // ── 展开内容：区块 2 品牌快捷入口 + 区块 3 胶囊内容显示 ────────
                        // 收起态（功能条态）不卸载它，只是高度归零 + 淡出：组合留在原地，再展开时
                        // 不用从头组合（实测从头组合 40ms，正好落在展开手势的头一帧上）。
                        PanelBody(
                            collapsed = collapsed,
                            maxHeight = panelMaxHeight,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // 品牌行（Q8：4 圆图标，居中于功能条下方）
                                BrandRow(
                                    tools = tools,
                                    modifier = Modifier
                                        .align(railSide)
                                        .width(railWidthDp)
                                        .padding(top = 10.dp),
                                    onToolClick = onToolClick,
                                )

                                // 胶囊内容显示（待办区 + 最近区，Q1）
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                ) {
                                    TodoSection(
                                        feedState = feedState,
                                        recentState = recentState,
                                        onCapture = onCapture,
                                        onTodoToggle = onTodoToggle,
                                        onTodoOpen = onTodoOpen,
                                        onTodoPlay = onTodoPlay,
                                        onOpenAll = onTodoOpenAll,
                                    )
                                    RecentSection(
                                        items = recentState,
                                        flashCapsuleId = flashCapsuleId,
                                        feedEmpty = feedState != null && feedState.capsules.isEmpty(),
                                        onInbox = onInbox,
                                        onTrash = onTrash,
                                        onOpenAll = onRecentOpenAll,
                                        onOpen = onRecentOpen,
                                        onCopy = onRecentCopy,
                                        onDelete = onRecentDelete,
                                        onPlay = onRecentPlay,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 面板视口：占满窗口，把面板内容**按恒定的面板宽度**测量，并贴把手侧放置（距屏幕边 [marginPx]）。
 * 窗口收缩成功能条大小后，宽度超过窗口的部分向屏幕内侧裁掉——内容的测量约束不变，文本不用重新排版。
 * 不用 `requiredWidth` 做这件事：父空间不够宽时它会把内容居中而不是贴边（实测收起后功能条左移约 107px）。
 */
@Composable
private fun PanelViewport(
    side: SidebarSide,
    panelWidthPx: Int,
    marginPx: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val viewportWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else panelWidthPx
        val viewportHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else Constraints.Infinity
        val placeable = measurables.first().measure(Constraints(maxWidth = panelWidthPx, maxHeight = viewportHeight))
        val x = if (side == SidebarSide.RIGHT) viewportWidth - panelWidthPx - marginPx else marginPx
        val height = if (viewportHeight == Constraints.Infinity) placeable.height else viewportHeight
        layout(viewportWidth, height) { placeable.placeRelative(x, 0) }
    }
}

/**
 * 面板展开内容的「可折叠壳」：收起态仍保持组合——高度报 0、整体淡出——再展开时不必从头组合。
 * 展开态上限 = [maxHeight] 扣掉功能条后的余量；收起态给一个很大的有限上限，子树照常测量
 * （`verticalScroll` 不接受无限高），文本等叶子节点的约束与展开态一致，布局缓存全部命中。
 */
@Composable
private fun PanelBody(
    collapsed: Boolean,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val bodyAlpha by animateFloatAsState(
        targetValue = if (collapsed) 0f else 1f,
        animationSpec = tween(120, easing = LinearOutSlowInEasing),
        label = "panelBodyAlpha",
    )
    val railHeightPx = with(LocalDensity.current) { SidebarGeometry.CAPSULE_HEIGHT_DP.dp.roundToPx() }
    Layout(
        content = content,
        modifier = modifier
            .graphicsLayer { alpha = bodyAlpha }
            .drawWithContent { if (bodyAlpha > 0f) drawContent() },
    ) { measurables, constraints ->
        val limit = if (collapsed) {
            COLLAPSED_BODY_MAX_PX
        } else {
            minOf(constraints.maxHeight, (maxHeight.roundToPx() - railHeightPx).coerceAtLeast(0))
        }
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0, maxHeight = limit)) }
        val height = if (collapsed) 0 else placeables.maxOfOrNull { it.height } ?: 0
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeables.maxOfOrNull { it.width } ?: 0
        layout(width, height) {
            placeables.forEach { it.placeRelative(0, 0) }
        }
    }
}

// ── 区块 1 · 功能条 ToolRail（Q2/Q3/Q12）────────────────────────────────────────

/**
 * 功能条胶囊：与待办/最近胶囊同高（[SidebarGeometry.CAPSULE_HEIGHT_DP]，2026-11-28 用户定案）、
 * 999dp 全圆角；宽度按内容包紧（[SidebarGeometry.TOOL_RAIL_WIDTH_DP]），不撑满面板。
 * [modifier] 由调用方决定贴边（展开态在 Column 里、收起态在 Box 里，都贴把手侧）。
 */
@Composable
private fun ToolRail(
    width: Dp,
    clipboardRinging: Boolean,
    collapsed: Boolean,
    modifier: Modifier = Modifier,
    onCapture: () -> Unit,
    onClipboardCapture: () -> Unit,
    onToggleCollapse: () -> Unit,
    onLaunchInputBubble: () -> Unit,
    onVoiceHold: () -> Unit,
) {
    Row(
        modifier = modifier
            .width(width)
            .height(SidebarGeometry.CAPSULE_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(SidebarVisualTokens.toolRailFill()))
            .padding(horizontal = SidebarGeometry.TOOL_RAIL_PADDING_DP.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val railInk = Color(SidebarVisualTokens.TOOL_RAIL_INK)
        val writeDesc = stringResource(R.string.sidebar_a11y_tool_write)
        // 写一条（+ 蓝实钮，Q2）：功能条唯一实色钮。
        ToolButton(onClick = onCapture, contentDescription = writeDesc) {
            Box(
                modifier = Modifier
                    .size(TOOL_BUTTON_VISUAL_DP.dp)
                    .clip(CircleShape)
                    .background(Color(SidebarVisualTokens.WRITE_BUTTON)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        val clipboardDesc = stringResource(R.string.sidebar_a11y_tool_clipboard)
        // 剪贴板（⎘，Q9/Q12）：激活 → 青 ring。
        ToolButton(onClick = onClipboardCapture, contentDescription = clipboardDesc) {
            Box(
                modifier = Modifier
                    .size(TOOL_BUTTON_VISUAL_DP.dp)
                    .clip(CircleShape)
                    .then(
                        if (clipboardRinging) {
                            Modifier.border(2.dp, Color(SidebarVisualTokens.CLIPBOARD_RING), CircleShape)
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = railInk,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        val collapseDesc = stringResource(
            if (collapsed) R.string.sidebar_a11y_tool_expand else R.string.sidebar_a11y_tool_collapse,
        )
        // ⌃⌄ 收起/展开（Q10）。
        ToolButton(onClick = onToggleCollapse, contentDescription = collapseDesc) {
            Icon(
                imageVector = if (collapsed) Icons.Outlined.UnfoldMore else Icons.Outlined.UnfoldLess,
                contentDescription = null,
                tint = railInk,
                modifier = Modifier.size(24.dp),
            )
        }

        val saveDesc = stringResource(R.string.sidebar_a11y_tool_save)
        // 🔖 唤起快速输入（Q3；与 W6 降级共用 controller 入口）。
        ToolButton(onClick = onLaunchInputBubble, contentDescription = saveDesc) {
            Icon(
                imageVector = Icons.Outlined.BookmarkBorder,
                contentDescription = null,
                tint = railInk,
                modifier = Modifier.size(20.dp),
            )
        }

        val speakDesc = stringResource(R.string.sidebar_a11y_tool_speak)
        // 🎤 按住说话：按下即关面板启语音宿主（v3 链路沿用）。
        ToolButton(onClick = onVoiceHold, contentDescription = speakDesc) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = null,
                tint = railInk,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 圆形视觉 [TOOL_BUTTON_VISUAL_DP] + 40dp 宽命中区，高度铺满功能条胶囊（与胶囊同高，§10.3 a11y）。 */
@Composable
private fun ToolButton(
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = SidebarGeometry.TOOL_BUTTON_WIDTH_DP.dp, height = SidebarGeometry.CAPSULE_HEIGHT_DP.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

// ── 区块 2 · 品牌快捷入口（Q8）──────────────────────────────────────────────────

/**
 * 品牌行：4 枚品牌圆图标按内容包紧，无 label chip——名称不上屏，转圆图标的 contentDescription。
 * [modifier] 由调用方决定横向落点（居中于功能条下方）与上间距。行宽可略超功能条宽：
 * [wrapContentWidth] unbounded 让各格按真实尺寸测量并居中、两侧对称外溢，不被挤压。
 */
@Composable
private fun BrandRow(
    tools: List<SidebarToolUi>,
    modifier: Modifier = Modifier,
    onToolClick: (SidebarToolUi) -> Unit,
) {
    Row(
        modifier = modifier.wrapContentWidth(Alignment.CenterHorizontally, unbounded = true),
        horizontalArrangement = Arrangement.spacedBy(BRAND_ICON_GAP_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tools.forEach { tool ->
            Box(
                modifier = Modifier
                    .size(BRAND_ICON_TOUCH_DP.dp)
                    .alpha(if (tool.available) 1f else 0.38f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onToolClick(tool) },
                    )
                    .semantics { contentDescription = tool.label },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(BRAND_ICON_VISUAL_DP.dp)
                        .clip(CircleShape)
                        .background(brandColor(tool.brand)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = iconFor(tool.action),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(BRAND_ICON_GLYPH_DP.dp),
                    )
                }
            }
        }
    }
}

// ── 区块 3a · 待办区（Q4/Q5/Q7：○ 换壳 + 原位展开卡）────────────────────────────

@Composable
private fun TodoSection(
    feedState: SidebarFeedState?,
    recentState: List<RecentCapsuleUi>?,
    onCapture: () -> Unit,
    onTodoToggle: (capsuleId: String, ordinal: Int, expectedText: String, done: Boolean, onFailure: () -> Unit) -> Unit,
    onTodoOpen: (capsuleId: String) -> Unit,
    onTodoPlay: (capsuleId: String) -> Unit,
    onOpenAll: () -> Unit,
) {
    // 首帧直接拿 feed 胶囊播种（服务常驻 feed，开门即有数据）：面板首帧就出内容，
    // 不再「先空后填」多付一帧重排（开面板动画卡顿成因之一）。
    val state = remember { TodoSectionState(feedState?.capsules.orEmpty()) }

    fun undoPill(pill: TodoPillUi) {
        // 撤销（W2）：界面先复位，仓库回写未完成；写失败则回到已勾态（25 号 S22）。
        state.undo(pill)
        onTodoToggle(pill.capsuleId, pill.ordinal, pill.text, false) {
            state.writeFailed(pill, applied = false)
        }
    }

    // feed 回流 / 置顶变化：本地镜像与 feed 对齐（顺序跟随 feed，撤销窗内的行保留）。
    LaunchedEffect(feedState) {
        feedState?.capsules?.let(state::reconcile)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 区头 chip（Q13）：左「待办」，右侧「已完成 N/M」+「全部 ›」——灰白不透明底 + 黑字。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionChip(text = stringResource(R.string.sidebar_section_todos))
            Spacer(modifier = Modifier.weight(1f))
            if (feedState != null && feedState.totalCount > 0) {
                SectionChip(
                    text = stringResource(
                        R.string.sidebar_section_todo_done,
                        feedState.completedCount,
                        feedState.totalCount,
                    ),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            SectionChip(
                text = stringResource(R.string.sidebar_todos_all) + " ›",
                onClick = onOpenAll,
            )
        }

        when {
            feedState == null -> SkeletonPills()
            state.localPills.isEmpty() && (recentState == null || recentState.isEmpty()) ->
                EmptyFeed(onCapture = onCapture) // D6：全空态引导
            state.localPills.isNotEmpty() -> Column {
                // 待办按胶囊合并（Q13/Q14）：最多 5 个胶囊；多待办胶囊收起只露首条 pending，
                // 点标题行展开该胶囊全部待办（completed 置底只读）。勾掉/撤销仍按行粒度（W1/W2）。
                state.groups().forEach { (capsuleId, pending) ->
                    val capsule = state.capsuleFor(capsuleId) ?: return@forEach
                    TodoCard(
                        capsule = capsule,
                        pending = pending,
                        completed = state.completedFor(capsuleId),
                        progress = state.progressFor(capsuleId),
                        state = state,
                        expanded = state.isExpanded(capsuleId),
                        onToggleLine = { pill ->
                            // 落库即真（W1）：UI 立即进目标态；仓库在同一事务里改写正文标记并同步行
                            // （25 号 X3/X4：按「胶囊 + 序号 + 点击时的文本」寻址），写失败则回退乐观态（S22）。
                            val done = state.toggleLine(pill)
                            onTodoToggle(pill.capsuleId, pill.ordinal, pill.text, done) {
                                state.writeFailed(pill, applied = done)
                            }
                        },
                        onExpand = { state.toggleExpand(capsuleId) },
                        onOpen = { onTodoOpen(capsuleId) },
                        onPlay = { onTodoPlay(capsuleId) },
                        onLeftLine = { id -> state.lineLeft(id) },
                    )
                }
            }
        }

        // SNACK「已勾掉 · 撤销」（§3.4/§5.2）：撤销窗内有效。
        AnimatedVisibility(
            visible = state.snackPill != null,
            enter = fadeIn(tween(120)) + slideInVertically(tween(180)) { it / 2 },
            exit = fadeOut(tween(120)),
        ) {
            UndoSnack(
                pill = state.snackPill,
                onUndo = { state.snackPill?.let { undoPill(it) } },
            )
        }
    }

    // 撤销窗计时：勾掉起 5s，超时触发坍缩离场（§10.1）。
    state.doneIds.keys.forEach { id ->
        LaunchedEffect(id) {
            delay(UNDO_WINDOW_MS)
            state.markLeaving(id)
        }
    }
}

@Composable
private fun UndoSnack(pill: TodoPillUi?, onUndo: () -> Unit) {
    if (pill == null) return
    Row(
        modifier = Modifier
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(SidebarVisualTokens.toolRailFill()))
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.sidebar_todo_done, pill.text),
            fontSize = 12.sp,
            color = Color(0xFFEDEDF0),
            maxLines = 1,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.sidebar_todo_undo),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF7FB0FF),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onUndo)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/**
 * 胶囊壳（待办 / 最近共用，2026-11-28 用户定案「同高同形」）：宽 94%、最小高
 * [SidebarGeometry.CAPSULE_HEIGHT_DP]；单行（[compact]）999dp 全圆角，与另一区单行胶囊同形，
 * 多行 / 展开过渡到 [CAPSULE_CORNER_RADIUS_DP]（沿用单行胶囊的端帽曲率）。内容垂直居中、
 * 无上下 padding——行高下限由壳保证，字号放大时两区同步增高、始终同高。两区只差底色与内容。
 *
 * @param decoration 底色之上的叠层（待办的顶部微光泽 / 最近的 flash 白闪），落在裁剪内。
 * @param cardClickable 整卡点击是否触发展开；待办卡的标题行自己处理（行级 ○ 不误触），最近卡保持整卡点击。
 */
@Composable
private fun CapsulePill(
    compact: Boolean,
    color: Color,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    decoration: Modifier = Modifier,
    cardClickable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val radius by animateDpAsState(
        targetValue = if (compact) 999.dp else CAPSULE_CORNER_RADIUS_DP.dp,
        animationSpec = tween(240, easing = LinearOutSlowInEasing),
        label = "capsuleRadius",
    )
    Column(
        modifier = modifier
            .padding(bottom = 9.dp)
            .animateContentSize(animationSpec = tween(240, easing = LinearOutSlowInEasing))
            .fillMaxWidth(0.94f)
            .heightIn(min = SidebarGeometry.CAPSULE_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(radius))
            .background(color)
            .then(decoration)
            .then(
                if (cardClickable) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onExpand,
                    )
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

/**
 * 待办胶囊（Q13/Q14）：与最近胶囊共壳（[CapsulePill]）。
 *
 * - 单行胶囊：一条 pending 行，无计数 chip/⌄；点标题行展开日期/动作（Q7）。
 * - 多待办胶囊：收起只露首条 pending + ✓N/M + ⌄；点标题行展开该胶囊全部待办，
 *   未完成在前、已完成置底划线只读（Q14）；行级 ○ 只勾选，不改变展开态。
 * - 整卡离场：本地 pending 全部进入 leaving → 卡整体淡出（行级勾掉仅淡出该行）。
 */
@Composable
private fun TodoCard(
    capsule: TodoCapsuleUi,
    pending: List<TodoPillUi>,
    completed: List<TodoPillUi>,
    progress: Pair<Int, Int>?,
    state: TodoSectionState,
    expanded: Boolean,
    onToggleLine: (TodoPillUi) -> Unit,
    onExpand: () -> Unit,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onLeftLine: (Long) -> Unit,
) {
    val primary = pending.firstOrNull() ?: return
    val type = primary.type.ifBlank { capsule.type }
    val solid = Color(SidebarPalette.solidArgb(type))
    val ink = Color(SidebarPalette.inkArgb(type))
    // 整卡离场：所有本地 pending 行都进 leaving → 卡整体淡出（completed 只读行不参与判定）。
    val allLeaving = pending.all { state.isLeaving(it.id) }
    val cardAlpha by animateFloatAsState(
        targetValue = if (allLeaving) 0f else 1f,
        animationSpec = tween(LEAVING_MS),
        label = "todoCardAlpha",
    )
    val totalLines = progress?.second ?: (pending.size + completed.size)
    val isMulti = totalLines > 1
    val capsuleProgress = progress ?: (completed.size to totalLines).takeIf { it.second > 0 }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(240, easing = LinearOutSlowInEasing),
        label = "todoChevronRotation",
    )
    val collapseDesc = stringResource(R.string.sidebar_todo_collapse)
    val expandDesc = stringResource(R.string.sidebar_tool_expand)

    CapsulePill(
        compact = !expanded,
        color = solid,
        onExpand = onExpand,
        cardClickable = false,
        modifier = Modifier.graphicsLayer { alpha = cardAlpha },
        contentPadding = PaddingValues(start = 4.dp, end = 12.dp),
        decoration = Modifier.background(
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.16f),
                0.46f to Color.Transparent,
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY * 0.5f),
            ),
        ),
    ) {
        // 标题行（收起态唯一可见行 / 展开态首行）：○ 只勾选，点空白/chip/⌄ 展开收起。
        key(primary.id) {
            TodoLine(
                pill = primary,
                done = state.isDone(primary.id),
                leaving = state.isLeaving(primary.id),
                expanded = expanded,
                ink = ink,
                solid = solid,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onExpand,
                ),
                trailing = if (isMulti) {
                    {
                        capsuleProgress?.let { p ->
                            TodoCountChip(progress = p, ink = ink)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = if (expanded) collapseDesc else expandDesc,
                            tint = ink,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(chevronRotation),
                        )
                    }
                } else {
                    {}
                },
                onToggle = { onToggleLine(primary) },
                onLeft = { onLeftLine(primary.id) },
            )
        }

        // 展开：其余 pending（撤销窗内的行保留）+ completed 置底只读 + 日期/动作。
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(120)),
        ) {
            Column {
                pending.drop(1).forEach { pill ->
                    key(pill.id) {
                        TodoLine(
                            pill = pill,
                            done = state.isDone(pill.id),
                            leaving = state.isLeaving(pill.id),
                            expanded = true,
                            ink = ink,
                            solid = solid,
                            onToggle = { onToggleLine(pill) },
                            onLeft = { onLeftLine(pill.id) },
                        )
                    }
                }
                completed.forEach { pill ->
                    key("done-${pill.id}") {
                        TodoLine(
                            pill = pill,
                            done = true,
                            leaving = false,
                            expanded = true,
                            ink = ink,
                            solid = solid,
                            readOnly = true,
                            onToggle = {},
                            onLeft = {},
                        )
                    }
                }

                // 展开卡（Q7/Q14）：日期头只留日期（进度由胶囊 chip 承载）+ 打开/播放/收起。
                Column(modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = dateHeader(System.currentTimeMillis()),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink.copy(alpha = 0.78f),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    // 仅顶部分隔线（设计稿 border-top）。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(ink.copy(alpha = 0.28f)),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        PillAction(stringResource(R.string.sidebar_todo_open), ink, onClick = onOpen)
                        if (pending.any { it.voice } || completed.any { it.voice }) {
                            PillAction(stringResource(R.string.sidebar_todo_play), ink, onClick = onPlay)
                        }
                        PillAction(stringResource(R.string.sidebar_todo_collapse), ink, onClick = onExpand)
                    }
                }
            }
        }
    }
}

/**
 * 多待办胶囊的计数 chip（Q14）：✓ N/M，N=该胶囊已完成行、M=全部任务行。
 * 只用 progress 的胶囊级值，不数可见行（completed 可能被安全上限截断 / 在撤销窗里）。
 */
@Composable
private fun TodoCountChip(progress: Pair<Int, Int>, ink: Color) {
    val desc = stringResource(R.string.sidebar_a11y_capsule_progress, progress.first, progress.second)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(ink.copy(alpha = 0.16f))
            .semantics { contentDescription = desc }
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Check,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(10.dp),
        )
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = "${progress.first}/${progress.second}",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = ink,
        )
    }
}

/**
 * 待办胶囊内单行：○ 勾选框（36dp 命中）+ 单行省略文本；展开态文本可换行。
 *
 * @param readOnly 已完成行（feed completed）只读：不挂勾选点击，a11y 读「已完成」。
 * @param modifier 行级修饰（标题行用 clickable 触发展开/收起；○ 自己消费点击）。
 * @param trailing 标题行尾槽（✓N/M + ⌄）。
 */
@Composable
private fun TodoLine(
    pill: TodoPillUi,
    done: Boolean,
    leaving: Boolean,
    expanded: Boolean,
    ink: Color,
    solid: Color,
    readOnly: Boolean = false,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
    onToggle: () -> Unit,
    onLeft: () -> Unit,
) {
    LaunchedEffect(leaving) {
        if (leaving) {
            delay(LEAVING_MS.toLong())
            onLeft()
        }
    }
    // 勾掉：划线 + 行透明 .55（W4）；leaving：淡出后移除（W4 坍缩简化为行内淡出）。
    val lineAlpha by animateFloatAsState(
        targetValue = if (leaving) 0f else if (done) 0.55f else 1f,
        animationSpec = tween(240, easing = LinearOutSlowInEasing),
        label = "todoLineAlpha",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = lineAlpha }
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleCheckbox(
            done = done,
            solid = solid,
            content = pill.text,
            readOnly = readOnly,
            onToggle = onToggle,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = pill.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 18.sp,
            color = ink,
            maxLines = if (expanded) 5 else 1,
            overflow = TextOverflow.Ellipsis,
            textDecoration = if (done) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f),
        )
        if (pill.voice && !expanded) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(
                        if (pill.type == "YELLOW") Color(0xFF4A3B00).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.24f),
                        RoundedCornerShape(999.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        trailing()
    }
}

/**
 * 圆圈○ 勾选框（Q4 换壳）：16dp 白描边 2dp；勾后白底圆 + 实色勾，药丸整体划线 + 透明 .55
 * （透明度在 TodoLine 承担）。completed 只读行不挂点击。
 */
@Composable
private fun CircleCheckbox(
    done: Boolean,
    solid: Color,
    content: String,
    readOnly: Boolean = false,
    onToggle: () -> Unit,
) {
    val desc = stringResource(
        if (readOnly) R.string.sidebar_todo_done_a11y else R.string.sidebar_todo_toggle_done,
        content,
    )
    Box(
        modifier = Modifier
            .size(SidebarGeometry.CAPSULE_HEIGHT_DP.dp)
            .then(
                if (readOnly) {
                    Modifier
                } else {
                    Modifier.clickable(onClick = onToggle)
                },
            )
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(if (done) Color.White else Color.Transparent)
                .border(width = 2.dp, color = Color.White, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = solid,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
}

@Composable
private fun PillAction(label: String, ink: Color, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = ink,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

// ── 区块 3b · 最近区（Q5/Q6/Q7：区头 chip + 胶囊 feed + 展开卡）─────────────────

@Composable
private fun RecentSection(
    items: List<RecentCapsuleUi>?,
    flashCapsuleId: String?,
    feedEmpty: Boolean,
    onInbox: () -> Unit,
    onTrash: () -> Unit,
    onOpenAll: () -> Unit,
    onOpen: (capsuleId: String) -> Unit,
    onCopy: (capsuleId: String) -> Unit,
    onDelete: (capsuleId: String) -> Unit,
    onPlay: (capsuleId: String) -> Unit,
) {
    // 首次 emission 前不渲染（加载态由待办区骨架表达）；空且待办空 → 不重复引导（D6）。
    if (items == null) return
    if (items.isEmpty() && feedEmpty) return

    var expandedId by remember { mutableStateOf<String?>(null) }
    var flashId by remember { mutableStateOf<String?>(null) }

    // 剪贴板新药丸弹入高亮（Q9/Q12）：1.2s 后自动复位。
    LaunchedEffect(flashCapsuleId) {
        if (flashCapsuleId != null) {
            flashId = flashCapsuleId
            delay(FLASH_HIGHLIGHT_MS)
            flashId = null
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 区头 chip（Q5）：最近 + 中转站/回收站收进区头图标钮（22 号 §6.8.1 可降级角标）——
        // 灰白不透明底 + 黑字/黑线条（2026-11-28 用户定案）。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionChip(text = stringResource(R.string.sidebar_section_recent))
            Spacer(modifier = Modifier.weight(1f))
            SectionIconButton(
                icon = Icons.Outlined.Inbox,
                desc = stringResource(R.string.sidebar_app_inbox),
                onClick = onInbox,
            )
            Spacer(modifier = Modifier.width(6.dp))
            SectionIconButton(
                icon = Icons.Outlined.Delete,
                desc = stringResource(R.string.sidebar_app_trash),
                onClick = onTrash,
            )
            Spacer(modifier = Modifier.width(6.dp))
            SectionChip(
                text = stringResource(R.string.sidebar_todos_all) + " ›",
                onClick = onOpenAll,
            )
        }

        items.forEach { item ->
            RecentPillRow(
                item = item,
                expanded = expandedId == item.capsuleId,
                flashing = flashId == item.capsuleId,
                onExpand = { expandedId = if (expandedId == item.capsuleId) null else item.capsuleId },
                onOpen = { onOpen(item.capsuleId) },
                onCopy = { onCopy(item.capsuleId) },
                onDelete = { onDelete(item.capsuleId) },
                onPlay = { onPlay(item.capsuleId) },
            )
        }
    }
}

/** 区头 chip：灰白不透明底 + 黑字（2026-11-28 用户定案）；提示 chip 与「全部 ›」钮共用，[onClick] 为空即纯提示。 */
@Composable
private fun SectionChip(text: String, onClick: (() -> Unit)? = null) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = Color(SidebarVisualTokens.CHIP_INK),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(SidebarVisualTokens.CHIP_FILL))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** 区头图标钮（Q5）：32dp 灰白不透明圆 + 18dp 黑线条图标。 */
@Composable
private fun SectionIconButton(
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color(SidebarVisualTokens.CHIP_FILL))
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(SidebarVisualTokens.CHIP_INK),
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 最近胶囊（Q6）：与待办胶囊共壳同高同形；深玻璃底 + 小圆点 + 单行省略 + 相对时间片；语音胶囊右缘 ▶。 */
@Composable
private fun RecentPillRow(
    item: RecentCapsuleUi,
    expanded: Boolean,
    flashing: Boolean,
    onExpand: () -> Unit,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onPlay: () -> Unit,
) {
    val dotColor = Color(SidebarPalette.solidArgb(item.type))
    // flash 弹入高亮（1.2s）：白闪渐隐。
    val flashAlpha by animateFloatAsState(
        targetValue = if (flashing) 1f else 0f,
        animationSpec = tween(if (flashing) 80 else FLASH_HIGHLIGHT_MS.toInt()),
        label = "flashAlpha",
    )

    CapsulePill(
        compact = !expanded,
        color = Color(SidebarVisualTokens.toolRailFill()),
        onExpand = onExpand,
        decoration = Modifier.background(Color.White.copy(alpha = 0.22f * flashAlpha)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = item.preview,
                fontSize = 13.sp,
                color = Color(0xFFEDEDF0),
                maxLines = if (expanded) 6 else 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f),
            )
            if (item.voice && !expanded) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f))
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = stringResource(R.string.sidebar_todo_play),
                        tint = Color(0xFFEDEDF0),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = item.timeLabel,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.55f),
            )
        }

        // 展开卡（Q7）：日期头 + 全文 + 打开/复制全文/删除。
        AnimatedVisibility(visible = expanded, enter = fadeIn(tween(240)), exit = fadeOut(tween(120))) {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = dateHeader(item.updatedAt),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.78f),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.voice) {
                        PillAction(
                            label = stringResource(R.string.sidebar_todo_play),
                            ink = Color(0xFFEDEDF0),
                            onClick = onPlay,
                        )
                    }
                    PillAction(stringResource(R.string.sidebar_todo_open), Color(0xFFEDEDF0), onClick = onOpen)
                    PillAction(stringResource(R.string.sidebar_recent_copy), Color(0xFFEDEDF0), onClick = onCopy)
                    PillAction(stringResource(R.string.sidebar_recent_delete), Color(0xFFFF8A80), onClick = onDelete)
                }
            }
        }
    }
}

@Composable
private fun SkeletonPills() {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        repeat(3) { i ->
            Box(
                modifier = Modifier
                    .padding(bottom = 9.dp)
                    .fillMaxWidth(0.94f)
                    .height(SidebarGeometry.CAPSULE_HEIGHT_DP.dp)
                    .alpha(0.35f - i * 0.08f)
                    .background(Color(SidebarVisualTokens.toolRailFill()), RoundedCornerShape(999.dp)),
            )
        }
    }
}

@Composable
private fun EmptyFeed(onCapture: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 空态插画：三枚堆叠的迷你实色胶囊（品牌母题，v3 §8.1 沿用，样式对齐浮空形态）。
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(modifier = Modifier.size(width = 14.dp, height = 26.dp).background(Color(0xFFC8770A), RoundedCornerShape(999.dp)))
            Box(modifier = Modifier.size(width = 14.dp, height = 34.dp).background(Color(0xFF2168E8), RoundedCornerShape(999.dp)))
            Box(modifier = Modifier.size(width = 14.dp, height = 26.dp).background(Color(0xFF1E8E3E), RoundedCornerShape(999.dp)))
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.sidebar_empty_title),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.88f),
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = stringResource(R.string.sidebar_empty_hint),
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.6f),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(SidebarVisualTokens.WRITE_BUTTON))
                .clickable(onClick = onCapture)
                .padding(horizontal = 24.dp, vertical = 10.dp),
        ) {
            Text(
                text = stringResource(R.string.sidebar_capture_write),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

// ── 共用 ────────────────────────────────────────────────────────────────────────

/** 日期头（Q7）：M月d日。 */
private fun dateHeader(epochMs: Long): String =
    SimpleDateFormat("M月d日", Locale.CHINA).format(Date(epochMs))

private fun brandColor(brand: SidebarToolBrand): Color = when (brand) {
    SidebarToolBrand.WECHAT -> Color(SidebarVisualTokens.WECHAT)
    SidebarToolBrand.ALIPAY -> Color(SidebarVisualTokens.ALIPAY)
    SidebarToolBrand.NEUTRAL -> Color(SidebarVisualTokens.toolRailFill())
}

private fun iconFor(action: ExternalActions): ImageVector = when (action) {
    ExternalActions.WECHAT_SCAN,
    ExternalActions.ALIPAY_SCAN,
    -> Icons.Outlined.Search

    ExternalActions.WECHAT_PAYCODE,
    ExternalActions.ALIPAY_PAYCODE,
    -> Icons.Outlined.Payment
}
