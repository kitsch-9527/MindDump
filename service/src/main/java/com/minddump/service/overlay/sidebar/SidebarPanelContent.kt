package com.minddump.service.overlay.sidebar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Payment
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minddump.core.external.ExternalActions
import com.minddump.service.R

enum class SidebarToolBrand { WECHAT, ALIPAY, NEUTRAL }

data class SidebarToolUi(
    val action: ExternalActions,
    val label: String,
    val brand: SidebarToolBrand,
    val available: Boolean,
)

/**
 * 原生智能侧边栏面板（21 号 §3.4/§4）。
 *
 * 全屏 scrim + 浮动卡片：与把手同侧、右边距 24dp、屏幕垂直居中、宽高自适应
 * （相对位置对齐 ColorOS 原生面板实测值：宽 146dp / 边距 24dp / 不随把手 Y 移动）。
 * 卡片滑出与 scrim 透明度由外部 [revealFraction]（0..1）驱动：
 * 内滑手势期间跟手连续变化（对齐原生跟手滑出），程序化开门则由 controller 动画到 1。
 * 由 [SmartSidebarOverlayController] 放进 TYPE_ACCESSIBILITY_OVERLAY 窗口。
 */
@Composable
fun SidebarPanelContent(
    side: SidebarSide,
    panelMarginPx: Int,
    topInsetPx: Int,
    bottomInsetPx: Int,
    glassAlpha: Float,
    isDark: Boolean,
    revealFraction: Float,
    tools: List<SidebarToolUi>,
    onToolClick: (SidebarToolUi) -> Unit,
    onCapture: () -> Unit,
    onTrash: () -> Unit,
    onClose: () -> Unit,
) {
    val density = LocalDensity.current
    val panelMarginDp = with(density) { panelMarginPx.toDp() }
    // 面板无可见关闭按钮（对齐原生）；关闭走"点面板外"，scrim 语义供 TalkBack 使用。
    val closeLabel = stringResource(R.string.sidebar_close)
    val fgSecondary = Color(SidebarVisualTokens.textSecondary(isDark))
    val fgTertiary = Color(SidebarVisualTokens.textTertiary(isDark))
    val shape = RoundedCornerShape(22.dp)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth
        val screenH = constraints.maxHeight
        val metrics = SidebarScreenMetrics(
            widthPx = screenW,
            heightPx = screenH,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
        )
        val panelWidth = minOf(146.dp, (maxWidth - panelMarginDp * 2).coerceAtLeast(0.dp))
        val panelMaxHeight = (maxHeight - with(density) { (topInsetPx + bottomInsetPx).toDp() } - 32.dp)
            .coerceAtLeast(0.dp)
        var panelHeightPx by remember { mutableIntStateOf(0) }
        val panelTopPx = SidebarGeometry.panelTopPx(
            metrics = metrics,
            panelHeightPx = panelHeightPx,
            density = density.density,
        )
        val reveal = revealFraction.coerceIn(0f, 1f)
        val panelWidthPx = with(density) { panelWidth.toPx() }

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(reveal)
                    .background(Color(SidebarVisualTokens.scrim()))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose,
                    )
                    .semantics {
                        contentDescription = closeLabel
                    },
            )

            Box(
                modifier = Modifier
                    .align(
                        if (side == SidebarSide.RIGHT) Alignment.TopEnd else Alignment.TopStart,
                    )
                    .offset { IntOffset(0, panelTopPx) }
                    .graphicsLayer {
                        // 跟手滑出：fraction=0 时卡片完全在屏幕外，1 时归位。
                        translationX = panelWidthPx * (1f - reveal) *
                            (if (side == SidebarSide.RIGHT) 1f else -1f)
                        alpha = reveal
                    }
                    .padding(
                        start = if (side == SidebarSide.LEFT) panelMarginDp else 0.dp,
                        end = if (side == SidebarSide.RIGHT) panelMarginDp else 0.dp,
                    )
                    .width(panelWidth)
                    .heightIn(max = panelMaxHeight)
                    .onSizeChanged { panelHeightPx = it.height }
                    .shadow(18.dp, shape, clip = false)
                    .clip(shape)
                    .background(Color(SidebarVisualTokens.panelColor(isDark, glassAlpha)))
                    .border(1.dp, Color(SidebarVisualTokens.panelBorder(isDark)), shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                    ) {
                        SectionTitle(stringResource(R.string.sidebar_section_pay), fgTertiary)
                        ToolGrid(
                            tools = tools,
                            isDark = isDark,
                            onToolClick = onToolClick,
                        )

                        SectionTitle(stringResource(R.string.sidebar_section_apps), fgTertiary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            AppItem(
                                label = stringResource(R.string.sidebar_app_capture),
                                icon = Icons.Outlined.Edit,
                                isDark = isDark,
                                modifier = Modifier.weight(1f),
                                onClick = onCapture,
                            )
                            AppItem(
                                label = stringResource(R.string.sidebar_app_trash),
                                icon = Icons.Outlined.Delete,
                                isDark = isDark,
                                modifier = Modifier.weight(1f),
                                onClick = onTrash,
                            )
                        }
                    }
                }
        }
    }
}

