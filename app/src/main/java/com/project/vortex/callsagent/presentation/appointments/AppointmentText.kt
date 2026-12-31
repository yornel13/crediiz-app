package com.project.vortex.callsagent.presentation.appointments

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.domain.error.AppointmentError
import com.project.vortex.callsagent.domain.model.Appointment
import com.project.vortex.callsagent.domain.model.AppointmentMode
import com.project.vortex.callsagent.domain.model.AppointmentPlace
import com.project.vortex.callsagent.domain.model.AppointmentStatus
import com.project.vortex.callsagent.ui.components.scheduleDateFormatter
import com.project.vortex.callsagent.ui.components.scheduleTimeFormatter

/** Day and time of the appointment, Panama wall-clock as stored. */
@Composable
fun appointmentWhenText(appointment: Appointment): String {
    val date = appointment.date ?: return stringResource(R.string.appointment_when_tbd)
    val day = date.format(scheduleDateFormatter())
    val time = appointment.time
    return when {
        time != null -> "$day · ${time.format(scheduleTimeFormatter())}"
        appointment.appointmentMode == AppointmentMode.WALK_IN -> stringResource(R.string.appointment_when_walk_in, day)
        else -> day
    }
}

@Composable
fun appointmentPlaceText(appointment: Appointment): String = when (appointment.place) {
    AppointmentPlace.BRANCH -> listOfNotNull(appointment.branchName, appointment.branchCity).joinToString(", ")
        .ifEmpty { stringResource(R.string.appointment_place_branch) }
    AppointmentPlace.EXTERNAL -> stringResource(R.string.appointment_place_external)
    AppointmentPlace.TO_BE_DEFINED -> stringResource(R.string.appointment_place_tbd)
}

/** Address line, when the place has one. */
fun appointmentAddress(appointment: Appointment): String? = when (appointment.place) {
    AppointmentPlace.BRANCH -> appointment.branchAddress
    AppointmentPlace.EXTERNAL -> appointment.externalAddress
    AppointmentPlace.TO_BE_DEFINED -> null
}?.takeIf { it.isNotBlank() }

@Composable
fun appointmentStatusText(status: AppointmentStatus): String = stringResource(
    when (status) {
        AppointmentStatus.APPROVED -> R.string.appointment_status_approved
        AppointmentStatus.DECLINED -> R.string.appointment_status_declined
        AppointmentStatus.COMPLETED -> R.string.appointment_status_completed
        else -> R.string.appointment_status_pending
    },
)

/** Spanish/English copy of a failed action; [AppointmentError.Rejected] by the rule that failed. */
@Composable
fun appointmentErrorText(error: AppointmentError): String = when (error) {
    is AppointmentError.Rejected -> stringResource(rejectionText(error.reason))
    AppointmentError.NotEligible -> stringResource(R.string.appointment_error_not_eligible)
    AppointmentError.NotEditable -> stringResource(R.string.appointment_error_not_editable)
    AppointmentError.NotAssigned -> stringResource(R.string.appointment_error_not_assigned)
    AppointmentError.NotFound -> stringResource(R.string.appointment_error_not_found)
    AppointmentError.BankUnavailable -> stringResource(R.string.appointment_error_bank_unavailable)
    AppointmentError.NoPhone -> stringResource(R.string.appointment_error_no_phone)
    AppointmentError.Network -> stringResource(R.string.appointment_error_network)
    AppointmentError.SessionExpired -> stringResource(R.string.appointment_error_session)
    is AppointmentError.Unknown -> stringResource(R.string.appointment_error_unknown, error.detail)
}

private fun rejectionText(reason: String?): Int = when (reason) {
    "HOLIDAY" -> R.string.appointment_error_holiday
    "BRANCH_CLOSED_THAT_DAY" -> R.string.appointment_error_branch_closed
    "OUTSIDE_BRANCH_HOURS" -> R.string.appointment_error_outside_branch
    "PAST_DAY", "PAST_TIME" -> R.string.appointment_error_past
    "NOT_A_BUSINESS_DAY", "OUTSIDE_BUSINESS_HOURS" -> R.string.appointment_error_outside_business
    "TOO_FAR_AHEAD" -> R.string.appointment_error_too_far
    "BANK_INACTIVE", "BRANCH_INACTIVE" -> R.string.appointment_error_bank_unavailable
    else -> R.string.appointment_error_rejected
}
