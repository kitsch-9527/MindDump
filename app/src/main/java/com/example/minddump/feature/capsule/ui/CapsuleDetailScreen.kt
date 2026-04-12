package com.example.minddump.feature.capsule.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.ReminderStatusValues
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.ui.components.CapsuleStripCard
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapsuleDetailScreen(
    capsule: FlashCapsule?,
    reminders: List<ReminderListUi>,
    onScheduleReminderAt: (Long) -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onSoftDelete: () -> Unit,
) {
    val dateFormat = rememberDetailDateFormat()
    val activity = LocalContext.current as? ComponentActivity
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.capsule_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.flash_note_list_back_cd),
                        )
                    }
                },
            )
        },
    ) { padding ->
        when {
            capsule == null || capsule.deletedAt != null -> {
                Text(
                    text = stringResource(R.string.capsule_detail_missing),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .padding(padding)
                        .padding(16.dp),
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CapsuleStripCard(
                        stripColor = capsuleTypeColor(capsule.capsuleType),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = capsule.content,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = stringResource(R.string.capsule_detail_source, capsule.source),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(
                                    R.string.capsule_detail_created,
                                    dateFormat.format(Date(capsule.createdAt)),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.capsule_detail_reminder_section),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            if (reminders.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.capsule_detail_reminder_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                reminders.forEach { r ->
                                    val label = when (r.status) {
                                        ReminderStatusValues.ACTIVE ->
                                            stringResource(R.string.reminder_status_active)
                                        ReminderStatusValues.TRIGGERED ->
                                            stringResource(R.string.reminder_status_triggered)
                                        ReminderStatusValues.INACTIVE ->
                                            stringResource(R.string.reminder_status_inactive)
                                        ReminderStatusValues.DISMISSED ->
                                            stringResource(R.string.reminder_status_dismissed)
                                        else -> r.status
                                    }
                                    Text(
                                        text = stringResource(
                                            R.string.capsule_detail_reminder_row,
                                            label,
                                            dateFormat.format(Date(r.remindAtMillis)),
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                            if (activity != null) {
                                OutlinedButton(
                                    onClick = {
                                        openDateTimePicker(activity) { millis ->
                                            onScheduleReminderAt(millis)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.reminder_set))
                                }
                            }
                        }
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = onSoftDelete,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.capsule_detail_delete))
                            }
                            Button(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.capsule_detail_edit))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun openDateTimePicker(activity: ComponentActivity, onChosenMillis: (Long) -> Unit) {
    val cal = Calendar.getInstance().apply {
        add(Calendar.MINUTE, 5)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    DatePickerDialog(
        activity,
        { _, year, month, dayOfMonth ->
            cal.set(Calendar.YEAR, year)
            cal.set(Calendar.MONTH, month)
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)
            TimePickerDialog(
                activity,
                { _, hourOfDay, minute ->
                    cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                    cal.set(Calendar.MINUTE, minute)
                    val ms = cal.timeInMillis
                    if (ms > System.currentTimeMillis() + 60_000L) {
                        onChosenMillis(ms)
                    }
                },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                true,
            ).show()
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH),
    ).show()
}

@Composable
private fun rememberDetailDateFormat(): SimpleDateFormat {
    return remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    }
}
