package com.example.minddump.feature.flashnote.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.ui.components.CapsuleStripCard
import com.example.minddump.feature.capsule.ui.theme.CapsuleTypesForFilter
import com.example.minddump.feature.capsule.ui.theme.capsuleSwatchIconTint
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeFilterChipA11y
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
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
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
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
    val overlayDenied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !hasOverlayPermission
    val showPermissionBanner = !isAccessibilityEnabled || overlayDenied
    val listRows = remember(items) { buildGroupedListRows(items) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.flash_note_list_title)) },
                actions = {
                    if (showCapsuleManagement) {
                        IconButton(onClick = onOpenTrash) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = stringResource(R.string.capsule_trash_open_cd),
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.home_settings_cd),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddNote) {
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
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onOpenOverlaySettings = onOpenOverlaySettings,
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
                        text = stringResource(R.string.flash_note_list_empty),
                        style = MaterialTheme.typography.bodyLarge,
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
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

private object DateTimeFormatterHolder {
    private val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd")
    fun format(day: LocalDate): String = day.format(fmt)
}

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
        CapsuleTypesForFilter.forEach { key ->
            if (key == CapsuleTypeValues.ALL) {
                val allCd = stringResource(R.string.capsule_list_filter_all_a11y)
                FilterChip(
                    selected = selected == key,
                    onClick = { onSelect(key) },
                    modifier = Modifier.semantics { contentDescription = allCd },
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
                val chipCd = capsuleTypeFilterChipA11y(key)
                val swatch = 22.dp
                val iconInSwatch = swatch * 0.5f
                FilterChip(
                    selected = selected == key,
                    onClick = { onSelect(key) },
                    modifier = Modifier.semantics { contentDescription = chipCd },
                    label = {
                        Box(
                            modifier = Modifier.size(swatch),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(CircleShape)
                                    .background(capsuleTypeColor(key)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = capsuleTypeIcon(key),
                                    contentDescription = null,
                                    modifier = Modifier.size(iconInSwatch),
                                    tint = capsuleSwatchIconTint(key),
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun HomePermissionBanner(
    isAccessibilityEnabled: Boolean,
    overlayDenied: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isAccessibilityEnabled) {
                    androidx.compose.material3.Button(onClick = onOpenAccessibilitySettings) {
                        Text(stringResource(R.string.home_open_accessibility))
                    }
                }
                if (overlayDenied) {
                    androidx.compose.material3.Button(onClick = onOpenOverlaySettings) {
                        Text(stringResource(R.string.overlay_permission_open_settings))
                    }
                }
            }
        }
    }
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
    val deleteCd = stringResource(R.string.flash_note_list_swipe_delete_cd)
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
                            tint = MaterialTheme.colorScheme.error,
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
    val summaryTitle = remember(item.content) {
        item.content.lineSequence().firstOrNull()?.trim()?.take(40)
            ?: item.content.take(40)
    }
    val stripColor = capsuleTypeColor(item.capsuleType ?: CapsuleTypeValues.ALL)
    CapsuleStripCard(
        stripColor = stripColor,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = summaryTitle,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.content,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dateFormat.format(Date(item.updatedAt)),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
