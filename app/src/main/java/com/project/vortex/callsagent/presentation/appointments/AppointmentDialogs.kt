package com.project.vortex.callsagent.presentation.appointments

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import android.widget.Toast
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.presentation.postcall.whatsapp.WhatsAppLauncher
import com.project.vortex.callsagent.presentation.postcall.whatsapp.WhatsAppMessage

private const val NOTE_MAX = 300

/**
 * Sheets and dialogs of the appointment block, plus opening WhatsApp. Render
 * it outside the lazy list (like the reminder editor): an open sheet must
 * survive the block scrolling out of composition.
 */
@Composable
fun AppointmentDialogs(viewModel: AppointmentViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notInstalled = stringResource(R.string.whatsapp_not_installed)
    val openFailed = stringResource(R.string.whatsapp_open_failed)

    LaunchedEffect(viewModel) {
        viewModel.whatsApp.collect { draft ->
            when {
                !WhatsAppLauncher.isInstalled(context) -> Toast.makeText(context, notInstalled, Toast.LENGTH_SHORT).show()
                WhatsAppLauncher.open(context, WhatsAppMessage.link(draft.phone, draft.text)) -> viewModel.onWhatsAppOpened(draft.kind)
                else -> Toast.makeText(context, openFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    when (action.dialog) {
        AppointmentDialog.SCHEDULE -> ScheduleAppointmentSheet(
            clientName = state.client?.name.orEmpty(),
            banks = state.banks,
            calendar = state.calendar,
            previous = state.appointment,
            busy = action.busy,
            error = action.error,
            onDismiss = viewModel::dismiss,
            onSubmit = viewModel::schedule,
        )
        AppointmentDialog.LOCATION -> LocationDialog(
            initial = state.appointment?.locationNote.orEmpty(),
            busy = action.busy,
            onDismiss = viewModel::dismiss,
            onSave = viewModel::updateLocationNote,
        )
        AppointmentDialog.CANCEL -> Confirm(
            title = stringResource(R.string.appointment_cancel_title),
            body = stringResource(R.string.appointment_cancel_body),
            confirm = stringResource(R.string.appointment_cancel),
            busy = action.busy,
            onDismiss = viewModel::dismiss,
            onConfirm = viewModel::cancel,
        )
        AppointmentDialog.SIGNED -> Confirm(
            title = stringResource(R.string.appointment_signed_title),
            body = stringResource(R.string.appointment_signed_body),
            confirm = stringResource(R.string.appointment_mark_signed),
            busy = action.busy,
            onDismiss = viewModel::dismiss,
            onConfirm = viewModel::markSigned,
        )
        null -> Unit
    }
}

@Composable
private fun LocationDialog(initial: String, busy: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.appointment_location)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= NOTE_MAX) text = it },
                label = { Text(stringResource(R.string.appointment_field_note)) },
                minLines = 2,
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }, enabled = !busy) { Text(stringResource(R.string.appointment_update)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun Confirm(title: String, body: String, confirm: String, busy: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm, enabled = !busy) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.appointment_keep)) } },
    )
}
