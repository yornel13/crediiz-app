package com.project.vortex.callsagent.domain.repository

import com.project.vortex.callsagent.domain.error.AppointmentError
import com.project.vortex.callsagent.domain.model.Appointment
import com.project.vortex.callsagent.domain.model.AppointmentMessages
import com.project.vortex.callsagent.domain.model.AppointmentRequest
import com.project.vortex.callsagent.domain.model.ScheduledAppointment
import com.project.vortex.callsagent.domain.result.OperationResult
import kotlinx.coroutines.flow.Flow

/**
 * The client's current appointment. Reads come from Room (filled by the
 * assigned pull); every write is online (D1) and mirrors the server's answer.
 */
interface AppointmentRepository {

    fun observeForClient(clientId: String): Flow<Appointment?>

    /** Every current appointment on the device, by client id. */
    fun observeAll(): Flow<Map<String, Appointment>>

    suspend fun schedule(
        clientId: String,
        request: AppointmentRequest,
    ): OperationResult<ScheduledAppointment, AppointmentError>

    suspend fun updateLocationNote(
        appointment: Appointment,
        note: String,
    ): OperationResult<Appointment, AppointmentError>

    /** The client goes back to Interesado. */
    suspend fun cancel(appointment: Appointment): OperationResult<Unit, AppointmentError>

    /** RF-09: signed, pending the admin's confirmation. */
    suspend fun markSigned(appointment: Appointment): OperationResult<Appointment, AppointmentError>

    suspend fun messages(appointmentId: String): OperationResult<AppointmentMessages, AppointmentError>
}
