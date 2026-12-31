package com.project.vortex.callsagent.domain.appointment

import com.project.vortex.callsagent.domain.model.AppointmentMode
import com.project.vortex.callsagent.domain.model.AppointmentPlace
import com.project.vortex.callsagent.domain.model.BusinessCalendar.OpeningHours
import com.project.vortex.callsagent.domain.model.CatalogBank
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppointmentSlotsTest {

    // Monday 4 January 2027.
    private val monday = LocalDate.of(2027, 1, 4)
    private val weekdays = (1..5).associate { DayOfWeek.of(it) to OpeningHours(LocalTime.of(8, 0), LocalTime.of(10, 0)) }

    private fun bank(mode: AppointmentMode, external: Boolean) = CatalogBank(
        id = "b1", code = "B", name = "Banco", attentionNote = null, appointmentMode = mode,
        allowsExternalSigning = external, branches = emptyList(), policies = emptyList(),
        policiesUpdatedAt = null, benefits = emptyList(),
    )

    @Test
    fun `places follow the bank mode and external signing`() {
        assertEquals(listOf(AppointmentPlace.BRANCH), AppointmentSlots.placesFor(bank(AppointmentMode.SCHEDULED, false)))
        assertEquals(
            listOf(AppointmentPlace.TO_BE_DEFINED, AppointmentPlace.EXTERNAL),
            AppointmentSlots.placesFor(bank(AppointmentMode.BANK_COORDINATES, true)),
        )
    }

    @Test
    fun `walk-in branches take the day only`() {
        assertFalse(AppointmentSlots.needsTime(AppointmentPlace.BRANCH, AppointmentMode.WALK_IN))
        assertTrue(AppointmentSlots.needsTime(AppointmentPlace.EXTERNAL, AppointmentMode.WALK_IN))
        assertFalse(AppointmentSlots.needsDate(AppointmentPlace.TO_BE_DEFINED))
    }

    @Test
    fun `times are half-hour steps inside the hours, open included and close excluded`() {
        val times = AppointmentSlots.availableTimes(weekdays, monday.plusDays(1), monday, LocalTime.NOON)
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(8, 30), LocalTime.of(9, 0), LocalTime.of(9, 30)), times)
    }

    @Test
    fun `past times of today are not offered and a closed day has none`() {
        assertEquals(
            listOf(LocalTime.of(9, 30)),
            AppointmentSlots.availableTimes(weekdays, monday, monday, LocalTime.of(9, 0)),
        )
        assertTrue(AppointmentSlots.availableTimes(weekdays, monday.plusDays(5), monday, LocalTime.NOON).isEmpty())
    }

    @Test
    fun `no hours loaded offers the default range every day`() {
        val times = AppointmentSlots.availableTimes(emptyMap(), monday.plusDays(6), monday, LocalTime.NOON)
        assertEquals(LocalTime.of(7, 0), times.first())
        assertEquals(LocalTime.of(18, 30), times.last())
        val days = AppointmentSlots.availableDays(emptyMap(), emptySet(), monday, LocalTime.NOON, withTime = false)
        assertEquals(AppointmentSlots.HORIZON_DAYS.toInt(), days.size)
    }

    @Test
    fun `days skip closed weekdays, holidays and a today with no time left`() {
        val holiday = monday.plusDays(2)
        val days = AppointmentSlots.availableDays(weekdays, setOf(holiday), monday, LocalTime.of(11, 0), withTime = true)
        assertFalse(monday in days)
        assertFalse(holiday in days)
        assertFalse(monday.plusDays(5) in days) // Saturday
        assertTrue(monday.plusDays(1) in days)
        // Walk-in: today still counts, there is no time to run out of.
        assertTrue(monday in AppointmentSlots.availableDays(weekdays, emptySet(), monday, LocalTime.of(11, 0), withTime = false))
    }
}
