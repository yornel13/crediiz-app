package com.project.vortex.callsagent.presentation.appointments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.domain.appointment.AppointmentSlots
import com.project.vortex.callsagent.domain.error.AppointmentError
import com.project.vortex.callsagent.domain.model.Appointment
import com.project.vortex.callsagent.domain.model.AppointmentPlace
import com.project.vortex.callsagent.domain.model.AppointmentRequest
import com.project.vortex.callsagent.domain.model.BusinessCalendar
import com.project.vortex.callsagent.domain.model.CatalogBank
import com.project.vortex.callsagent.ui.components.FullHeightBottomSheet
import com.project.vortex.callsagent.ui.components.ScheduleDateDialog
import com.project.vortex.callsagent.ui.components.scheduleDateFormatter
import com.project.vortex.callsagent.ui.components.scheduleTimeFormatter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.delay

private const val TEXT_MAX = 300

/**
 * "Hacer cita": bank from the catalog and, by its mode, branch, day and time
 * (or "the bank coordinates"); external signing when the bank allows it. The
 * pickers only offer what the server accepts (see [AppointmentSlots]); the
 * server still validates. Days and times are Panama wall-clock.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScheduleAppointmentSheet(
    clientName: String,
    banks: List<CatalogBank>,
    calendar: BusinessCalendar,
    previous: Appointment?,
    busy: Boolean,
    error: AppointmentError?,
    onDismiss: () -> Unit,
    onSubmit: (AppointmentRequest) -> Unit,
) {
    val zone = BusinessConfig.BUSINESS_TIMEZONE
    // Ticks so a slot that just passed (or a day that just ended) stops being offered.
    var clock by remember { mutableStateOf(LocalDateTime.now(zone)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CLOCK_TICK_MS)
            clock = LocalDateTime.now(zone)
        }
    }
    val today = clock.toLocalDate()
    val now = clock.toLocalTime()
    // While a request runs the sheet cannot be swiped away (the result belongs to it).
    val currentBusy by rememberUpdatedState(busy)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !currentBusy },
    )

    var bankId by rememberSaveable { mutableStateOf(previous?.bankId?.takeIf { id -> banks.any { it.id == id } }) }
    val bank = banks.firstOrNull { it.id == bankId }
    val places = bank?.let(AppointmentSlots::placesFor).orEmpty()
    var chosenPlace by rememberSaveable { mutableStateOf<AppointmentPlace?>(null) }
    val place = chosenPlace?.takeIf { it in places } ?: places.firstOrNull()
    var branchId by rememberSaveable { mutableStateOf(previous?.branchId) }
    val branch = bank?.branches?.firstOrNull { it.id == branchId }
    var address by rememberSaveable { mutableStateOf(previous?.externalAddress.orEmpty()) }
    var date by remember { mutableStateOf<LocalDate?>(null) }
    var time by remember { mutableStateOf<LocalTime?>(null) }
    var note by rememberSaveable { mutableStateOf(previous?.locationNote.orEmpty()) }
    var showDate by remember { mutableStateOf(false) }

    val needsDate = place != null && AppointmentSlots.needsDate(place)
    val needsTime = place != null && bank != null && AppointmentSlots.needsTime(place, bank.appointmentMode)
    val hours = when (place) {
        AppointmentPlace.BRANCH -> branch?.weeklyHours.orEmpty()
        AppointmentPlace.EXTERNAL -> calendar.weeklyHours
        else -> emptyMap()
    }
    val holidays = calendar.holidays.keys
    val days = remember(hours, holidays, needsTime, today, now) {
        AppointmentSlots.availableDays(hours, holidays, today, now, needsTime).toSet()
    }
    val times = date?.let { AppointmentSlots.availableTimes(hours, it, today, now) }.orEmpty()
    val validDate = date?.takeIf { it in days }
    val validTime = time?.takeIf { it in times }

    val ready = bank != null && place != null &&
        (place != AppointmentPlace.BRANCH || branch != null) &&
        (place != AppointmentPlace.EXTERNAL || address.isNotBlank()) &&
        (!needsDate || validDate != null) && (!needsTime || validTime != null)

    FullHeightBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.appointment_make), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(clientName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (banks.isEmpty()) {
                Hint(stringResource(R.string.appointment_no_catalog))
            } else {
                Field(stringResource(R.string.appointment_field_bank)) {
                    banks.forEach { b ->
                        FilterChip(selected = b.id == bankId, onClick = { bankId = b.id; date = null; time = null }, label = { Text(b.name) })
                    }
                }
            }

            if (bank != null && places.size > 1) {
                Field(stringResource(R.string.appointment_field_place)) {
                    places.forEach { p ->
                        FilterChip(selected = p == place, onClick = { chosenPlace = p; date = null; time = null }, label = { Text(placeOptionText(p)) })
                    }
                }
            }

            when (place) {
                AppointmentPlace.TO_BE_DEFINED -> Hint(stringResource(R.string.appointment_bank_coordinates))
                AppointmentPlace.BRANCH -> Field(stringResource(R.string.appointment_field_branch)) {
                    bank?.branches.orEmpty().forEach { br ->
                        FilterChip(
                            selected = br.id == branchId,
                            onClick = { branchId = br.id; date = null; time = null },
                            label = { Text("${br.name} · ${br.city}") },
                        )
                    }
                }
                AppointmentPlace.EXTERNAL -> OutlinedTextField(
                    value = address,
                    onValueChange = { if (it.length <= TEXT_MAX) address = it },
                    label = { Text(stringResource(R.string.appointment_field_address)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                null -> Unit
            }
            if (place == AppointmentPlace.BRANCH && branch != null && branch.weeklyHours.isEmpty()) {
                Hint(stringResource(R.string.appointment_branch_no_hours))
            }

            if (needsDate && (place != AppointmentPlace.BRANCH || branch != null)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label(stringResource(R.string.appointment_field_day))
                    OutlinedButton(onClick = { showDate = true }) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text(validDate?.format(scheduleDateFormatter()) ?: stringResource(R.string.schedule_picker_choose))
                    }
                }
            }
            if (needsTime && validDate != null) {
                if (times.isEmpty()) {
                    Hint(stringResource(R.string.appointment_no_times))
                } else {
                    Field(stringResource(R.string.appointment_field_time)) {
                        times.forEach { t ->
                            FilterChip(selected = t == time, onClick = { time = t }, label = { Text(t.format(scheduleTimeFormatter())) })
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= TEXT_MAX) note = it },
                label = { Text(stringResource(R.string.appointment_field_note)) },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            if (error != null) {
                Text(appointmentErrorText(error), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.common_cancel)) }
                Button(
                    onClick = {
                        val b = bank ?: return@Button
                        val p = place ?: return@Button
                        onSubmit(
                            AppointmentRequest(
                                bankId = b.id,
                                place = p,
                                branchId = branch?.id?.takeIf { p == AppointmentPlace.BRANCH },
                                externalAddress = address.takeIf { p == AppointmentPlace.EXTERNAL },
                                date = validDate.takeIf { needsDate },
                                time = validTime.takeIf { needsTime },
                                locationNote = note,
                            ),
                        )
                    },
                    enabled = ready && !busy,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.appointment_save)) }
            }
        }
    }

    if (showDate) {
        ScheduleDateDialog(
            initialDate = validDate ?: days.minOrNull(),
            onDismiss = { showDate = false },
            onConfirm = {
                date = it
                time = null
                showDate = false
            },
            isSelectable = { it in days },
        )
    }
}

@Composable
private fun placeOptionText(place: AppointmentPlace): String = stringResource(
    when (place) {
        AppointmentPlace.BRANCH -> R.string.appointment_place_branch
        AppointmentPlace.EXTERNAL -> R.string.appointment_place_external
        AppointmentPlace.TO_BE_DEFINED -> R.string.appointment_place_tbd
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private const val CLOCK_TICK_MS = 30_000L
