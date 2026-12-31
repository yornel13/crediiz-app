package com.project.vortex.callsagent.data.mapper

import com.project.vortex.callsagent.data.remote.dto.AgentSettingsResponse
import com.project.vortex.callsagent.domain.model.AgentSettings
import com.project.vortex.callsagent.domain.model.BusinessCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * Server settings → domain. A malformed entry is skipped instead of failing
 * the whole read: the backend validates them, this only guards the device.
 */
fun AgentSettingsResponse.toDomain(): AgentSettings = AgentSettings(
    businessCalendar = BusinessCalendar(
        weeklyHours = businessCalendar.weeklyHours.mapNotNull { entry ->
            runCatching {
                DayOfWeek.of(entry.weekday) to
                    BusinessCalendar.OpeningHours(LocalTime.parse(entry.open), LocalTime.parse(entry.close))
            }.getOrNull()
        }.toMap(),
        holidays = businessCalendar.holidays.mapNotNull { holiday ->
            runCatching { LocalDate.parse(holiday.date) to holiday.name }.getOrNull()
        }.toMap(),
    ),
    messageTemplates = messageTemplates,
    appointmentReportWhatsApp = appointmentReportWhatsApp?.takeIf { it.isNotBlank() },
)
