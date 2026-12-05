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
import androidx.compose.foundation.Image
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Payment
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.minddump.core.data.media.MediaCaptionJson
import com.minddump.core.domain.CapsuleMediaItem
import com.minddump.core.external.ExternalActions
import com.minddump.service.R
import android.graphics.BitmapFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
 * 全屏查看层的大图解码上限（px）：1080p 级屏幕全屏 fit 需要 ≥2400 才不糊；
 * inSampleSize 按 2 的幂降采样，内存峰值 ≈ 一张 1080×2400 ARGB（≈10MB），查看层独占时可接受。
 */
private const val VIEWER_THUMBNAIL_MAX_DIM = 2400

/**
 * 收起态下展开内容的高度上限（px）：一个很大的有限值，只为满足 `verticalScroll` 不接受无限高。
 * 必须是有限值且不超过 Compose `Constraints` 的可表示上限（约 26 万 px，超出会直接抛异常）。
 */
private const val COLLAPSED_BODY_MAX_PX = 1 shl 16

/** 模糊兜底 scrim 的淡入淡出时长（ms）：只在可用性翻转这一段有动画，静态时零每帧开销。 */
private const val BACKDROP_SCRIM_FADE_MS = 200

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
    /** 宿主背景模糊是否真挂上（24 号 D-18）：false = 系统不可用（省电/移除动画/API<31），捕获层画 scrim 兜底。 */
    backdropBlurActive: Boolean,
    /** 活跃胶囊全量媒体 map（27 号 Q19/Q21：图片标 / 图注 / 查看层单一数据源）。 */
    activeMedia: Map<String, List<CapsuleMediaItem>>,
    /** 截图确认卡（Q20）：✂ 落库后的 Confirming 态；null = 无卡。 */
    confirmCard: ScreenshotConfirmState.State.Confirming?,
    /** 确认卡缩略图兜底（截图刚落库、媒体流未回流时的本地图 uri）。 */
    confirmShotUri: String?,
    /** 图片查看层（Q18）：null = 关闭。 */
    viewerState: SidebarViewerState?,
    onToolClick: (SidebarToolUi) -> Unit,
    onCapture: () -> Unit,
    onClipboardCapture: () -> Unit,
    /** ✂ 一键截图（Q20）；onToggleCollapse 改由 ✂ 长按承接（Q10 修订，23 号把手冻结）。 */
    onScreenshotCapture: () -> Unit,
    onToggleCollapse: () -> Unit,
    /** 展开卡长按复制 = 截图存进该胶囊（Q16）。 */
    onScreenshotAttach: (capsuleId: String) -> Unit,
    /** 图注保存（Q19）：✓/回车，≤50 字。 */
    onSaveCaption: (capsuleId: String, mediaId: Long, text: String) -> Unit,
    /** 确认卡收起（卡头点击 / ✓ 保存后）。 */
    onConfirmCollapse: () -> Unit,
    /** 图注输入行聚焦/失焦（Q19：面板窗口聚焦切换，IME 弹出）。 */
    onCaptionFocus: (Boolean) -> Unit,
    onOpenViewer: (capsuleId: String) -> Unit,
    onCloseViewer: () -> Unit,
    onViewerPage: (delta: Int) -> Unit,
    onDeleteMedia: (mediaId: Long) -> Unit,
    onCollapseSettled: () -> Unit,
    onOpenSettings: () -> Unit,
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
    /** 外滑关门（向贴边一侧，与开门内滑对称）：意图锁定。 */
    onDismissStart: () -> Unit,
    /** 外滑进行中：dxPx 为相对按下点的累计外滑位移（面板跟手滑出）。 */
    onDismissProgress: (dxPx: Float) -> Unit,
    /** 外滑松手：committed=true 关门回「待触发」，false 回弹复开。 */
    onDismissEnd: (committed: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val panelWidthDp = with(density) { panelWidthPx.toDp() }
    val railWidthDp = with(density) { railWidthPx.toDp() }
    val closeLabel = stringResource(R.string.sidebar_close)
    // 功能条贴把手侧：收起态（只剩功能条）与展开态的右缘/左缘一致，窗口收缩时不错位。
    val railSide: Alignment.Horizontal = if (side == SidebarSide.RIGHT) Alignment.End else Alignment.Start
    // 外滑关门只在展开态吃手势：收起（功能条态）/ 查看层打开时不响应。
    val dismissEnabled = !collapsed && !windowCollapsed && viewerState == null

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

        // 外滑关门挂在根层全屏静态节点：任何触摸路径（空白捕获层 / 面板内容）都包含根层，
        // 跟手位移在恒定坐标系里测量。不能挂在会随 reveal 平移的内容层上——graphicsLayer
        // 平移会同步改写指针本地坐标，「位移 → reveal → 平移 → 坐标反向」形成一帧滞后的
        // 正反馈（增益 = 面板宽/跟手跨度 ≈1.8 > 1，离散发散），实测表现为右滑时面板抽动。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .panelSwipeToDismiss(
                    side = side,
                    panelWidthPx = panelWidthPx,
                    densityPx = density.density,
                    enabled = dismissEnabled,
                    onStart = onDismissStart,
                    onProgress = onDismissProgress,
                    onEnd = onDismissEnd,
                ),
        ) {
            // ── 透明捕获层（Q11）：不压暗，点击空白/返回关闭；收起态不渲染（胶囊外触摸归宿主） ──
            //
            // 模糊兜底 scrim（24 号 D-18，2026-11-29 定案）：系统跨窗口模糊不可用（省电模式 /
            // 移除动画 / API<31）时 backdropBlurActive=false，捕获层改画压暗 scrim（v3 退役
            // token 回收）保可读性；翻转走 200ms alpha 过渡，静态时零每帧开销。
            val scrimAlpha by animateFloatAsState(
                targetValue = if (backdropBlurActive) 0f else 1f,
                animationSpec = tween(BACKDROP_SCRIM_FADE_MS, easing = LinearOutSlowInEasing),
                label = "backdropScrim",
            )
            if (!collapsed) {
                val scrim = Color(SidebarVisualTokens.scrim())
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = revealFraction().coerceIn(0f, 1f) }
                        .background(
                            if (scrimAlpha > 0f) scrim.copy(alpha = scrim.alpha * scrimAlpha)
                            else Color(SidebarVisualTokens.captureLayer()),
                        )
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
                            modifier = Modifier.align(railSide),
                            onCapture = onCapture,
                            onClipboardCapture = onClipboardCapture,
                            onScreenshotCapture = onScreenshotCapture,
                            onToggleCollapse = onToggleCollapse,
                            onOpenSettings = onOpenSettings,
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
                                        activeMedia = activeMedia,
                                        onCapture = onCapture,
                                        onTodoToggle = onTodoToggle,
                                        onTodoOpen = onTodoOpen,
                                        onTodoPlay = onTodoPlay,
                                        onOpenAll = onTodoOpenAll,
                                        onSaveCaption = onSaveCaption,
                                        onCaptionFocus = onCaptionFocus,
                                        onScreenshotAttach = onScreenshotAttach,
                                        onOpenViewer = onOpenViewer,
                                    )
                                    RecentSection(
                                        items = recentState,
                                        flashCapsuleId = flashCapsuleId,
                                        feedEmpty = feedState != null && feedState.capsules.isEmpty(),
                                        activeMedia = activeMedia,
                                        confirmCard = confirmCard,
                                        confirmShotUri = confirmShotUri,
                                        onInbox = onInbox,
                                        onTrash = onTrash,
                                        onOpenAll = onRecentOpenAll,
                                        onOpen = onRecentOpen,
                                        onCopy = onRecentCopy,
                                        onDelete = onRecentDelete,
                                        onPlay = onRecentPlay,
                                        onScreenshotAttach = onScreenshotAttach,
                                        onSaveCaption = onSaveCaption,
                                        onConfirmCollapse = onConfirmCollapse,
                                        onCaptionFocus = onCaptionFocus,
                                        onOpenViewer = onOpenViewer,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── 图片查看层（Q18）：全屏遮罩浮层，盖过面板一切内容（2026-11-29 全屏改版对齐主页查看器） ──
            viewerState?.let { viewer ->
                ViewerOverlay(
                    state = viewer,
                    topInsetPx = topInsetPx,
                    bottomInsetPx = bottomInsetPx,
                    onPrev = { onViewerPage(-1) },
                    onNext = { onViewerPage(1) },
                    onDeleteMedia = onDeleteMedia,
                    onClose = onCloseViewer,
                )
            }
        }
    }
}

