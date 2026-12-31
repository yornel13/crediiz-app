package com.project.vortex.callsagent.presentation.banks

import com.project.vortex.callsagent.domain.model.BusinessCalendar.OpeningHours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale

class BranchHoursTest {

    private val es = Locale.forLanguageTag("es")
    private fun hours(open: String, close: String) = OpeningHours(LocalTime.parse(open), LocalTime.parse(close))

    @Test
    fun `Monday to Saturday, closed days included, Sunday only when open`() {
        val rows = hoursRows(
            mapOf(DayOfWeek.MONDAY to hours("09:00", "17:00"), DayOfWeek.SATURDAY to hours("09:00", "12:00")),
            today = DayOfWeek.SATURDAY,
            locale = es,
        )
        assertEquals(6, rows.size)
        assertEquals("Lunes", rows.first().label)
        assertEquals("09:00 – 17:00", rows.first().hours)
        assertEquals(null, rows[1].hours)
        assertTrue(rows.last().isToday)
        assertEquals(7, hoursRows(mapOf(DayOfWeek.SUNDAY to hours("10:00", "13:00")), DayOfWeek.MONDAY, es).size)
    }

    @Test
    fun `no hours loaded gives no rows`() {
        assertTrue(hoursRows(emptyMap(), DayOfWeek.MONDAY, es).isEmpty())
    }
}
