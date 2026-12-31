package com.project.vortex.callsagent.presentation.agenda

import com.project.vortex.callsagent.common.enums.ClientStatus
import com.project.vortex.callsagent.domain.model.Appointment
import com.project.vortex.callsagent.domain.model.AppointmentMode
import com.project.vortex.callsagent.domain.model.AppointmentPlace
import com.project.vortex.callsagent.domain.model.AppointmentStatus
import com.project.vortex.callsagent.domain.model.Client
import com.project.vortex.callsagent.domain.model.SigningStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class CitedAgendaTest {

    private fun client(id: String) = Client(
        id = id, name = id, phone = "6000", cedula = null, ssNumber = null, salary = null,
        status = ClientStatus.CITED, removalReason = null, assignedTo = null, assignedAt = null,
        callAttempts = 0, lastCalledAt = null, lastOutcome = null, lastNote = null, queueOrder = 0,
        extraData = emptyMap(), quotation = null,
    )

    private fun appointment(
        clientId: String,
        date: LocalDate?,
        time: LocalTime? = null,
        status: AppointmentStatus = AppointmentStatus.PENDING_APPROVAL,
        signing: SigningStatus = SigningStatus.NOT_SIGNED,
    ) = Appointment(
        id = "a-$clientId", clientId = clientId, bankId = "b", bankCode = "B", bankName = "Banco",
        appointmentMode = AppointmentMode.SCHEDULED, place = AppointmentPlace.BRANCH, branchId = null,
        branchName = null, branchCity = null, branchAddress = null, externalAddress = null,
        locationNote = null, date = date, time = time, startsAt = null, status = status,
        declineReason = null, signingStatus = signing, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    )

    @Test
    fun `dated first by day and time, then coordinated, then declined or missing, signed ones leave`() {
        val day = LocalDate.of(2027, 1, 4)
        val clients = listOf("late", "early", "tbd", "declined", "missing", "signed").map(::client)
        val appointments = listOf(
            appointment("late", day, LocalTime.of(15, 0)),
            appointment("early", day, LocalTime.of(9, 0)),
            appointment("tbd", null),
            appointment("declined", day.minusDays(1), status = AppointmentStatus.DECLINED),
            appointment("signed", day, LocalTime.of(8, 0), signing = SigningStatus.SIGNED_PENDING),
        ).associateBy { it.clientId }

        val order = buildCitedAgenda(clients, appointments).map { it.client.id }

        assertEquals(listOf("early", "late", "tbd", "declined", "missing"), order)
    }
}