/**
 * 面板外滑关闭手势（v4 增补）：向贴边一侧横向主导滑 ≥6dp 锁定意图 → [onStart]；
 * 之后每次 MOVE 上报累计外滑位移并消费（[onProgress]，面板跟手滑出）；松手位移 ≥40dp
 * 或速度 ≥0.8dp/ms → [onEnd](true) 关门回「待触发」，否则 [onEnd](false) 回弹复开。
 * 阈值分类由 [PanelDismissTracker] 承载（复用把手开门的 [SidebarGestureTracker]）。
 * 只能挂在**静态节点**（根层全屏 Box）上：graphicsLayer 平移会改写指针本地坐标，
 * 挂在随 reveal 平移的节点上会形成正反馈振荡（见根层挂载点注释）。
 * 锁定前不消费任何事件，且子级已消耗的手势让路（纵向滚动 / 文本框拖光标 / 点击的 up
 * 都在 Main pass 先于本修饰符处理）：轻点与滚动不受影响；锁定后消费位移，滚动不再抢手势。
 */
private fun Modifier.panelSwipeToDismiss(
    side: SidebarSide,
    panelWidthPx: Int,
    densityPx: Float,
    enabled: Boolean,
    onStart: () -> Unit,
    onProgress: (dxPx: Float) -> Unit,
    onEnd: (committed: Boolean) -> Unit,
): Modifier = pointerInput(side, panelWidthPx, densityPx, enabled) {
    if (!enabled) return@pointerInput
    val tracker = PanelDismissTracker(density = densityPx, side = side)
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        tracker.onDown(down.position.x, down.position.y, down.uptimeMillis)
        var locked = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                if (!locked && event.changes.any { it.isConsumed }) {
                    // 子级手势先赢：让路，静默等本次触摸结束（不动 tracker，不回调）。
                    if (event.changes.none { it.pressed }) break
                    continue
                }
                val primary = event.changes.firstOrNull { it.id == down.id }
                if (primary != null) {
                    when (val result = tracker.onMove(primary.position.x, primary.position.y)) {
                        SidebarGestureResult.SwipeStart -> {
                            locked = true
                            onStart()
                            event.changes.forEach { it.consume() }
                        }

                        is SidebarGestureResult.SwipeMove -> {
                            onProgress(result.dxPx)
                            event.changes.forEach { it.consume() }
                        }

                        else -> Unit
                    }
                }
                if (event.changes.none { it.pressed }) {
                    // 松手收尾：只有锁定过的手势才产生提交/回弹（未锁定的轻点静默结束）。
                    if (locked) {
                        val last = primary ?: event.changes.lastOrNull()
                        when (
                            tracker.onUp(
                                x = last?.position?.x ?: down.position.x,
                                y = last?.position?.y ?: down.position.y,
                                timeMs = last?.uptimeMillis ?: down.uptimeMillis,
                            )
                        ) {
                            SidebarGestureResult.SwipeCommit -> onEnd(true)
                            SidebarGestureResult.SwipeCancel -> onEnd(false)
                            else -> Unit
                        }
                    }
                    break
                }
            }
        } catch (e: CancellationException) {
            // 手势流被外部打断（如手势中途状态翻转）：按取消回弹，别把面板留在半程。
            if (tracker.onCancel() == SidebarGestureResult.SwipeCancel) onEnd(false)
            throw e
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
    modifier: Modifier = Modifier,
    onCapture: () -> Unit,
    onClipboardCapture: () -> Unit,
    onScreenshotCapture: () -> Unit,
    onToggleCollapse: () -> Unit,
    onOpenSettings: () -> Unit,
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

        val screenshotDesc = stringResource(R.string.sidebar_a11y_tool_screenshot)
        // ✂ 一键截图（Q20 修订取代 ⌃⌄）：点击 = 截屏落新随手记；长按 = 展开/收起切换
        // （Q10 修订：23 号把手冻结「轻点不触发」，收起入口移到 ✂ 长按）。
        ToolButton(
            onClick = onScreenshotCapture,
            contentDescription = screenshotDesc,
            onLongClick = onToggleCollapse,
        ) {
            Icon(
                imageVector = Icons.Outlined.ContentCut,
                contentDescription = null,
                tint = railInk,
                modifier = Modifier.size(20.dp),
            )
        }

        val settingsDesc = stringResource(R.string.sidebar_a11y_tool_settings)
        // ⚙ 打开设置（2026-11-29 定案：取代原 🔖 快速输入入口；W6 剪贴板降级仍走 controller
        // 的 startQuickInputActivity，不受本钮影响）。
        ToolButton(onClick = onOpenSettings, contentDescription = settingsDesc) {
            Icon(
                imageVector = Icons.Outlined.Settings,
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

/** 圆形视觉 [TOOL_BUTTON_VISUAL_DP] + 40dp 宽命中区，高度铺满功能条胶囊（与胶囊同高，§10.3 a11y）。
 *  [onLongClick] 非 null 时走 pointerInput 手势（600ms 阈值由调用方语义承接，如 ✂ 长按收起）。 */
@Composable
private fun ToolButton(
    onClick: () -> Unit,
    contentDescription: String,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val gesture = if (onLongClick != null) {
        Modifier.pointerInput(onClick, onLongClick) {
            // 轮询式长短按（受限挂起作用域不能用 kotlinx 定时器）：
            // 达 600ms 即触发一次长按；松手时未达阈 = 短按。
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val startMs = System.currentTimeMillis()
                var longFired = false
                while (true) {
                    val event = awaitPointerEvent()
                    if (!longFired &&
                        System.currentTimeMillis() - startMs >= LongPressCopyMachine.HOLD_THRESHOLD_MS
                    ) {
                        longFired = true
                        onLongClick()
                    }
                    if (event.changes.none { it.pressed }) break
                }
                if (!longFired) onClick()
            }
        }
    } else {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        )
    }
    Box(
        modifier = Modifier
            .size(width = SidebarGeometry.TOOL_BUTTON_WIDTH_DP.dp, height = SidebarGeometry.CAPSULE_HEIGHT_DP.dp)
            .clip(CircleShape)
            .then(gesture)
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
    activeMedia: Map<String, List<CapsuleMediaItem>>,
    onCapture: () -> Unit,
    onTodoToggle: (capsuleId: String, ordinal: Int, expectedText: String, done: Boolean, onFailure: () -> Unit) -> Unit,
    onTodoOpen: (capsuleId: String) -> Unit,
    onTodoPlay: (capsuleId: String) -> Unit,
    onOpenAll: () -> Unit,
    onSaveCaption: (capsuleId: String, mediaId: Long, text: String) -> Unit,
    onCaptionFocus: (Boolean) -> Unit,
    onScreenshotAttach: (capsuleId: String) -> Unit,
    onOpenViewer: (capsuleId: String) -> Unit,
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
                        media = activeMedia[capsuleId],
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
                        onSaveCaption = { mediaId, text -> onSaveCaption(capsuleId, mediaId, text) },
                        onCaptionFocus = onCaptionFocus,
                        onScreenshotAttach = { onScreenshotAttach(capsuleId) },
                        onOpenViewer = { onOpenViewer(capsuleId) },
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
    media: List<CapsuleMediaItem>?,
    onToggleLine: (TodoPillUi) -> Unit,
    onExpand: () -> Unit,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onSaveCaption: (mediaId: Long, text: String) -> Unit,
    onCaptionFocus: (Boolean) -> Unit,
    onScreenshotAttach: () -> Unit,
    onOpenViewer: () -> Unit,
    onLeftLine: (Long) -> Unit,
) {
    val primary = pending.firstOrNull() ?: return
    val type = primary.type.ifBlank { capsule.type }
    val solid = Color(SidebarPalette.solidArgb(type))
    val ink = Color(SidebarPalette.inkArgb(type))
    // 胶囊级附件（Q22）：显示所属胶囊的 media，与最近区同源同算（activeMedia map）。
    val mediaCount = media?.size ?: 0
    // 附件行只挂最新一张（Q24）：与其余经 imgchip 进查看层（Q18）。
    val firstImage = media?.lastOrNull { it.mimeType.startsWith("image/") }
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
                // 图片标（Q23）：单行待办胶囊收起态右缘；多待办收起行不加（✓N/M 计数 chip 优先，Q21）。
                mediaCount = if (isMulti) 0 else mediaCount,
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

                // 展开卡（Q7/Q14）：日期头只留日期（进度由胶囊 chip 承载）+ 图片 chip（Q24）+ 打开/截图/收起。
                Column(modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = dateHeader(System.currentTimeMillis()),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ink.copy(alpha = 0.78f),
                        )
                        if (mediaCount > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            // 图片 chip（Q24，Q18 组件）：黄底深墨变体，其余沿用黑 18% 圆底白字。
                            MediaChip(
                                count = mediaCount,
                                onClick = onOpenViewer,
                                chipFill = if (type == "YELLOW") {
                                    Color(0xFF4A3B00).copy(alpha = 0.14f)
                                } else {
                                    Color.Black.copy(alpha = 0.18f)
                                },
                                chipInk = if (type == "YELLOW") ink else Color.White.copy(alpha = 0.9f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    // 仅顶部分隔线（设计稿 border-top）。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(ink.copy(alpha = 0.28f)),
                    )
                    // 附件行（Q24，Q19 组件复用）：缩略图 + 说明输入行；点击输入行才唤键盘。
                    if (firstImage != null) {
                        AttachCaptionRow(
                            media = firstImage,
                            onOpenViewer = onOpenViewer,
                            onSave = { text -> onSaveCaption(firstImage.id, text) },
                            onFocusChange = onCaptionFocus,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        PillAction(stringResource(R.string.sidebar_todo_open), ink, onClick = onOpen)
                        if (pending.any { it.voice } || completed.any { it.voice }) {
                            PillAction(stringResource(R.string.sidebar_todo_play), ink, onClick = onPlay)
                        }
                        // 截图补图（Q25）：显式动作钮承接（待办卡无复制钮，Q16 S8 不扩散）；
                        // TODO 模式先判后做（T6）在控制器 runScreenshotCapture 入口拒收。
                        PillAction(stringResource(R.string.sidebar_todo_shot), ink, onClick = onScreenshotAttach)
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
    /** 胶囊附件数（Q23）：单行待办胶囊收起态右缘图片 glyph；0/多待卡不渲染。 */
    mediaCount: Int = 0,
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
        // 图片标（Q23）：ink 色 85%（黄底深墨），≥2 张带 ×n；顺序 = 文本 → 图片标 → ▶；
        // 被动状态标不独立命中（点整丸展开）。
        if (mediaCount > 0 && !expanded) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = MediaPhotoIcon,
                contentDescription = stringResource(R.string.sidebar_a11y_media_mark),
                tint = ink.copy(alpha = 0.85f),
                modifier = Modifier.size(12.dp),
            )
            if (mediaCount > 1) {
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = "×$mediaCount",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ink.copy(alpha = 0.85f),
                )
            }
        }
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
    activeMedia: Map<String, List<CapsuleMediaItem>>,
    confirmCard: ScreenshotConfirmState.State.Confirming?,
    confirmShotUri: String?,
    onInbox: () -> Unit,
    onTrash: () -> Unit,
    onOpenAll: () -> Unit,
    onOpen: (capsuleId: String) -> Unit,
    onCopy: (capsuleId: String) -> Unit,
    onDelete: (capsuleId: String) -> Unit,
    onPlay: (capsuleId: String) -> Unit,
    onScreenshotAttach: (capsuleId: String) -> Unit,
    onSaveCaption: (capsuleId: String, mediaId: Long, text: String) -> Unit,
    onConfirmCollapse: () -> Unit,
    onCaptionFocus: (Boolean) -> Unit,
    onOpenViewer: (capsuleId: String) -> Unit,
) {
    // 首次 emission 前不渲染（加载态由待办区骨架表达）；空且待办空 → 不重复引导（D6）。
    if (items == null) return
    if (items.isEmpty() && feedEmpty && confirmCard == null) return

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

        // 截图确认卡（Q20）：✂ 落库后出现在最近区顶部；✓/收起 → 药丸落位。
        // media 恒传 null（27 号 §12.3）：mediaState 异步回流会让 AttachCaptionRow 的
        // remember(media?.id) key 中途变化 → 用户打字到一半输入状态被重置清空（真机实测）。
        // 确认卡阶段缩略图走 confirmShotUri（本地 shot 落盘即有），mediaId 用 confirming 自带。
        confirmCard?.let { confirming ->
            ScreenshotConfirmCard(
                confirming = confirming,
                media = null,
                fallbackUri = confirmShotUri,
                onOpenViewer = { onOpenViewer(confirming.capsuleId) },
                onSave = { text ->
                    onSaveCaption(confirming.capsuleId, confirming.mediaId, text)
                    onConfirmCollapse()
                },
                onCollapse = onConfirmCollapse,
                onCaptionFocus = onCaptionFocus,
                onOpen = { onOpen(confirming.capsuleId) },
                onDelete = {
                    onConfirmCollapse()
                    onDelete(confirming.capsuleId)
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        items.forEach { item ->
            RecentPillRow(
                item = item,
                expanded = expandedId == item.capsuleId,
                flashing = flashId == item.capsuleId,
                media = activeMedia[item.capsuleId],
                onExpand = { expandedId = if (expandedId == item.capsuleId) null else item.capsuleId },
                onOpen = { onOpen(item.capsuleId) },
                onCopy = { onCopy(item.capsuleId) },
                onDelete = { onDelete(item.capsuleId) },
                onPlay = { onPlay(item.capsuleId) },
                onScreenshotAttach = onScreenshotAttach,
                onSaveCaption = onSaveCaption,
                onCaptionFocus = onCaptionFocus,
                onOpenViewer = { onOpenViewer(item.capsuleId) },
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

/** 最近胶囊（Q6）：与待办胶囊共壳同高同形；深玻璃底 + 小圆点 + 单行省略 + 相对时间片；语音胶囊右缘 ▶。
 *  带图片附件（Q21）：单行右缘（时间片左侧）图片 glyph；展开卡日期行 imgchip + 附件行图注（Q19）。 */
@Composable
private fun RecentPillRow(
    item: RecentCapsuleUi,
    expanded: Boolean,
    flashing: Boolean,
    media: List<CapsuleMediaItem>?,
    onExpand: () -> Unit,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onPlay: () -> Unit,
    onScreenshotAttach: (capsuleId: String) -> Unit,
    onSaveCaption: (capsuleId: String, mediaId: Long, text: String) -> Unit,
    onCaptionFocus: (Boolean) -> Unit,
    onOpenViewer: () -> Unit,
) {
    val dotColor = Color(SidebarPalette.solidArgb(item.type))
    // flash 弹入高亮（1.2s）：白闪渐隐。
    val flashAlpha by animateFloatAsState(
        targetValue = if (flashing) 1f else 0f,
        animationSpec = tween(if (flashing) 80 else FLASH_HIGHLIGHT_MS.toInt()),
        label = "flashAlpha",
    )
    val haptics = LocalHapticFeedback.current
    // 长按复制 = 截图（Q16）：进度环 + 短按复制语义由 [LongPressCopyMachine] 承载。
    val ringProgress = remember { mutableFloatStateOf(0f) }
    val copyHold = remember(item.capsuleId) {
        LongPressCopyMachine(
            nowMs = { System.currentTimeMillis() },
            onLongPress = { onScreenshotAttach(item.capsuleId) },
            onShortPress = { onCopy() },
            onProgress = { ringProgress.floatValue = it },
            onPressStartHaptic = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
        )
    }
    LaunchedEffect(copyHold) {
        while (true) {
            if (copyHold.holding) copyHold.tick()
            delay(16)
        }
    }
    val firstImage = media?.lastOrNull { it.mimeType.startsWith("image/") }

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
            // 胶囊图片标（Q21）：右缘、时间片左侧；≥2 张带 ×n；被动状态标。
            if (item.mediaCount > 0 && !expanded) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = MediaPhotoIcon,
                    contentDescription = stringResource(R.string.sidebar_a11y_media_mark),
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(12.dp),
                )
                if (item.mediaCount > 1) {
                    Text(
                        text = "×${item.mediaCount}",
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.85f),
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

        // 展开卡（Q7）：日期头 + 全文 + 打开/复制全文/删除；附件行（Q19）与日期行图片 chip（Q18）。
        AnimatedVisibility(visible = expanded, enter = fadeIn(tween(240)), exit = fadeOut(tween(120))) {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = dateHeader(item.updatedAt),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                    if (item.mediaCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        MediaChip(
                            count = item.mediaCount,
                            onClick = onOpenViewer,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                if (firstImage != null) {
                    AttachCaptionRow(
                        media = firstImage,
                        onOpenViewer = onOpenViewer,
                        onSave = { text -> onSaveCaption(item.capsuleId, firstImage.id, text) },
                        onFocusChange = onCaptionFocus,
                    )
                }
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
                    HoldCopyAction(
                        label = stringResource(R.string.sidebar_recent_copy),
                        ink = Color(0xFFEDEDF0),
                        machine = copyHold,
                        holding = copyHold.holding,
                        progress = ringProgress.floatValue,
                    )
                    PillAction(stringResource(R.string.sidebar_recent_delete), Color(0xFFFF8A80), onClick = onDelete)
                }
            }
        }
    }
}

/** 图片 chip（Q18）：日期行行尾「🖼 ×n」，黑 18% 圆底白字，点击开查看层。
 *  黄底待办卡传深墨变体（Q24：rgba(74,59,0,.14) 底 + ink 字）。 */
@Composable
private fun MediaChip(
    count: Int,
    onClick: () -> Unit,
    chipFill: Color = Color.Black.copy(alpha = 0.18f),
    chipInk: Color = Color.White.copy(alpha = 0.9f),
) {
    val desc = stringResource(R.string.sidebar_a11y_media_chip, count)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(chipFill)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 2.dp)
            .semantics { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MediaPhotoIcon,
            contentDescription = null,
            tint = chipInk,
            modifier = Modifier.size(11.dp),
        )
        if (count > 1) {
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "×$count",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = chipInk,
            )
        }
    }
}

/** 药丸右缘图片 glyph（Q21）。 */
@Composable
private fun MediaMark(count: Int) {
    Icon(
        imageVector = MediaPhotoIcon,
        contentDescription = stringResource(R.string.sidebar_a11y_media_mark),
        tint = Color.White.copy(alpha = 0.85f),
        modifier = Modifier.size(12.dp),
    )
}

/** 长按进度环下的复制钮（Q16）：短按 = 复制全文；按住 600ms = 截图（进度环 0→360°）。 */
@Composable
private fun HoldCopyAction(
    label: String,
    ink: Color,
    machine: LongPressCopyMachine,
    holding: Boolean,
    progress: Float,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .drawBehind {
                if (holding && progress > 0f) {
                    val r = size.minDimension / 2f
                    drawCircle(
                        color = Color(0xFF35D0BA).copy(alpha = 0.95f),
                        radius = r,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawArc(
                        color = Color(0xFF35D0BA),
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            }
            .pointerInput(machine) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    machine.onDown()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        machine.onUp()
                    }
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink,
        )
    }
}

/** 附件行（Q19）：缩略图 40×30（点击开查看层）+ 说明输入行（≤50 字）+ ✓ 保存。
 *  输入用平台 EditText（AndroidView）：TYPE_ACCESSIBILITY_OVERLAY 窗口里 Compose
 *  BasicTextField 渲染管线不画文字（27 号真机实测，探针实证 decorationBox 子树全部失效），
 *  平台 View 有独立 IME/渲染通路。 */
@Composable
private fun AttachCaptionRow(
    media: CapsuleMediaItem?,
    fallbackUri: String? = null,
    onOpenViewer: () -> Unit,
    onSave: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit = {},
) {
    val initialCaption = remember(media?.id) { MediaCaptionJson.captionOf(media?.extensions).orEmpty() }
    val inputDesc = stringResource(R.string.sidebar_caption_hint)
    var editText by remember(media?.id) { mutableStateOf<android.widget.EditText?>(null) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 缩略图：截图低清采样 40×30；确认卡阶段 media 可能还没回流，回退本地图 uri / 渐变占位。
        val bitmap = rememberThumbnail(uri = media?.uri ?: fallbackUri, maxDim = 128)
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 30.dp)
                .clip(RoundedCornerShape(6.dp))
                .then(
                    if (bitmap != null) {
                        Modifier.background(Color.White)
                    } else {
                        Modifier.background(Brush.linearGradient(colors = listOf(Color(0xFF9AD9CF), Color(0xFF3F8F84))))
                    },
                )
                .clickable(onClick = onOpenViewer),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 40.dp, height = 30.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.Black.copy(alpha = 0.18f)),
        ) {
            // key(media.id)：附件行切到新图（Q25/T5 截图补图）时 factory 重跑重建 EditText，
            // 否则平台 View 无 update 块会残留上一张的图注文本（真机实测：新图行显示旧说明）。
            // 同 id 回流不重建——不重置正在输入的说明（27 号 §12.3 语义）。
            key(media?.id) {
                androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx ->
                    android.widget.EditText(ctx).apply {
                        hint = inputDesc
                        setHintTextColor(0x8CFFFFFF.toInt())
                        setTextColor(android.graphics.Color.WHITE)
                        textSize = 12f
                        maxLines = 1
                        isSingleLine = true
                        background = null
                        setPadding(0, 0, 0, 0)
                        setText(initialCaption)
                        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                        setOnEditorActionListener { _, action, _ ->
                            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                                val value = text.toString().trim().take(50)
                                if (value.isNotBlank()) onSave(value)
                                true
                            } else {
                                false
                            }
                        }
                        setOnFocusChangeListener { _, hasFocus -> onFocusChange(hasFocus) }
                        editText = this
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 11.dp, vertical = 8.dp),
            )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.9f))
                .clickable {
                    val value = editText?.text?.toString()?.trim()?.take(50)
                    if (!value.isNullOrBlank()) onSave(value)
                }
                .semantics { contentDescription = inputDesc },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = Color(0xFF1C1C1E),
                modifier = Modifier.size(12.dp),
            )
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
    -> Icons.Outlined.QrCodeScanner

    ExternalActions.WECHAT_PAYCODE,
    ExternalActions.ALIPAY_PAYCODE,
    -> Icons.Outlined.Payment
}

