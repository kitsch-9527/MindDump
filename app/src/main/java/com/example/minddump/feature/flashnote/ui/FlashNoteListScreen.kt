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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.minddump.R
import com.example.minddump.core.ui.findActivityOrNull
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleTypesForFilter
import com.example.minddump.feature.capsule.ui.theme.HomeStyleAlpha
import com.example.minddump.feature.capsule.ui.theme.HomeStyleTokens
import com.example.minddump.feature.capsule.ui.theme.HomeStyleTopBarContainerArgb
import com.example.minddump.feature.capsule.ui.theme.capsuleSwatchIconTint
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeFilterChipA11y
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import com.example.minddump.feature.capsule.ui.theme.capsuleTypePickerChipA11y
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeSwatchTooltipText
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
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
                    title = { Text(stringResource(R.string.capsule_list_title)) },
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
                    val searchHint = stringResource(R.string.capsule_list_search_hint)
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = searchHint },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = searchHint,
                                color = CapsuleUiColorTokens.textPlaceholderMuted(),
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CapsuleUiColorTokens.surfaceInput(),
                            unfocusedContainerColor = CapsuleUiColorTokens.surfaceInput(),
                            disabledContainerColor = CapsuleUiColorTokens.surfaceInput(),
                            focusedTextColor = CapsuleUiColorTokens.textPrimary(),
                            unfocusedTextColor = CapsuleUiColorTokens.textPrimary(),
                            focusedBorderColor = CapsuleUiColorTokens.borderFocus(),
                            unfocusedBorderColor = CapsuleUiColorTokens.borderSubtle(),
                            cursorColor = CapsuleUiColorTokens.borderFocus(),
                            focusedPlaceholderColor = CapsuleUiColorTokens.textPlaceholderMuted(),
                            unfocusedPlaceholderColor = CapsuleUiColorTokens.textPlaceholderMuted(),
                        ),
                    )
                }
                item {
                    CapsuleTypeFilterRow(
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
                        )
                    }
                }
            }
        }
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
        val day = Instant.ofEpochMilli(item.createdAt).atZone(zone).toLocalDate()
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
    val today = LocalDate.now()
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
    private val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd")
    fun format(day: LocalDate): String = day.format(fmt)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CapsuleTypeFilterRow(
    selected: String,
    onSelect: (String) -> Unit,
) {
    val scroll = rememberScrollState()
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
            } else {
                val chipCd = capsuleTypeFilterChipA11y(typeKey)
                val circleSize = 36.dp
                val iconSize = circleSize * 0.5f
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
                                .size(circleSize)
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
                                modifier = Modifier.size(iconSize),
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

@Composable
private fun SwipeableFlashNoteRow(
    item: FlashNoteItem,
    onOpenNote: (Long) -> Unit,
    onDeleteNote: (Long) -> Unit,
) {
    val revealWidth = 56.dp
    val scope = rememberCoroutineScope()
    val offsetX = remember(item.id) { Animatable(0f) }
    val density = LocalDensity.current
    val revealPx = remember(density) { with(density) { revealWidth.toPx() } }
    val deleteCd = stringResource(R.string.capsule_list_swipe_delete_cd)
    val openFraction = (offsetX.value / revealPx).coerceIn(0f, 1f)
    val trashVisible = openFraction > 0.02f
    val trashAlpha = openFraction * openFraction

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RectangleShape),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(revealWidth)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            if (trashVisible) {
                Box(
                    modifier = Modifier.alpha(trashAlpha),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(
                        onClick = {
                            onDeleteNote(item.id)
                            scope.launch { offsetX.snapTo(0f) }
                        },
                        enabled = openFraction > 0.35f,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = deleteCd,
                            modifier = Modifier.size(22.dp),
                            tint = CapsuleUiColorTokens.State.Error,
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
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
                                    if (offsetX.value > revealPx * 0.4f) revealPx else 0f
                                offsetX.animateTo(target, tween(200))
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                val target =
                                    if (offsetX.value > revealPx * 0.4f) revealPx else 0f
                                offsetX.animateTo(target, tween(200))
                            }
                        },
                    )
                },
        ) {
            FlashNoteListRow(item = item, onClick = { onOpenNote(item.id) })
        }
    }
}

@Composable
private fun FlashNoteListRow(
    item: FlashNoteItem,
    onClick: () -> Unit,
) {
    val timeFormat = remember {
        SimpleDateFormat("HH:mm", Locale.getDefault())
    }
    val monthDayFormat = remember {
        SimpleDateFormat("M月d日", Locale.getDefault())
    }
    val firstLine = remember(item.content) {
        val line = item.content.lineSequence().firstOrNull()?.trim().orEmpty()
        if (line.isNotEmpty()) line else item.content.trim()
    }
    val typeKey = item.capsuleType ?: CapsuleTypeValues.ALL
    val hasAttachment = !item.firstMediaUri.isNullOrBlank()
    val total = item.todoTotalCount ?: 0
    val done = item.todoCompletedCount ?: 0
    val allDone = total > 0 && done == total
    val statusColor = when {
        item.contentMode == ContentModeValues.TODO && allDone -> Color(0xFF6F8A62)
        item.contentMode == ContentModeValues.TODO -> capsuleTypeColor(CapsuleTypeValues.ORANGE)
        else -> capsuleTypeColor(typeKey)
    }
    val clipBodyColor = statusColor.copy(alpha = 0.26f)
    val clipBorderColor = statusColor.copy(alpha = 0.62f)
    val clipLineColor = statusColor.copy(alpha = 0.82f)
    val cardShape = RoundedCornerShape(10.dp)
    val paperBorder = HomeStyleTokens.secondaryOnPaper.copy(alpha = 0.34f)
    val timeInk = Color(0xFF9AA893)
    val updatedDate = Instant.ofEpochMilli(item.updatedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val dayLabel = when (updatedDate) {
        today -> stringResource(R.string.capsule_list_header_today)
        today.minusDays(1) -> stringResource(R.string.capsule_list_header_yesterday)
        else -> monthDayFormat.format(Date(item.updatedAt))
    }
    val headerMeta =
        "${dayLabel} ${timeFormat.format(Date(item.updatedAt))}  ${monthDayFormat.format(Date(item.updatedAt))}"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(HomeStyleTokens.paper)
            .border(width = 1.dp, color = paperBorder, shape = cardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = (-16).dp)
                .size(width = 9.dp, height = 26.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(clipBodyColor)
                .border(1.dp, clipBorderColor, RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(1.dp)
                    .background(clipLineColor),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = headerMeta,
                    style = MaterialTheme.typography.labelSmall,
                    color = timeInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(HomeStyleTokens.divider.copy(alpha = 0.86f)),
                )
                Text(
                    text = firstLine,
                    style = MaterialTheme.typography.titleMedium,
                    color = HomeStyleTokens.primaryOnPaper,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                modifier = Modifier.height(48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (hasAttachment) {
                    val attachmentA11y = stringResource(R.string.share_ingress_image_only_placeholder)
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = attachmentA11y,
                        modifier = Modifier.size(16.dp),
                        tint = HomeStyleTokens.secondaryOnPaper.copy(alpha = 0.58f),
                    )
                }
            }
        }
    }
}
