package com.example.minddump.feature.flashnote.ui

import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import com.example.minddump.R
import com.example.minddump.core.ui.findActivityOrNull
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleTypesForFilter
import com.example.minddump.feature.capsule.ui.theme.HomeStyleAlpha
import com.example.minddump.feature.capsule.ui.theme.HomeStylePalette
import com.example.minddump.feature.capsule.ui.theme.HomeStyleTokens
import com.example.minddump.feature.capsule.ui.theme.HomeStyleTopBarContainerArgb
import com.example.minddump.feature.capsule.ui.theme.capsuleSwatchIconTint
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeFilterChipA11y
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import com.example.minddump.feature.capsule.ui.theme.capsuleTypePickerChipA11y
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColors
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeSwatchTooltipText
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashNoteListScreen(
    items: List<FlashNoteItem>,
    isAccessibilityEnabled: Boolean,
    hasOverlayPermission: Boolean,
    autostartNeedsAttention: Boolean,
    canOpenAutostartSettings: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenAutostartSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onAddNote: () -> Unit,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    typeFilter: String = CapsuleTypeValues.ALL,
    onTypeFilterChange: (String) -> Unit = {},
    showFavoritesOnly: Boolean = false,
    onShowFavoritesOnlyChange: (Boolean) -> Unit = {},
    onTogglePin: (Long) -> Unit = {},
    onToggleFavorite: (Long) -> Unit = {},
    showCapsuleManagement: Boolean = false,
    onOpenTrash: () -> Unit = {},
) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context.findActivityOrNull()
        val window = activity?.window
        if (window != null) {
            window.statusBarColor = HomeStyleTopBarContainerArgb
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = false
        }
        onDispose {
            if (window != null) {
                val nightMode =
                    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES
                window.statusBarColor = AndroidColor.TRANSPARENT
                WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = !nightMode
            }
        }
    }
    val overlayDenied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !hasOverlayPermission
    val showPermissionBanner = !isAccessibilityEnabled || overlayDenied || autostartNeedsAttention
    val listRows = remember(items) { buildGroupedListRows(items) }

    Scaffold(
        containerColor = CapsuleUiColorTokens.backgroundCanvas(),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CapsuleUiColorTokens.topBarBackground()),
            ) {
                Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CapsuleUiColorTokens.topBarHairline()),
                )
                TopAppBar(
                    title = {
                        if (showCapsuleManagement) {
                            FlashNoteListSearchBar(
                                searchQuery = searchQuery,
                                onSearchQueryChange = onSearchQueryChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 4.dp),
                            )
                        } else {
                            Box(Modifier)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                        titleContentColor = CapsuleUiColorTokens.topBarForeground(),
                        actionIconContentColor = CapsuleUiColorTokens.topBarForeground(),
                        navigationIconContentColor = CapsuleUiColorTokens.topBarForeground(),
                    ),
                    windowInsets = WindowInsets(),
                    actions = {
                        if (showCapsuleManagement) {
                            HomeTopBarIconButton(
                                onClick = onOpenTrash,
                                contentDescription = stringResource(R.string.capsule_trash_open_cd),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteSweep,
                                    contentDescription = null,
                                )
                            }
                        }
                        HomeTopBarIconButton(
                            onClick = onOpenSettings,
                            contentDescription = stringResource(R.string.home_settings_cd),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                            )
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddNote,
                containerColor = CapsuleUiColorTokens.topBarBackground(),
                contentColor = CapsuleUiColorTokens.topBarForeground(),
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 3.dp,
                    pressedElevation = 4.dp,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.home_add_note_cd),
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        ) {
            if (showPermissionBanner) {
                item {
                    HomePermissionBanner(
                        isAccessibilityEnabled = isAccessibilityEnabled,
                        overlayDenied = overlayDenied,
                        autostartNeedsAttention = autostartNeedsAttention,
                        canOpenAutostartSettings = canOpenAutostartSettings,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onOpenOverlaySettings = onOpenOverlaySettings,
                        onOpenAutostartSettings = onOpenAutostartSettings,
                    )
                }
            }
            if (showCapsuleManagement) {
                item {
                    CapsuleTypeFilterRow(
                        showFavoritesOnly = showFavoritesOnly,
                        onShowFavoritesOnlyChange = onShowFavoritesOnlyChange,
                        selected = typeFilter,
                        onSelect = onTypeFilterChange,
                    )
                }
            }
            if (items.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.capsule_list_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = CapsuleUiColorTokens.textPlaceholderMuted(),
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else {
                items(
                    items = listRows,
                    key = { row ->
                        when (row) {
                            is FlashNoteListRow.DayHeader -> "h-${row.day}"
                            is FlashNoteListRow.Note -> "n-${row.item.id}"
                        }
                    },
                ) { row ->
                    when (row) {
                        is FlashNoteListRow.DayHeader -> DayHeaderRow(day = row.day)
                        is FlashNoteListRow.Note -> SwipeableFlashNoteRow(
                            item = row.item,
                            onOpenNote = onOpenNote,
                            onDeleteNote = onDeleteNote,
                            onTogglePin = onTogglePin,
                            onToggleFavorite = onToggleFavorite,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashNoteListSearchBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val searchHint = stringResource(R.string.capsule_list_search_hint)
    val fieldShape = RoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val borderColor =
        if (isFocused) CapsuleUiColorTokens.borderFocus() else CapsuleUiColorTokens.borderSubtle()
    val textStyle = MaterialTheme.typography.bodyMedium.copy(
        color = CapsuleUiColorTokens.textPrimary(),
    )
    Box(
        modifier = modifier
            .height(40.dp)
            .fillMaxWidth()
            .clip(fieldShape)
            .border(width = 1.dp, color = borderColor, shape = fieldShape)
            .background(color = CapsuleUiColorTokens.surfaceInput(), shape = fieldShape)
            .semantics { contentDescription = searchHint },
    ) {
        BasicTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxSize(),
            singleLine = true,
            textStyle = textStyle,
            cursorBrush = SolidColor(CapsuleUiColorTokens.borderFocus()),
            keyboardOptions = KeyboardOptions.Default,
            interactionSource = interactionSource,
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = searchHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CapsuleUiColorTokens.textPlaceholderMuted(),
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

private sealed interface FlashNoteListRow {
    data class DayHeader(val day: LocalDate) : FlashNoteListRow
    data class Note(val item: FlashNoteItem) : FlashNoteListRow
}

private fun buildGroupedListRows(items: List<FlashNoteItem>): List<FlashNoteListRow> {
    if (items.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val out = ArrayList<FlashNoteListRow>()
    var lastDay: LocalDate? = null
    for (item in items) {
        val day = Instant.ofEpochMilli(item.updatedAt).atZone(zone).toLocalDate()
        if (day != lastDay) {
            out.add(FlashNoteListRow.DayHeader(day))
            lastDay = day
        }
        out.add(FlashNoteListRow.Note(item))
    }
    return out
}

@Composable
private fun DayHeaderRow(day: LocalDate) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val label = when (day) {
        today -> stringResource(R.string.capsule_list_header_today)
        today.minusDays(1) -> stringResource(R.string.capsule_list_header_yesterday)
        else -> DateTimeFormatterHolder.format(day)
    }
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = CapsuleUiColorTokens.textPrimary(),
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

private object DateTimeFormatterHolder {
    private val dayOnly = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val hm = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    private val fullDateTime = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    fun format(day: LocalDate): String = day.format(dayOnly)
    fun formatHm(zoned: ZonedDateTime): String = zoned.format(hm)
    fun formatFullDateTime(zoned: ZonedDateTime): String = zoned.format(fullDateTime)
}

/** Favorites filter swatch: same size/border as type dots; amber gold vs yellow type. */
private val HomeFavoritesFilterSwatchFill = Color(0xFFFFC107)
private val HomeFavoritesFilterSwatchIconTint = Color.White.copy(alpha = 0.92f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CapsuleTypeFilterRow(
    showFavoritesOnly: Boolean,
    onShowFavoritesOnlyChange: (Boolean) -> Unit,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val scroll = rememberScrollState()
    val favCd = stringResource(R.string.capsule_list_filter_favorites_only_a11y)
    val favTooltipLabel = stringResource(R.string.capsule_list_filter_favorites_only)
    val typeSwatchSize = 36.dp
    val typeSwatchIconSize = typeSwatchSize * 0.5f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CapsuleTypesForFilter.forEach { typeKey ->
            if (typeKey == CapsuleTypeValues.ALL) {
                val allCd = stringResource(R.string.capsule_list_filter_all_a11y)
                FilterChip(
                    selected = selected == typeKey,
                    onClick = { onSelect(typeKey) },
                    modifier = Modifier.semantics { contentDescription = allCd },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CapsuleUiColorTokens.surfaceInput(),
                        labelColor = CapsuleUiColorTokens.textPrimary(),
                        iconColor = CapsuleUiColorTokens.textSecondary(),
                        selectedContainerColor = CapsuleUiColorTokens.topBarBackground(),
                        selectedLabelColor = CapsuleUiColorTokens.topBarForeground(),
                        selectedLeadingIconColor = CapsuleUiColorTokens.topBarForeground(),
                    ),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.SelectAll,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    label = { Text(stringResource(R.string.capsule_list_filter_all)) },
                )
                key("favorites_filter") {
                    val favTooltipState = rememberTooltipState()
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                            TooltipAnchorPosition.Above,
                        ),
                        tooltip = {
                            PlainTooltip {
                                Text(
                                    text = favTooltipLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        },
                        state = favTooltipState,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(typeSwatchSize)
                                .clip(CircleShape)
                                .semantics { contentDescription = favCd }
                                .background(HomeFavoritesFilterSwatchFill)
                                .then(
                                    if (showFavoritesOnly) {
                                        Modifier.border(
                                            2.dp,
                                            HomeStyleTokens.structuralAccent,
                                            CircleShape,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { onShowFavoritesOnlyChange(!showFavoritesOnly) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (showFavoritesOnly) {
                                    Icons.Filled.Star
                                } else {
                                    Icons.Outlined.Star
                                },
                                contentDescription = null,
                                modifier = Modifier.size(typeSwatchIconSize),
                                tint = HomeFavoritesFilterSwatchIconTint,
                            )
                        }
                    }
                }
            } else {
                val chipCd = capsuleTypeFilterChipA11y(typeKey)
                val isSelected = selected == typeKey
                key(typeKey) {
                    val tooltipState = rememberTooltipState()
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                            TooltipAnchorPosition.Above,
                        ),
                        tooltip = {
                            PlainTooltip {
                                Text(
                                    text = capsuleTypeSwatchTooltipText(typeKey),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        },
                        state = tooltipState,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(typeSwatchSize)
                                .clip(CircleShape)
                                .semantics { contentDescription = chipCd }
                                .background(capsuleTypeColor(typeKey))
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            2.dp,
                                            HomeStyleTokens.structuralAccent,
                                            CircleShape,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { onSelect(typeKey) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = capsuleTypeIcon(typeKey),
                                contentDescription = null,
                                modifier = Modifier.size(typeSwatchIconSize),
                                tint = capsuleSwatchIconTint(typeKey),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomePermissionBanner(
    isAccessibilityEnabled: Boolean,
    overlayDenied: Boolean,
    autostartNeedsAttention: Boolean,
    canOpenAutostartSettings: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenAutostartSettings: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CapsuleUiColorTokens.surfacePermissionCallout()),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.home_permission_banner_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.home_permission_banner_body),
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isAccessibilityEnabled) {
                    HomePermissionActionButton(onClick = onOpenAccessibilitySettings) {
                        Text(stringResource(R.string.home_open_accessibility))
                    }
                }
                if (overlayDenied) {
                    HomePermissionActionButton(onClick = onOpenOverlaySettings) {
                        Text(stringResource(R.string.overlay_permission_open_settings))
                    }
                }
                if (autostartNeedsAttention) {
                    HomePermissionActionButton(onClick = onOpenAutostartSettings) {
                        Text(
                            stringResource(
                                if (canOpenAutostartSettings) {
                                    R.string.autostart_permission_open_settings
                                } else {
                                    R.string.autostart_permission_open_battery_settings
                                }
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopBarIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = CapsuleUiColorTokens.topBarForeground(),
            disabledContentColor = CapsuleUiColorTokens.topBarForeground()
                .copy(alpha = HomeStyleAlpha.disabledOnStrongContent),
        ),
        modifier = Modifier.semantics { this.contentDescription = contentDescription },
    ) {
        content()
    }
}

@Composable
private fun HomePermissionActionButton(
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CapsuleUiColorTokens.surfacePanel().copy(alpha = 0.84f),
            contentColor = CapsuleUiColorTokens.textPrimary(),
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = CapsuleUiColorTokens.borderFocus().copy(alpha = HomeStyleAlpha.borderOnAccent),
        ),
        content = content,
    )
}

/** Home list: swipe-reveal strip width (red underlay + delete target). */
private val FlashNoteSwipeRevealWidth = 45.dp

/** Home list: trash icon in swipe strip. */
private val FlashNoteSwipeDeleteIconSize = 19.dp

/** Matte terracotta swipe-delete underlay (home + recycle bin; drawn by [drawFlashNoteSwipeDeleteUnderlayFill]). */
private val FlashNoteSwipeDeleteUnderlay = Color(0xFFC15A52)

/** Red underlay height vs row (home swipe strip + recycle bin strip). */
private val FlashNoteSwipeDeleteUnderlayFillMaxHeightFraction = 0.5f

/** Left perforated edge depth as a fraction of strip width. */
private const val FlashNoteSwipeDeleteUnderlayNotchDepthOfWidth = 0.13f

private val FlashNoteSwipeDeleteUnderlayNotchDepthMin = 2.2.dp
private val FlashNoteSwipeDeleteUnderlayNotchDepthMax = 4.2.dp

/** Vertical spacing driving perforation tooth count along the edge. */
private val FlashNoteSwipeDeleteUnderlayNotchStep = 2.6.dp

private const val FlashNoteSwipeDeleteUnderlayNotchStepsMin = 16
private const val FlashNoteSwipeDeleteUnderlayNotchStepsMax = 44

/** Min swipe-open fraction before underlay tap targets activate. */
private const val FlashNoteSwipeOpenClickableFraction = 0.35f

/** Swipe past this fraction of reveal width to snap fully open on release. */
private const val FlashNoteSwipeOpenSnapFraction = 0.4f

/** Recycle bin row: strip for permanent delete + restore (icons compact). */
private val TrashSwipeRevealWidth = 75.dp

private val TrashSwipeActionIconSize = 19.dp

private val TrashSwipeDividerWidth = 4.dp

private val TrashSwipeActionDividerGray = Color(0xFF8A8A8A)

private fun DrawScope.drawFlashNoteSwipeDeleteUnderlayFill(color: Color) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val depth = (w * FlashNoteSwipeDeleteUnderlayNotchDepthOfWidth).coerceIn(
        FlashNoteSwipeDeleteUnderlayNotchDepthMin.toPx(),
        FlashNoteSwipeDeleteUnderlayNotchDepthMax.toPx(),
    )
    val steps = (h / FlashNoteSwipeDeleteUnderlayNotchStep.toPx()).roundToInt().coerceIn(
        FlashNoteSwipeDeleteUnderlayNotchStepsMin,
        FlashNoteSwipeDeleteUnderlayNotchStepsMax,
    )
    val path = Path().apply {
        moveTo(w, 0f)
        lineTo(depth, 0f)
        for (i in 1..steps) {
            val yt = h * i / steps
            val x = if (i % 2 == 1) 0f else depth
            lineTo(x, yt)
        }
        lineTo(w, h)
        close()
    }
    drawPath(path, color = color)
}

@Composable
private fun SwipeDeleteTrashIcon(
    contentDescription: String,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
) {
    val ink = Color.White.copy(alpha = 0.92f)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Outlined.Delete,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(iconSize)
                .drawWithContent {
                    drawContent()
                    val barW = 0.75.dp.toPx().coerceAtLeast(0.55f)
                    val gap = 3.dp.toPx()
                    val midX = size.width * 0.5f
                    val top = size.height * 0.40f
                    val h = (size.height * 0.76f - top).coerceAtLeast(1f)
                    val total = barW * 2f + gap
                    val left0 = midX - total * 0.5f
                    drawRect(
                        color = ink,
                        topLeft = Offset(left0, top),
                        size = Size(barW, h),
                    )
                    drawRect(
                        color = ink,
                        topLeft = Offset(left0 + barW + gap, top),
                        size = Size(barW, h),
                    )
                },
            tint = ink,
        )
    }
}

@Composable
private fun SwipeableFlashNoteRow(
    item: FlashNoteItem,
    onOpenNote: (Long) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onTogglePin: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
) {
    val revealWidth = FlashNoteSwipeRevealWidth
    val scope = rememberCoroutineScope()
    val offsetX = remember(item.id) { Animatable(0f) }
    val density = LocalDensity.current
    val revealPx = remember(density, revealWidth) { with(density) { revealWidth.toPx() } }
    val deleteCd = stringResource(R.string.capsule_list_swipe_delete_cd)
    val openFraction = (offsetX.value / revealPx).coerceIn(0f, 1f)
    val rowCornerShape = RoundedCornerShape(3.dp)
    val shadowPx = remember(density) { with(density) { 5.5.dp.toPx() } }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(revealWidth)
                .fillMaxHeight(FlashNoteSwipeDeleteUnderlayFillMaxHeightFraction)
                .drawBehind { drawFlashNoteSwipeDeleteUnderlayFill(FlashNoteSwipeDeleteUnderlay) }
                .clickable(
                    enabled = openFraction > FlashNoteSwipeOpenClickableFraction,
                    role = Role.Button,
                    onClick = {
                        onDeleteNote(item.id)
                        scope.launch { offsetX.snapTo(0f) }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            SwipeDeleteTrashIcon(
                contentDescription = deleteCd,
                modifier = Modifier.fillMaxSize(),
                iconSize = FlashNoteSwipeDeleteIconSize,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = offsetX.value
                    shape = rowCornerShape
                    clip = false
                    shadowElevation = shadowPx
                    ambientShadowColor = Color(0x382A1F1F)
                    spotShadowColor = Color(0x502A1F1F)
                }
                .pointerInput(revealPx) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                offsetX.snapTo(
                                    (offsetX.value + dragAmount).coerceIn(0f, revealPx),
                                )
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                val target =
                                    if (offsetX.value > revealPx * FlashNoteSwipeOpenSnapFraction) {
                                        revealPx
                                    } else {
                                        0f
                                    }
                                offsetX.animateTo(target, tween(200))
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                val target =
                                    if (offsetX.value > revealPx * FlashNoteSwipeOpenSnapFraction) {
                                        revealPx
                                    } else {
                                        0f
                                    }
                                offsetX.animateTo(target, tween(200))
                            }
                        },
                    )
                },
        ) {
            FlashNoteListRow(
                item = item,
                swipeOpenFraction = openFraction,
                onClick = { onOpenNote(item.id) },
                onTogglePin = { onTogglePin(item.id) },
                onToggleFavorite = { onToggleFavorite(item.id) },
            )
        }
    }
}

@Composable
internal fun SwipeableTrashNoteRow(
    item: FlashNoteItem,
    onPermanentDelete: () -> Unit,
    onRestore: () -> Unit,
) {
    val revealWidth = TrashSwipeRevealWidth
    val scope = rememberCoroutineScope()
    val offsetX = remember(item.id) { Animatable(0f) }
    val density = LocalDensity.current
    val revealPx = remember(density, revealWidth) { with(density) { revealWidth.toPx() } }
    val openFraction = (offsetX.value / revealPx).coerceIn(0f, 1f)
    val rowCornerShape = RoundedCornerShape(3.dp)
    val shadowPx = remember(density) { with(density) { 5.5.dp.toPx() } }
    val deleteCd = stringResource(R.string.capsule_trash_swipe_permanent_cd)
    val restoreSwipeCd = stringResource(R.string.capsule_trash_swipe_restore_cd)
    val actionInk = Color.White.copy(alpha = 0.92f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(revealWidth)
                .fillMaxHeight(FlashNoteSwipeDeleteUnderlayFillMaxHeightFraction)
                .drawBehind { drawFlashNoteSwipeDeleteUnderlayFill(FlashNoteSwipeDeleteUnderlay) },
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            enabled = openFraction > FlashNoteSwipeOpenClickableFraction,
                            role = Role.Button,
                            onClick = {
                                onRestore()
                                scope.launch { offsetX.snapTo(0f) }
                            },
                        )
                        .semantics { contentDescription = restoreSwipeCd },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(TrashSwipeActionIconSize),
                        tint = actionInk,
                    )
                }
                Box(
                    modifier = Modifier
                        .width(TrashSwipeDividerWidth)
                        .fillMaxHeight()
                        .drawBehind {
                            val x = size.width * 0.5f
                            val wantPad = 4.dp.toPx()
                            val pad = minOf(wantPad, size.height * 0.12f)
                            val y0 = pad
                            val y1 = size.height - pad
                            if (y1 <= y0) return@drawBehind
                            val dash = 2.25.dp.toPx()
                            val gap = 4.5.dp.toPx()
                            drawLine(
                                color = TrashSwipeActionDividerGray,
                                start = Offset(x, y0),
                                end = Offset(x, y1),
                                strokeWidth = 1.35.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(dash, gap),
                                    phase = 0f,
                                ),
                            )
                        },
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            enabled = openFraction > FlashNoteSwipeOpenClickableFraction,
                            role = Role.Button,
                            onClick = {
                                onPermanentDelete()
                                scope.launch { offsetX.snapTo(0f) }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    SwipeDeleteTrashIcon(
                        contentDescription = deleteCd,
                        modifier = Modifier.fillMaxSize(),
                        iconSize = TrashSwipeActionIconSize,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = offsetX.value
                    shape = rowCornerShape
                    clip = false
                    shadowElevation = shadowPx
                    ambientShadowColor = Color(0x382A1F1F)
                    spotShadowColor = Color(0x502A1F1F)
                }
                .pointerInput(revealPx) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                offsetX.snapTo(
                                    (offsetX.value + dragAmount).coerceIn(0f, revealPx),
                                )
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                val target =
                                    if (offsetX.value > revealPx * FlashNoteSwipeOpenSnapFraction) {
                                        revealPx
                                    } else {
                                        0f
                                    }
                                offsetX.animateTo(target, tween(200))
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                val target =
                                    if (offsetX.value > revealPx * FlashNoteSwipeOpenSnapFraction) {
                                        revealPx
                                    } else {
                                        0f
                                    }
                                offsetX.animateTo(target, tween(200))
                            }
                        },
                    )
                },
        ) {
            FlashNoteTrashListRow(
                item = item,
                onRestore = onRestore,
                swipeOpenFraction = openFraction,
                swipeRevealWidthForClip = revealWidth,
                showInlineRestore = false,
            )
        }
    }
}

