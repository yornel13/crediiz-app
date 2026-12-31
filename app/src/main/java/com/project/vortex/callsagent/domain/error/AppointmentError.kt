package com.project.vortex.callsagent.domain.error

/**
 * Typed failures of the appointment actions. Mapped from the Problem Details
 * `code` in [com.project.vortex.callsagent.data.error.ErrorMapper.toAppointmentError].
 */
sealed interface AppointmentError {

    /**
     * `APPOINTMENT_OUTSIDE_HOURS` / `APPOINTMENT_INVALID_FOR_MODE`: the server
     * rejected place, day or time. [reason] is the rule (`HOLIDAY`,
     * `OUTSIDE_BRANCH_HOURS`, …) or `null` when it did not say.
     */
    data class Rejected(val reason: String?) : AppointmentError

    /** `CLIENT_NOT_ELIGIBLE_FOR_APPOINTMENT`: the client is not Interesado or Citado. */
    data object NotEligible : AppointmentError

    /** `APPOINTMENT_NOT_EDITABLE`: no longer active, or already signed. */
    data object NotEditable : AppointmentError

    /** `CLIENT_NOT_ASSIGNED`: the client left this agent. */
    data object NotAssigned : AppointmentError

    /** `APPOINTMENT_NOT_FOUND` / client not found. */
    data object NotFound : AppointmentError

    /** `BANK_NOT_FOUND`: the cached catalog still lists a bank that is gone. */
    data object BankUnavailable : AppointmentError

    /** No number to open WhatsApp with (client without phone, or no report number). */
    data object NoPhone : AppointmentError

    /** No connection: every appointment action is online (D1). */
    data object Network : AppointmentError

    data object SessionExpired : AppointmentError

    data class Unknown(val code: String, val detail: String) : AppointmentError
}
