package com.project.vortex.callsagent.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Lifecycle of an appointment, as the server reports it (Fase 2, punto 3). */
enum class AppointmentStatus {
    PENDING_APPROVAL,
    APPROVED,
    DECLINED,
    REPLACED,
    CANCELLED,

    /** The admin confirmed the signing: the client was converted (terminal). */
    COMPLETED,
    ;

    val isActive: Boolean get() = this == PENDING_APPROVAL || this == APPROVED
}

/** Where the client signs. */
enum class AppointmentPlace {
    /** A branch of the bank. */
    BRANCH,

    /** At home or work ("firma externa"). */
    EXTERNAL,

    /** The bank sets it with the client (BANK_COORDINATES banks). */
    TO_BE_DEFINED,
}

/** RF-09: the agent marks it, the admin confirms it. */
enum class SigningStatus { NOT_SIGNED, SIGNED_PENDING, SIGNED }

/**
 * The client's current appointment (`currentAppointment` of the assigned
 * pull): the active one, or the last declined one not redone yet. [date] and
 * [time] are Panama wall-clock, as the server stores them.
 */
data class Appointment(
    val id: String,
    val clientId: String,
    val bankId: String,
    val bankCode: String,
    val bankName: String,
    val appointmentMode: AppointmentMode,
    val place: AppointmentPlace,
    val branchId: String?,
    val branchName: String?,
    val branchCity: String?,
    val branchAddress: String?,
    val externalAddress: String?,
    val locationNote: String?,
    val date: LocalDate?,
    val time: LocalTime?,
    val startsAt: Instant?,
    val status: AppointmentStatus,
    val declineReason: String?,
    val signingStatus: SigningStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** Still the agent's to work: active and not marked as signed. */
    val isOpenForAgent: Boolean get() = status.isActive && signingStatus == SigningStatus.NOT_SIGNED
}

/** What the agent asks the server to schedule. Times are Panama wall-clock. */
data class AppointmentRequest(
    val bankId: String,
    val place: AppointmentPlace,
    val branchId: String?,
    val externalAddress: String?,
    val date: LocalDate?,
    val time: LocalTime?,
    val locationNote: String?,
)

/** Texts built by the server, ready to send by WhatsApp. */
data class AppointmentMessages(
    val confirmation: String,
    val reminder: String,
    val report: String,
    /** Digits with country code; `null` = no report button. */
    val reportWhatsApp: String?,
)

/** Result of scheduling: the new appointment and its texts. */
data class ScheduledAppointment(
    val appointment: Appointment,
    val messages: AppointmentMessages,
)
