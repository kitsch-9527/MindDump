package com.example.minddump.feature.flashnote.ui

import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.net.Uri
import android.widget.ImageView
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(16.dp),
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
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.capsule_list_search_hint)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CapsuleUiColorTokens.surfaceInput(),
                            unfocusedContainerColor = CapsuleUiColorTokens.surfaceInput(),
                            disabledContainerColor = CapsuleUiColorTokens.surfaceInput(),
                            focusedTextColor = CapsuleUiColorTokens.textPrimary(),
                            unfocusedTextColor = CapsuleUiColorTokens.textPrimary(),
                            focusedBorderColor = CapsuleUiColorTokens.borderFocus(),
                            unfocusedBorderColor = CapsuleUiColorTokens.borderSubtle(),
                            cursorColor = CapsuleUiColorTokens.borderFocus(),
                            focusedLabelColor = CapsuleUiColorTokens.textSecondary(),
                            unfocusedLabelColor = CapsuleUiColorTokens.textSecondary(),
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
    val dateFormat = remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    }
    val firstLine = remember(item.content) {
        val line = item.content.lineSequence().firstOrNull()?.trim().orEmpty()
        if (line.isNotEmpty()) line else item.content.trim()
    }
    val typeKey = item.capsuleType ?: CapsuleTypeValues.ALL
    val typeDotColor = capsuleTypeColor(typeKey)
    val typeA11y = capsuleTypePickerChipA11y(typeKey)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val firstMediaUri = item.firstMediaUri
        if (!firstMediaUri.isNullOrBlank()) {
            Card(
                modifier = Modifier.size(52.dp),
                shape = MaterialTheme.shapes.small,
                colors = CardDefaults.cardColors(
                    containerColor = CapsuleUiColorTokens.surfaceInput(),
                ),
            ) {
                AndroidView(
                    factory = { context ->
                        ImageView(context).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = { image ->
                        image.contentDescription = null
                        image.setImageURI(Uri.parse(firstMediaUri))
                    },
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(typeDotColor)
                .semantics { contentDescription = typeA11y },
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = firstLine,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleSmall,
                color = CapsuleUiColorTokens.textPrimary(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dateFormat.format(Date(item.updatedAt)),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                color = CapsuleUiColorTokens.textPrimary()
                    .copy(alpha = HomeStyleAlpha.emphasisSecondary),
            )
            if (item.contentMode == ContentModeValues.TODO) {
                val total = item.todoTotalCount ?: 0
                val done = item.todoCompletedCount ?: 0
                val allDone = total > 0 && done == total
                val label = if (allDone) {
                    stringResource(R.string.todo_all_done)
                } else {
                    stringResource(R.string.todo_progress_format, done, total)
                }
                Text(
                    text = label,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (allDone) {
                        HomeStyleTokens.structuralAccent
                    } else {
                        CapsuleUiColorTokens.textPrimary()
                            .copy(alpha = HomeStyleAlpha.emphasisSecondary)
                    },
                )
            }
        }
    }
}
