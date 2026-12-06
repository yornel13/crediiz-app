package com.project.vortex.callsagent.domain.schedule

import com.project.vortex.callsagent.domain.model.BusinessCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class BusinessHoursPolicyTest {
    private val hours = BusinessCalendar.OpeningHours(LocalTime.of(8, 0), LocalTime.of(17, 0))
    private val calendar = BusinessCalendar(
        weeklyHours = listOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        ).associateWith { hours },
        holidays = mapOf(LocalDate.of(2026, 12, 8) to "Día de las Madres"),
    )
    private val monday = LocalDate.of(2026, 12, 7)

    @Test
    fun `empty calendar never restricts`() {
        assertTrue(BusinessHoursPolicy.isWithin(BusinessCalendar.UNRESTRICTED, monday.plusDays(6), LocalTime.of(3, 0)))
        assertNull(BusinessHoursPolicy.rejection(BusinessCalendar.UNRESTRICTED, monday, LocalTime.MIDNIGHT))
    }

    @Test
    fun `open hours are half-open`() {
        assertTrue(BusinessHoursPolicy.isWithin(calendar, monday, LocalTime.of(8, 0)))
        assertTrue(BusinessHoursPolicy.isWithin(calendar, monday, LocalTime.of(16, 59)))
        assertFalse(BusinessHoursPolicy.isWithin(calendar, monday, LocalTime.of(17, 0)))
        assertFalse(BusinessHoursPolicy.isWithin(calendar, monday, LocalTime.of(7, 59)))
    }

    @Test
    fun `holiday and weekend are closed`() {
        assertEquals(
            ScheduleRejection.Holiday("Día de las Madres"),
            BusinessHoursPolicy.rejection(calendar, monday.plusDays(1), LocalTime.of(10, 0)),
        )
        assertEquals(ScheduleRejection.ClosedDay, BusinessHoursPolicy.rejection(calendar, monday.plusDays(5), null))
    }

    @Test
    fun `outside hours reports the window, a day alone is accepted`() {
        assertEquals(
            ScheduleRejection.OutsideHours(hours.open, hours.close),
            BusinessHoursPolicy.rejection(calendar, monday, LocalTime.of(18, 0)),
        )
        assertNull(BusinessHoursPolicy.rejection(calendar, monday, null))
    }

    @Test
    fun `instant is read on the Panama clock`() {
        // 22:00 UTC = 17:00 Panama → closed; 21:59 UTC = 16:59 → open.
        assertFalse(BusinessHoursPolicy.isWithin(calendar, Instant.parse("2026-12-07T22:00:00Z")))
        assertTrue(BusinessHoursPolicy.isWithin(calendar, Instant.parse("2026-12-07T21:59:00Z")))
    }
}
