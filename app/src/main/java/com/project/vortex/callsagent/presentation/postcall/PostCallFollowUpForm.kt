package com.project.vortex.callsagent.presentation.postcall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.domain.schedule.BusinessHoursPolicy
import com.project.vortex.callsagent.ui.components.ScheduleDateDialog
import com.project.vortex.callsagent.ui.components.ScheduleTimeDialog
import com.project.vortex.callsagent.ui.components.scheduleRejectionText
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Date + time of the next contact, shown inline when the outcome schedules a
 * follow-up. Days without service are not selectable and a time outside the
 * working hours shows why Save stays disabled (the rule lives in
 * [PostCallUiState.followUpRejection]).
 */
@Composable
internal fun FollowUpForm(
    state: PostCallUiState,
    onDateChange: (LocalDate) -> Unit,
    onTimeChange: (LocalTime) -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val calendar = state.businessCalendar

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.postcall_followup_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PickerButton(
                    icon = Icons.Filled.CalendarMonth,
                    label = stringResource(R.string.postcall_picker_date_label),
                    value = state.followUpDate?.format(dateFormatter())
                        ?: stringResource(R.string.postcall_picker_date_placeholder),
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f),
                )
                PickerButton(
                    icon = Icons.Filled.Schedule,
                    label = stringResource(R.string.postcall_picker_time_label),
                    value = state.followUpTime?.format(timeFormatter())
                        ?: stringResource(R.string.postcall_picker_time_placeholder),
                    onClick = { showTimePicker = true },
                    modifier = Modifier.weight(1f),
                )
            }

            state.followUpDateTimeError?.let { msg ->
                Text(text = msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            state.followUpRejection?.let { rejection ->
                Text(
                    text = scheduleRejectionText(rejection),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

    if (showDatePicker) {
        ScheduleDateDialog(
            initialDate = state.followUpDate ?: LocalDate.now(BusinessConfig.BUSINESS_TIMEZONE).plusDays(1),
            onDismiss = { showDatePicker = false },
            onConfirm = {
                onDateChange(it)
                showDatePicker = false
            },
            isSelectable = { BusinessHoursPolicy.isOpenDay(calendar, it) },
        )
    }
    if (showTimePicker) {
        val openingTime = state.followUpDate?.let { BusinessHoursPolicy.hoursOf(calendar, it)?.open }
        ScheduleTimeDialog(
            initialTime = state.followUpTime ?: openingTime ?: LocalTime.of(10, 0),
            onDismiss = { showTimePicker = false },
            onConfirm = {
                onTimeChange(it)
                showTimePicker = false
            },
            title = stringResource(R.string.postcall_time_dialog_title),
        )
    }
}

@Composable
private fun PickerButton(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        onClick = onClick,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(text = value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

// Built per call with the process locale so names and AM/PM follow the
// language chosen at runtime.
private fun dateFormatter(): DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())

private fun timeFormatter(): DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