@Composable
private fun FlashNoteListRow(
    item: FlashNoteItem,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleFavorite: () -> Unit,
    /** 0..1 swipe-open amount; paperclip shifts left in sync (row slides right to reveal delete). */
    swipeOpenFraction: Float = 0f,
    /** When non-null, shows restore instead of pin/favorite (recycle bin list). */
    trashRestore: (() -> Unit)? = null,
    /** Recycle bin rows: hide pin and favorite icons (actions are on swipe underlay). */
    hidePinAndFavorite: Boolean = false,
    /** Matches swipe reveal width so the paperclip tracks the row motion in trash vs home. */
    swipeRevealWidthForClip: Dp = FlashNoteSwipeRevealWidth,
) {
    val firstLine = remember(item.content) {
        val line = item.content.lineSequence().firstOrNull()?.trim().orEmpty()
        if (line.isNotEmpty()) line else item.content.trim()
    }
    val hasAttachment = !item.firstMediaUri.isNullOrBlank()
    val rowCorner = 3.dp
    val cardShape = RoundedCornerShape(rowCorner)
    val gutterShape = RoundedCornerShape(topStart = rowCorner, bottomStart = rowCorner)
    val leftGutterWidth = (34f * 2f / 3f).dp
    val rightColumnWidth = 122.dp
    val paperBorder = HomeStyleTokens.secondaryOnPaper.copy(alpha = 0.34f)
    val stripType = item.capsuleType ?: CapsuleTypeValues.BLUE
    val intentColor = capsuleTypeColor(stripType)
    val baseGutter = HomeStylePalette.gutterSurface
    val baseGutterLine = HomeStylePalette.secondaryMuted.copy(alpha = 0.22f)
    val isTodo = item.contentMode == ContentModeValues.TODO
    val todoTotal = item.todoTotalCount ?: 0
    val todoDone = item.todoCompletedCount ?: 0
    val todoAllComplete = isTodo && todoTotal > 0 && todoDone >= todoTotal
    val todoInProgress = isTodo && todoTotal > 0 && todoDone < todoTotal
    val fillIntentMix = when {
        todoAllComplete -> 0.5f
        todoInProgress -> 0.48f
        isTodo -> 0.38f
        else -> 0.4f
    }
    val tintedIntent = if (todoAllComplete) {
        lerp(intentColor, CapsuleUiColors.Green, 0.45f)
    } else {
        intentColor
    }
    val gutterFill = lerp(baseGutter, tintedIntent, fillIntentMix)
    val gutterLine = lerp(
        baseGutterLine,
        tintedIntent.copy(alpha = if (todoAllComplete) 0.48f else 0.58f),
        if (todoAllComplete) 0.52f else 0.44f,
    )
    val timeInk = HomeStyleTokens.primaryOnPaper.copy(alpha = 0.58f)
    val titleInk = HomeStyleTokens.primaryOnPaper.copy(alpha = 0.90f)
    val dividerInk = HomeStylePalette.divider.copy(alpha = 0.75f)
    val actionIconTint = HomeStyleTokens.primaryOnPaper.copy(alpha = 0.22f)
    val zone = ZoneId.systemDefault()
    val updatedZoned = Instant.ofEpochMilli(item.updatedAt).atZone(zone)
    val updatedDate = updatedZoned.toLocalDate()
    val today = LocalDate.now(zone)
    val dayLabel = when (updatedDate) {
        today -> stringResource(R.string.capsule_list_header_today)
        today.minusDays(1) -> stringResource(R.string.capsule_list_header_yesterday)
        else -> DateTimeFormatterHolder.formatFullDateTime(updatedZoned)
    }
    val headerMeta = if (updatedDate == today || updatedDate == today.minusDays(1)) {
        "${dayLabel} ${DateTimeFormatterHolder.formatHm(updatedZoned)}"
    } else {
        dayLabel
    }
    val pinA11y = if (item.isPinned) {
        stringResource(R.string.capsule_list_pin_off_a11y)
    } else {
        stringResource(R.string.capsule_list_pin_toggle_a11y)
    }
    val favoriteA11y = if (item.isFavorite) {
        stringResource(R.string.capsule_list_favorite_off_a11y)
    } else {
        stringResource(R.string.capsule_list_favorite_toggle_a11y)
    }
    val pinTint = if (item.isPinned) {
        Color(0xFFE53935)
    } else {
        actionIconTint
    }
    val favoriteTint = if (item.isFavorite) {
        Color(0xFFFFD54F)
    } else {
        actionIconTint
    }

    val clipVisibleW = 44.dp
    val clipGraphicW = 132.dp
    val clipGraphicH = 46.dp
    val clipOffsetX = -clipVisibleW + (clipVisibleW * (1f / 3f))
    val clipSwipeLeft = swipeRevealWidthForClip * 2f * swipeOpenFraction.coerceIn(0f, 1f)
    val clipPainter = painterResource(R.drawable.ic_home_paperclip)
    /** Card height −1/5 vs original 66dp; enforced with [Modifier.height] — [heightIn] min alone does
     *  nothing when content intrinsic height stays > min. Paperclip stays 132×46. */
    val rowMinHeight = (66f * 6f / 7f).dp
    val titleStyle = TextStyle(
        fontSize = 16.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
        fontWeight = FontWeight.Normal,
    )

    Box(Modifier.fillMaxWidth().height(rowMinHeight)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowMinHeight)
                .zIndex(0f)
                .background(HomeStyleTokens.paper, cardShape)
                .border(width = 1.dp, color = paperBorder, shape = cardShape)
                .clickable(onClick = onClick),
        ) {
            Box(
                modifier = Modifier
                    .width(leftGutterWidth)
                    .fillMaxHeight()
                    .background(gutterFill, gutterShape)
                    .drawBehind {
                        val stroke = 1.dp.toPx()
                        val inset = (14f * 4f / 5f).dp.toPx()
                        val h = (size.height - 2f * inset).coerceAtLeast(0f)
                        drawRect(
                            color = gutterLine,
                            topLeft = Offset(size.width - stroke, inset),
                            size = Size(stroke, h),
                        )
                    },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(2f, fill = true),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = headerMeta,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                        ),
                        color = timeInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (trashRestore != null || !hidePinAndFavorite) {
                        Box(
                            modifier = Modifier
                                .width(rightColumnWidth)
                                .fillMaxHeight()
                                .padding(start = 8.dp, end = 10.dp),
                        ) {
                            if (trashRestore != null) {
                                val restoreA11y = stringResource(R.string.capsule_trash_restore)
                                TextButton(
                                    onClick = trashRestore,
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = timeInk.copy(alpha = 0.92f),
                                    ),
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .semantics { contentDescription = restoreA11y },
                                ) {
                                    Text(
                                        text = restoreA11y,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.align(Alignment.CenterEnd),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable(onClick = onTogglePin)
                                            .semantics { contentDescription = pinA11y },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PushPin,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = pinTint,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable(onClick = onToggleFavorite)
                                            .semantics { contentDescription = favoriteA11y },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (item.isFavorite) {
                                                Icons.Filled.Star
                                            } else {
                                                Icons.Outlined.Star
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = favoriteTint,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(dividerInk),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(4f, fill = true),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = firstLine,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        style = titleStyle,
                        color = titleInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hasAttachment) {
                        val attachmentA11y = stringResource(R.string.share_ingress_image_only_placeholder)
                        Box(
                            modifier = Modifier
                                .width(rightColumnWidth)
                                .fillMaxHeight()
                                .padding(horizontal = 7.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Image,
                                contentDescription = attachmentA11y,
                                modifier = Modifier.size(22.dp),
                                tint = HomeStyleTokens.primaryOnPaper.copy(alpha = 0.20f),
                            )
                        }
                    }
                }
            }
        }
        // Spec: 132×46 clip, only right ~44dp visible, vertically centered, overflow left, z above card, no clicks.
        Box(
            modifier = Modifier
                .zIndex(1f)
                .align(Alignment.CenterStart)
                .offset(x = clipOffsetX - clipSwipeLeft)
                .width(clipVisibleW)
                .height(clipGraphicH)
                .clip(RectangleShape),
        ) {
            Image(
                painter = clipPainter,
                contentDescription = null,
                modifier = Modifier
                    .size(clipGraphicW, clipGraphicH)
                    .align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
internal fun FlashNoteTrashListRow(
    item: FlashNoteItem,
    onRestore: () -> Unit,
    swipeOpenFraction: Float = 0f,
    swipeRevealWidthForClip: Dp = FlashNoteSwipeRevealWidth,
    showInlineRestore: Boolean = true,
) {
    FlashNoteListRow(
        item = item,
        onClick = {},
        onTogglePin = {},
        onToggleFavorite = {},
        swipeOpenFraction = swipeOpenFraction,
        trashRestore = if (showInlineRestore) onRestore else null,
        hidePinAndFavorite = true,
        swipeRevealWidthForClip = swipeRevealWidthForClip,
    )
}
