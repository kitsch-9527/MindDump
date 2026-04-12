package com.example.minddump.feature.capsule.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.ui.components.CapsuleStripCard
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapsuleTrashScreen(
    items: List<FlashNoteItem>,
    onBack: () -> Unit,
    onRestore: (Long) -> Unit,
    onPurgeExpired: () -> Unit,
) {
    val dateFormat = rememberTrashDateFormat()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.capsule_trash_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.flash_note_list_back_cd),
                        )
                    }
                },
                actions = {
                    OutlinedButton(
                        onClick = onPurgeExpired,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text(stringResource(R.string.capsule_trash_purge))
                    }
                },
            )
        },
    ) { padding ->
        if (items.isEmpty()) {
            Text(
                text = stringResource(R.string.capsule_trash_empty),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .padding(padding)
                    .padding(16.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    TrashCapsuleRow(
                        item = item,
                        dateFormat = dateFormat,
                        onRestore = { onRestore(item.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrashCapsuleRow(
    item: FlashNoteItem,
    dateFormat: SimpleDateFormat,
    onRestore: () -> Unit,
) {
    val stripType = item.capsuleType ?: CapsuleTypeValues.BLUE
    CapsuleStripCard(
        stripColor = capsuleTypeColor(stripType),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = item.content,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dateFormat.format(Date(item.updatedAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onRestore) {
                Text(stringResource(R.string.capsule_trash_restore))
            }
        }
    }
}

@Composable
private fun rememberTrashDateFormat(): SimpleDateFormat {
    return remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    }
}
