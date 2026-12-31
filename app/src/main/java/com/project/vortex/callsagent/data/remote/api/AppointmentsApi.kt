package com.project.vortex.callsagent.data.remote.api

import com.project.vortex.callsagent.data.remote.dto.ApiEnvelope
import com.project.vortex.callsagent.data.remote.dto.AppointmentMessagesDto
import com.project.vortex.callsagent.data.remote.dto.AppointmentResponse
import com.project.vortex.callsagent.data.remote.dto.LocationNoteDto
import com.project.vortex.callsagent.data.remote.dto.ScheduleAppointmentDto
import com.project.vortex.callsagent.data.remote.dto.ScheduledAppointmentResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Agent appointment actions (Fase 2, punto 3). All online (decision D1): the
 * server validates against the live catalog and answers on the spot.
 */
interface AppointmentsApi {

    /** Schedules; replaces the client's active appointment, if any. */
    @POST("clients/{id}/appointments")
    suspend fun schedule(
        @Path("id") clientId: String,
        @Body body: ScheduleAppointmentDto,
    ): ApiEnvelope<ScheduledAppointmentResponse>

    @PATCH("appointments/{id}/location-note")
    suspend fun updateLocationNote(
        @Path("id") appointmentId: String,
        @Body body: LocationNoteDto,
    ): ApiEnvelope<AppointmentResponse>

    /** The client goes back to Interesado. */
    @POST("appointments/{id}/cancel")
    suspend fun cancel(@Path("id") appointmentId: String): ApiEnvelope<AppointmentResponse>

    /** RF-09: signed, pending the admin's confirmation. */
    @POST("appointments/{id}/signed")
    suspend fun markSigned(@Path("id") appointmentId: String): ApiEnvelope<AppointmentResponse>

    @GET("appointments/{id}/messages")
    suspend fun messages(@Path("id") appointmentId: String): ApiEnvelope<AppointmentMessagesDto>
}