@Composable
private fun SectionTitle(text: String, color: Color) {
    Text(
        text = text,
        fontSize = 10.sp,
        letterSpacing = 1.2.sp,
        color = color,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 2.dp),
    )
}

@Composable
private fun ToolGrid(
    tools: List<SidebarToolUi>,
    isDark: Boolean,
    onToolClick: (SidebarToolUi) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        tools.chunked(2).forEach { rowTools ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                rowTools.forEach { tool ->
                    ToolItem(
                        tool = tool,
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                        onClick = { onToolClick(tool) },
                    )
                }
                if (rowTools.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ToolItem(
    tool: SidebarToolUi,
    isDark: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val fgSecondary = Color(SidebarVisualTokens.textSecondary(isDark))
    val fgTertiary = Color(SidebarVisualTokens.textTertiary(isDark))
    val shape = RoundedCornerShape(14.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .alpha(if (tool.available) 1f else 0.38f),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(shape)
                .then(
                    if (tool.brand == SidebarToolBrand.NEUTRAL) {
                        Modifier
                            .border(1.dp, Color(SidebarVisualTokens.divider(isDark)), shape)
                    } else {
                        Modifier.background(brandColor(tool.brand))
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = iconFor(tool.action),
                contentDescription = null,
                tint = if (tool.brand == SidebarToolBrand.NEUTRAL) fgSecondary else Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = tool.label,
            fontSize = 10.sp,
            color = fgSecondary,
            maxLines = 1,
        )
        if (!tool.available) {
            Text(
                text = stringResource(R.string.sidebar_not_installed),
                fontSize = 9.sp,
                color = fgTertiary,
            )
        }
    }
}

@Composable
private fun AppItem(
    label: String,
    icon: ImageVector,
    isDark: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val fgSecondary = Color(SidebarVisualTokens.textSecondary(isDark))
    val shape = RoundedCornerShape(14.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(shape)
                .border(1.dp, Color(SidebarVisualTokens.divider(isDark)), shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgSecondary,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(text = label, fontSize = 10.sp, color = fgSecondary, maxLines = 1)
    }
}

private fun brandColor(brand: SidebarToolBrand): Color = when (brand) {
    SidebarToolBrand.WECHAT -> Color(SidebarVisualTokens.WECHAT)
    SidebarToolBrand.ALIPAY -> Color(SidebarVisualTokens.ALIPAY)
    SidebarToolBrand.NEUTRAL -> Color.Transparent
}

private fun iconFor(action: ExternalActions): ImageVector = when (action) {
    ExternalActions.WECHAT_SCAN,
    ExternalActions.ALIPAY_SCAN,
    -> Icons.Outlined.Search

    ExternalActions.WECHAT_PAYCODE,
    ExternalActions.ALIPAY_PAYCODE,
    -> Icons.Outlined.Payment
}
