package com.project.vortex.callsagent.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * Working hours and holidays set by the admin (`GET /settings/agent`).
 * Times are Panamá wall-clock. Empty [weeklyHours] = no hour restriction.
 */
data class BusinessCalendar(
    val weeklyHours: Map<DayOfWeek, OpeningHours>,
    val holidays: Map<LocalDate, String>,
) {
    data class OpeningHours(val open: LocalTime, val close: LocalTime)

    companion object {
        /** No restriction at all: what the app assumes until the first pull. */
        val UNRESTRICTED = BusinessCalendar(emptyMap(), emptyMap())
    }
}