// ── 截图确认卡 / 图片查看层（27 号 Q18–Q20）────────────────────────────────────

/** 截图确认卡（Q20）：无正文区的原位展开卡变体——日期头「刚刚」+ 图片 chip + 附件行 + 打开/删除。 */
@Composable
private fun ScreenshotConfirmCard(
    confirming: ScreenshotConfirmState.State.Confirming,
    media: CapsuleMediaItem?,
    fallbackUri: String?,
    onOpenViewer: () -> Unit,
    onSave: (String) -> Unit,
    onCollapse: () -> Unit,
    onCaptionFocus: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(SidebarVisualTokens.toolRailFill()))
            .padding(horizontal = 13.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onCollapse),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.sidebar_confirm_now),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.78f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            MediaChip(count = 1, onClick = onOpenViewer)
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp),
            )
        }
        AttachCaptionRow(
            media = media,
            fallbackUri = fallbackUri,
            onOpenViewer = onOpenViewer,
            onSave = onSave,
            onFocusChange = onCaptionFocus,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillAction(stringResource(R.string.sidebar_todo_open), Color(0xFFEDEDF0), onClick = onOpen)
            PillAction(stringResource(R.string.sidebar_recent_delete), Color(0xFFFF8A80), onClick = onDelete)
        }
    }
}

