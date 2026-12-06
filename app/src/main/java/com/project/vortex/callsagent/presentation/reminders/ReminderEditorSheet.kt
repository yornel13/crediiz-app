package com.project.vortex.callsagent.presentation.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.domain.model.Reminder
import com.project.vortex.callsagent.ui.components.FullHeightBottomSheet
import com.project.vortex.callsagent.ui.components.ScheduleDateDialog
import com.project.vortex.callsagent.ui.components.ScheduleTimeDialog
import com.project.vortex.callsagent.ui.components.scheduleDateFormatter
import com.project.vortex.callsagent.ui.components.scheduleTimeFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Who the new reminder is about; null = a free reminder. */
data class ReminderClientRef(val id: String, val name: String, val phone: String)

/**
 * Create or edit a reminder: note, day and time. No business-hours limit —
 * reminders are personal notes (design §3.2). Only a future time is accepted.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderEditorSheet(
    editing: Reminder?,
    client: ReminderClientRef?,
    initialDate: LocalDate? = null,
    onDismiss: () -> Unit,
    onSave: (ReminderDraft) -> Unit,
) {
    val zone = BusinessConfig.BUSINESS_TIMEZONE
    val initial = editing?.scheduledAt?.atZone(zone)
    var note by remember { mutableStateOf(editing?.note.orEmpty()) }
    var date by remember { mutableStateOf(initial?.toLocalDate() ?: initialDate) }
    var time by remember { mutableStateOf(initial?.toLocalTime()) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }

    val scheduledAt = remember(date, time) {
        val d = date
        val t = time
        if (d == null || t == null) null else d.atTime(t).atZone(zone).toInstant()
    }
    val inFuture = scheduledAt?.isAfter(Instant.now()) == true
    val canSave = note.isNotBlank() && inFuture
    val clientName = editing?.clientName ?: client?.name

    FullHeightBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(if (editing == null) R.string.reminders_new else R.string.reminders_edit_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = clientName ?: stringResource(R.string.reminders_free_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= Reminder.NOTE_MAX_LENGTH) note = it },
                label = { Text(stringResource(R.string.reminders_note_label)) },
                placeholder = { Text(stringResource(R.string.reminders_note_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                supportingText = { Text("${note.length}/${Reminder.NOTE_MAX_LENGTH}") },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { showDate = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(date?.format(scheduleDateFormatter()) ?: stringResource(R.string.schedule_picker_choose))
                }
                OutlinedButton(onClick = { showTime = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(time?.format(scheduleTimeFormatter()) ?: stringResource(R.string.schedule_picker_choose))
                }
            }
            if (scheduledAt != null && !inFuture) {
                Text(
                    text = stringResource(R.string.schedule_future_date_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        val at = scheduledAt ?: return@Button
                        onSave(
                            ReminderDraft(
                                editing = editing,
                                clientId = editing?.clientId ?: client?.id,
                                clientName = clientName,
                                clientPhone = editing?.clientPhone ?: client?.phone,
                                note = note,
                                scheduledAt = at,
                            ),
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.reminders_save)) }
            }
        }
    }

    if (showDate) {
        ScheduleDateDialog(
            initialDate = date,
            onDismiss = { showDate = false },
            onConfirm = {
                date = it
                showDate = false
            },
        )
    }
    if (showTime) {
        ScheduleTimeDialog(
            initialTime = time ?: LocalTime.now(zone).plusHours(1).withMinute(0),
            onDismiss = { showTime = false },
            onConfirm = {
                time = it
                showTime = false
            },
        )
    }
}
