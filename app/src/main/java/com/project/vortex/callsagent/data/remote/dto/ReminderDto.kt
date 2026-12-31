package com.project.vortex.callsagent.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/** `GET /reminders/mine` row. `client` is null for a free reminder or a client the agent no longer holds. */
@JsonClass(generateAdapter = true)
data class ReminderResponse(
    @Json(name = "_id") val id: String,
    val mobileSyncId: String,
    val note: String,
    val scheduledAt: String,
    val status: String,
    val doneAt: String?,
    val cancelledAt: String?,
    val cancelReason: String?,
    val deviceCreatedAt: String,
    val deviceUpdatedAt: String,
    val client: ReminderClientRef?,
)

@JsonClass(generateAdapter = true)
data class ReminderClientRef(
    @Json(name = "_id") val id: String,
    val name: String,
    val phone: String,
)

/** `GET /settings/agent`. */
@JsonClass(generateAdapter = true)
data class AgentSettingsResponse(
    val businessCalendar: BusinessCalendarDto,
    val messageTemplates: Map<String, String>,
    /** WhatsApp for appointment reports; `null` = no report button. */
    val appointmentReportWhatsApp: String? = null,
)

@JsonClass(generateAdapter = true)
data class BusinessCalendarDto(
    val weeklyHours: List<WeeklyHoursDto>,
    val holidays: List<HolidayDto>,
)

@JsonClass(generateAdapter = true)
data class WeeklyHoursDto(
    /** ISO weekday: 1 = Monday … 7 = Sunday. */
    val weekday: Int,
    /** `HH:mm`. */
    val open: String,
    val close: String,
)

@JsonClass(generateAdapter = true)
data class HolidayDto(
    /** `YYYY-MM-DD`. */
    val date: String,
    val name: String,
)
