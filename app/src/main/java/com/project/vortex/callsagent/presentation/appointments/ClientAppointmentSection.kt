package com.project.vortex.callsagent.presentation.appointments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.domain.model.Appointment
import com.project.vortex.callsagent.domain.model.AppointmentStatus
import com.project.vortex.callsagent.domain.model.SigningStatus

/**
 * "Cita" block of the client detail (design §3.2): "Hacer cita" for an
 * Interesado, "Completar cita" for a Citado without one, and for a current
 * appointment its details, WhatsApp texts and the signing state. Every action
 * needs a connection (D1). Sheets and dialogs live in [AppointmentDialogs],
 * outside the lazy list.
 */
@Composable
fun ClientAppointmentSection(viewModel: AppointmentViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    if (!state.applies) return
    val appointment = state.appointment
    val enabled = state.isOnline && !action.busy

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.appointment_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (appointment != null && appointment.isOpenForAgent) {
                StatusChip(appointment.status)
            }
        }

        when {
            appointment == null || appointment.status == AppointmentStatus.DECLINED -> NoAppointment(
                declined = appointment,
                citedWithout = state.citedWithoutAppointment,
                enabled = enabled,
                onMake = { viewModel.open(AppointmentDialog.SCHEDULE) },
            )
            else -> AppointmentDetails(
                appointment = appointment,
                hasReport = state.reportWhatsApp != null,
                enabled = enabled,
                viewModel = viewModel,
            )
        }

        if (!state.isOnline) {
            Text(
                stringResource(R.string.appointment_needs_connection),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val error = action.error
        if (error != null && action.dialog == null) {
            Text(appointmentErrorText(error), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (action.justScheduled) {
            Text(
                stringResource(R.string.appointment_scheduled),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun NoAppointment(declined: Appointment?, citedWithout: Boolean, enabled: Boolean, onMake: () -> Unit) {
    when {
        declined != null -> {
            StatusChip(AppointmentStatus.DECLINED)
            declined.declineReason?.let { Body(stringResource(R.string.appointment_declined_reason, it)) }
        }
        citedWithout -> Body(stringResource(R.string.appointment_cited_without))
        else -> Body(stringResource(R.string.appointment_none))
    }
    val label = when {
        declined != null -> R.string.appointment_make_another
        citedWithout -> R.string.appointment_complete
        else -> R.string.appointment_make
    }
    Button(onClick = onMake, enabled = enabled) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
        Text(stringResource(label))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppointmentDetails(
    appointment: Appointment,
    hasReport: Boolean,
    enabled: Boolean,
    viewModel: AppointmentViewModel,
) {
    Text("${appointment.bankName} · ${appointmentPlaceText(appointment)}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    appointmentAddress(appointment)?.let { Body(it) }
    Body(appointmentWhenText(appointment))

    Row(verticalAlignment = Alignment.CenterVertically) {
        Body(
            "${stringResource(R.string.appointment_location)}: " +
                (appointment.locationNote ?: stringResource(R.string.appointment_location_empty)),
            modifier = Modifier.weight(1f),
        )
        if (appointment.isOpenForAgent) {
            TextButton(onClick = { viewModel.open(AppointmentDialog.LOCATION) }, enabled = enabled) {
                Text(stringResource(R.string.appointment_update))
            }
        }
    }

    if (appointment.signingStatus == SigningStatus.SIGNED_PENDING) {
        Body(stringResource(R.string.appointment_signed_pending))
        return
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (appointment.status == AppointmentStatus.APPROVED) {
            MessageButton(R.string.appointment_send_confirmation, enabled) { viewModel.send(AppointmentMessageKind.CONFIRMATION) }
            MessageButton(R.string.appointment_send_reminder, enabled) { viewModel.send(AppointmentMessageKind.REMINDER) }
        }
        if (hasReport) {
            MessageButton(R.string.appointment_send_report, enabled) { viewModel.send(AppointmentMessageKind.REPORT) }
        }
        OutlinedButton(onClick = { viewModel.open(AppointmentDialog.SCHEDULE) }, enabled = enabled) {
            Text(stringResource(R.string.appointment_make_another))
        }
        TextButton(onClick = { viewModel.open(AppointmentDialog.CANCEL) }, enabled = enabled) {
            Text(stringResource(R.string.appointment_cancel))
        }
    }

    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.appointment_signing_title), style = MaterialTheme.typography.labelLarge)
            Body(stringResource(R.string.appointment_not_signed))
            Body(stringResource(R.string.appointment_signing_hint))
            Button(onClick = { viewModel.open(AppointmentDialog.SIGNED) }, enabled = enabled) {
                Icon(Icons.Filled.TaskAlt, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text(stringResource(R.string.appointment_mark_signed))
            }
        }
    }
}

@Composable
private fun MessageButton(text: Int, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled) {
        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
        Text(stringResource(text))
    }
}

@Composable
private fun StatusChip(status: AppointmentStatus) {
    val (container, content) = when (status) {
        AppointmentStatus.APPROVED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        AppointmentStatus.DECLINED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(shape = RoundedCornerShape(50), color = container) {
        Text(
            appointmentStatusText(status),
            style = MaterialTheme.typography.labelMedium,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Body(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}
