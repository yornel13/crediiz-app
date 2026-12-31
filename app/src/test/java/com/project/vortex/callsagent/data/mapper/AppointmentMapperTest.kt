package com.project.vortex.callsagent.data.mapper

import com.project.vortex.callsagent.data.remote.dto.AppointmentResponse
import com.project.vortex.callsagent.data.remote.dto.AppointmentSigningDto
import com.project.vortex.callsagent.data.remote.dto.BranchSnapshotDto
import com.project.vortex.callsagent.domain.model.AppointmentPlace
import com.project.vortex.callsagent.domain.model.AppointmentRequest
import com.project.vortex.callsagent.domain.model.AppointmentStatus
import com.project.vortex.callsagent.domain.model.SigningStatus
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppointmentMapperTest {

    private val response = AppointmentResponse(
        id = "a1", bankId = "b1", bankCode = "CREDICORP", bankName = "Credicorp Bank",
        appointmentMode = "SCHEDULED", place = "BRANCH", branchId = "br1",
        branchSnapshot = BranchSnapshotDto("Calle 50", "Panamá", "Calle 50, edificio X"),
        date = "2027-01-04", time = "14:30", startsAt = "2027-01-04T19:30:00.000Z",
        status = "APPROVED", signing = AppointmentSigningDto("NOT_SIGNED"),
        createdAt = "2027-01-01T00:00:00.000Z", updatedAt = "2027-01-01T00:00:00.000Z",
    )

    @Test
    fun `server appointment round-trips through Room into the domain, in Panama wall-clock`() {
        val appointment = response.toEntity("c1").toDomain()!!
        assertEquals("c1", appointment.clientId)
        assertEquals("Calle 50", appointment.branchName)
        assertEquals(LocalDate.of(2027, 1, 4), appointment.date)
        assertEquals(LocalTime.of(14, 30), appointment.time)
        assertEquals(AppointmentStatus.APPROVED, appointment.status)
        assertEquals(SigningStatus.NOT_SIGNED, appointment.signingStatus)
    }

    @Test
    fun `a value this build does not know is skipped, not a crash`() {
        assertNull(response.copy(status = "ARCHIVED").toEntity("c1").toDomain())
    }

    @Test
    fun `the request sends day and time as the server expects and drops blanks`() {
        val dto = AppointmentRequest(
            bankId = "b1", place = AppointmentPlace.BRANCH, branchId = "br1", externalAddress = "  ",
            date = LocalDate.of(2027, 1, 4), time = LocalTime.of(9, 0), locationNote = " ",
        ).toDto()
        assertEquals("2027-01-04", dto.date)
        assertEquals("09:00", dto.time)
        assertNull(dto.externalAddress)
        assertNull(dto.locationNote)
    }
}
