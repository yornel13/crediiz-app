package com.project.vortex.callsagent.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/** The branch as it was told to the client. */
@JsonClass(generateAdapter = true)
data class BranchSnapshotDto(
    val name: String,
    val city: String,
    val address: String,
)

@JsonClass(generateAdapter = true)
data class AppointmentSigningDto(
    val status: String,
    val markedAt: String? = null,
)

/**
 * The agent's view of an appointment: `currentAppointment` of the assigned
 * pull and the answer of every agent action. Enums stay strings; the mapper
 * drops a row with a value this build does not know.
 */
@JsonClass(generateAdapter = true)
data class AppointmentResponse(
    @Json(name = "_id") val id: String,
    val bankId: String,
    val bankCode: String,
    val bankName: String,
    val appointmentMode: String,
    val place: String,
    val branchId: String? = null,
    val branchSnapshot: BranchSnapshotDto? = null,
    val externalAddress: String? = null,
    val locationNote: String? = null,
    /** `YYYY-MM-DD`, Panama. */
    val date: String? = null,
    /** `HH:mm`, Panama. */
    val time: String? = null,
    val startsAt: String? = null,
    val status: String,
    val declineReason: String? = null,
    val signing: AppointmentSigningDto,
    val createdAt: String,
    val updatedAt: String,
)

/** Body of `POST /clients/:id/appointments`. */
@JsonClass(generateAdapter = true)
data class ScheduleAppointmentDto(
    val bankId: String,
    val place: String,
    val branchId: String? = null,
    val externalAddress: String? = null,
    val date: String? = null,
    val time: String? = null,
    val locationNote: String? = null,
)

@JsonClass(generateAdapter = true)
data class AppointmentMessagesDto(
    val confirmation: String,
    val reminder: String,
    val report: String,
    val reportWhatsApp: String? = null,
)

@JsonClass(generateAdapter = true)
data class ScheduledAppointmentResponse(
    val appointment: AppointmentResponse,
    val messages: AppointmentMessagesDto,
)

/**
 * Body of `PATCH /appointments/:id/location-note`. Always a string: Moshi
 * drops nulls, and the server stores a blank one as "no note".
 */
@JsonClass(generateAdapter = true)
data class LocationNoteDto(
    val locationNote: String,
)