/**
 * 图片查看层（Q18，2026-11-29 全屏改版）：对齐主页 PhotoSwipe 效果——
 * 近不透明黑底全屏（bgOpacity 0.96）、大图 fit 全屏适配（去掉 300dp 白卡）、
 * 单指左右滑翻页 / 下滑关闭、双击与捏合缩放（放大后可拖动平移，回弹钳制）。
 * 顶栏 = 页码 + 关闭；底栏 = 图注 + 删除单张。与主页差异保留：底部图注行
 * （图注是侧边栏截图的正文语义，查看层要能读）。
 */
@Composable
private fun ViewerOverlay(
    state: SidebarViewerState,
    topInsetPx: Int,
    bottomInsetPx: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onDeleteMedia: (mediaId: Long) -> Unit,
    onClose: () -> Unit,
) {
    val media = state.items.getOrNull(state.index)
    val caption = media?.let { MediaCaptionJson.captionOf(it.extensions) }
    val closeDesc = stringResource(R.string.sidebar_a11y_viewer_close)
    val pageDesc = stringResource(R.string.sidebar_a11y_viewer_page, state.index + 1, state.items.size)
    val density = LocalDensity.current
    val topInsetDp = with(density) { topInsetPx.toDp() }
    val bottomInsetDp = with(density) { bottomInsetPx.toDp() }

    // 开场淡入（PhotoSwipe showHide=fade）；收场由 closeViewer 直接摘除组合，可即时关闭。
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scrimAlpha by animateFloatAsState(if (shown) 1f else 0f, label = "viewerScrim")

    // 缩放/平移状态：翻页即复位（对齐 PhotoSwipe 每页独立缩放）。
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    fun resetZoom() {
        scale = 1f
        offset = Offset.Zero
    }
    LaunchedEffect(state.index, state.items.size) { resetZoom() }

    /** 放大态平移钳制：位移不超过 (scale-1)×半视口，保证图片始终覆盖可视区。 */
    fun clampZoomOffset(raw: Offset): Offset {
        val maxX = (scale - 1f) * viewport.width / 2f
        val maxY = (scale - 1f) * viewport.height / 2f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    /** 非提交手势的回弹：跟手位移弹回原位（未提交翻页/关闭）。 */
    fun snapBack() {
        offset = Offset.Zero
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = scrimAlpha }
            .background(Color(0xF5060608))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            )
            .semantics { contentDescription = closeDesc },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topInsetDp + 6.dp, bottom = bottomInsetDp + 10.dp)
                // 拦住顶/底栏空白处的点击，不落到黑底关闭上
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            // ── 顶栏：页码 + 关闭（PhotoSwipe 布局） ──────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${state.index + 1} / ${state.items.size}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.92f),
                )
                Spacer(modifier = Modifier.weight(1f))
                ViewerBarButton(Icons.Outlined.Close, closeDesc, onClose)
            }

            // ── 大图区：fit 全屏适配 + 手势（滑动翻页 / 下滑关闭 / 捏合与双击缩放） ──
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { viewport = it }
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                val bitmap = rememberThumbnail(uri = media?.uri, maxDim = VIEWER_THUMBNAIL_MAX_DIM)
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = pageDesc,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(onDoubleTap = { tap ->
                                    if (scale > 1.01f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                        val center = Offset(viewport.width / 2f, viewport.height / 2f)
                                        offset = clampZoomOffset((center - tap) * (scale - 1f))
                                    }
                                })
                            }
                            .pointerInput(state.items.size) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var panTotal = Offset.Zero
                                    var pinching = false
                                    val startScale = scale
                                    val startOffset = offset
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) break
                                        when {
                                            pressed.size >= 2 -> {
                                                pinching = true
                                                val zoomChange = event.calculateZoom()
                                                val panChange = event.calculatePan()
                                                val centroid = event.calculateCentroid()
                                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                                    val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                                    val center = Offset(viewport.width / 2f, viewport.height / 2f)
                                                    // 以捏合质心为锚：缩放差值部分补偿位移，保持指下内容不漂
                                                    offset = clampZoomOffset(
                                                        offset + (center - centroid) * (nextScale - scale) + panChange,
                                                    )
                                                    scale = nextScale
                                                }
                                            }
                                            scale <= 1.01f -> {
                                                // 未缩放：跟手拖动（翻页/下滑关闭的实时预览）
                                                val delta = pressed[0].positionChange()
                                                panTotal += delta
                                                offset = startOffset + panTotal
                                            }
                                            else -> {
                                                // 放大态单指：平移查看
                                                offset = clampZoomOffset(offset + pressed[0].positionChange())
                                            }
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                    // 手势结束裁决（仅未缩放态）：横向翻页 / 下滑关闭 / 其余回弹。
                                    // 用当前 scale 判定：双击的第二击 down 已把 scale 抬到 2.5 时不再回弹。
                                    if (scale <= 1.01f) {
                                        if (!pinching && startScale <= 1.01f) {
                                            val dx = panTotal.x
                                            val dy = panTotal.y
                                            val pageThreshold = viewport.width / 5f
                                            val closeThreshold = viewport.height / 7f
                                            when {
                                                abs(dx) >= pageThreshold && abs(dx) > abs(dy) -> {
                                                    resetZoom()
                                                    if (dx < 0f) onNext() else onPrev()
                                                }
                                                dy >= closeThreshold && abs(dy) > abs(dx) -> {
                                                    resetZoom()
                                                    onClose()
                                                }
                                                else -> snapBack()
                                            }
                                        } else {
                                            snapBack()
                                        }
                                    }
                                }
                            },
                    )
                }
            }

            // ── 底栏：图注 + 删除单张 ────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = caption.orEmpty(),
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (media != null) {
                    ViewerBarButton(
                        Icons.Outlined.Delete,
                        stringResource(R.string.sidebar_a11y_viewer_delete),
                    ) { onDeleteMedia(media.id) }
                }
            }
        }
    }
}

@Composable
private fun ViewerBarButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** 附件缩略图/大图解码（降采样，IO 线程；uri = file://…）。 */
@Composable
private fun rememberThumbnail(uri: String?, maxDim: Int): androidx.compose.ui.graphics.ImageBitmap? {
    return produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, uri) {
        value = uri?.let { u ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val path = u.removePrefix("file://")
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeFile(path, options)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }.value
}

/** 图片标/chip 共用的「照片」描边图标（material-icons-extended 无 outlined.Image，本地自绘）。 */
private val MediaPhotoIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MediaPhotoOutline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 5f)
            lineTo(20f, 5f)
            lineTo(20f, 19f)
            lineTo(4f, 19f)
            close()
            moveTo(5.5f, 16.5f)
            lineTo(9.5f, 12.5f)
            lineTo(12.5f, 15.5f)
            lineTo(15f, 13f)
            lineTo(18.5f, 16.5f)
        }
    }.build()
}
