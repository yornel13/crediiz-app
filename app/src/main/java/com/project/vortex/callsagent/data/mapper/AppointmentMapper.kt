package com.project.vortex.callsagent.data.mapper

import com.project.vortex.callsagent.data.local.entity.AppointmentEntity
import com.project.vortex.callsagent.data.remote.dto.AppointmentMessagesDto
import com.project.vortex.callsagent.data.remote.dto.AppointmentResponse
import com.project.vortex.callsagent.data.remote.dto.ScheduleAppointmentDto
import com.project.vortex.callsagent.domain.model.Appointment
import com.project.vortex.callsagent.domain.model.AppointmentMessages
import com.project.vortex.callsagent.domain.model.AppointmentMode
import com.project.vortex.callsagent.domain.model.AppointmentPlace
import com.project.vortex.callsagent.domain.model.AppointmentRequest
import com.project.vortex.callsagent.domain.model.AppointmentStatus
import com.project.vortex.callsagent.domain.model.SigningStatus
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val HH_MM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun AppointmentResponse.toEntity(clientId: String): AppointmentEntity = AppointmentEntity(
    clientId = clientId,
    id = id,
    bankId = bankId,
    bankCode = bankCode,
    bankName = bankName,
    appointmentMode = appointmentMode,
    place = place,
    branchId = branchId,
    branchName = branchSnapshot?.name,
    branchCity = branchSnapshot?.city,
    branchAddress = branchSnapshot?.address,
    externalAddress = externalAddress,
    locationNote = locationNote,
    date = date,
    time = time,
    startsAt = startsAt.toInstantOrNull(),
    status = status,
    declineReason = declineReason,
    signingStatus = signing.status,
    createdAt = createdAt.toInstant(),
    updatedAt = updatedAt.toInstant(),
)

/**
 * Entity → domain. `null` when a stored value is one this build does not know
 * (a newer server): the row is skipped instead of crashing the screen.
 */
fun AppointmentEntity.toDomain(): Appointment? = runCatching {
    Appointment(
        id = id,
        clientId = clientId,
        bankId = bankId,
        bankCode = bankCode,
        bankName = bankName,
        appointmentMode = AppointmentMode.valueOf(appointmentMode),
        place = AppointmentPlace.valueOf(place),
        branchId = branchId,
        branchName = branchName,
        branchCity = branchCity,
        branchAddress = branchAddress,
        externalAddress = externalAddress,
        locationNote = locationNote,
        date = date?.let(LocalDate::parse),
        time = time?.let { LocalTime.parse(it, HH_MM) },
        startsAt = startsAt,
        status = AppointmentStatus.valueOf(status),
        declineReason = declineReason,
        signingStatus = SigningStatus.valueOf(signingStatus),
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}.getOrNull()

fun AppointmentMessagesDto.toDomain(): AppointmentMessages = AppointmentMessages(
    confirmation = confirmation,
    reminder = reminder,
    report = report,
    reportWhatsApp = reportWhatsApp?.takeIf { it.isNotBlank() },
)

fun AppointmentRequest.toDto(): ScheduleAppointmentDto = ScheduleAppointmentDto(
    bankId = bankId,
    place = place.name,
    branchId = branchId,
    externalAddress = externalAddress?.trim()?.takeIf { it.isNotEmpty() },
    date = date?.toString(),
    time = time?.format(HH_MM),
    locationNote = locationNote?.trim()?.takeIf { it.isNotEmpty() },
)
