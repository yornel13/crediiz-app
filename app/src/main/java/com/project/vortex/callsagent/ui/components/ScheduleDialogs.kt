package com.project.vortex.callsagent.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.domain.schedule.ScheduleRejection
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Date picker for scheduling (follow-ups, reminders). Past days (business
 * clock) are never selectable; [isSelectable] can close more of them, e.g.
 * holidays and days without opening hours.
 *
 * Material3's `DatePicker` speaks UTC midnight: seeding and reading back in
 * UTC keeps the round-trip lossless in any device timezone (Panama is UTC-5).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleDateDialog(
    initialDate: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
    isSelectable: (LocalDate) -> Boolean = { true },
) {
    val today = LocalDate.now(BusinessConfig.BUSINESS_TIMEZONE)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (initialDate ?: today).toUtcMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val date = utcTimeMillis.toUtcDate()
                return !date.isBefore(today) && isSelectable(date)
            }

            override fun isSelectableYear(year: Int): Boolean = year >= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onConfirm(it.toUtcDate()) } },
            ) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}

/**
 * Time picker in a centered dialog: inside a sheet the analog clock pushed
 * the Cancel/OK row off-screen on tablets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleTimeDialog(
    initialTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
    title: String? = null,
) {
    val state = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = false,
    )
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                title?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TimePicker(state = state)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
                    Spacer(Modifier.width(12.dp))
                    Button(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                        Text(stringResource(R.string.common_ok))
                    }
                }
            }
        }
    }
}

/** Text for a moment outside the business calendar. */
@Composable
fun scheduleRejectionText(rejection: ScheduleRejection): String = when (rejection) {
    is ScheduleRejection.Holiday -> stringResource(R.string.schedule_rejection_holiday, rejection.name)
    ScheduleRejection.ClosedDay -> stringResource(R.string.schedule_rejection_closed_day)
    is ScheduleRejection.OutsideHours -> stringResource(
        R.string.schedule_rejection_outside_hours,
        rejection.open.format(scheduleTimeFormatter()),
        rejection.close.format(scheduleTimeFormatter()),
    )
}

/** Built per call with the process locale: names follow the runtime language. */
fun scheduleDateFormatter(): DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

fun scheduleTimeFormatter(): DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
