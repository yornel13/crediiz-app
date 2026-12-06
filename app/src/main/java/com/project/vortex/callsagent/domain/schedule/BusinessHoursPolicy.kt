package com.project.vortex.callsagent.domain.schedule

import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.domain.model.BusinessCalendar
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Pure rules of the business calendar, the same as the backend's
 * `business-calendar.policy.ts`:
 *
 * - a holiday is always closed;
 * - with no weekly hours every other moment is open;
 * - otherwise the weekday must have hours and the time must be in
 *   `[open, close)`.
 *
 * Applies to follow-ups only: reminders are personal notes (design §3.2).
 */
object BusinessHoursPolicy {

    fun isWithin(
        calendar: BusinessCalendar,
        at: Instant,
        zone: ZoneId = BusinessConfig.BUSINESS_TIMEZONE,
    ): Boolean {
        val local = at.atZone(zone)
        return isWithin(calendar, local.toLocalDate(), local.toLocalTime())
    }

    fun isWithin(calendar: BusinessCalendar, date: LocalDate, time: LocalTime): Boolean {
        if (!isOpenDay(calendar, date)) return false
        val hours = calendar.weeklyHours[date.dayOfWeek] ?: return true
        return !time.isBefore(hours.open) && time.isBefore(hours.close)
    }

    /** False on a holiday or on a weekday without hours (when hours are set). */
    fun isOpenDay(calendar: BusinessCalendar, date: LocalDate): Boolean {
        if (calendar.holidays.containsKey(date)) return false
        return calendar.weeklyHours.isEmpty() || calendar.weeklyHours.containsKey(date.dayOfWeek)
    }

    /** Name of the holiday on [date], or null. */
    fun holidayName(calendar: BusinessCalendar, date: LocalDate): String? = calendar.holidays[date]

    /** Opening hours of [date]; null = the whole day (no restriction) or closed. */
    fun hoursOf(calendar: BusinessCalendar, date: LocalDate): BusinessCalendar.OpeningHours? =
        if (isOpenDay(calendar, date)) calendar.weeklyHours[date.dayOfWeek] else null

    /** Why [date]/[time] can't be used for a follow-up, or null when it can. */
    fun rejection(calendar: BusinessCalendar, date: LocalDate, time: LocalTime?): ScheduleRejection? {
        holidayName(calendar, date)?.let { return ScheduleRejection.Holiday(it) }
        if (!isOpenDay(calendar, date)) return ScheduleRejection.ClosedDay
        if (time == null) return null
        val hours = calendar.weeklyHours[date.dayOfWeek] ?: return null
        if (time.isBefore(hours.open) || !time.isBefore(hours.close)) {
            return ScheduleRejection.OutsideHours(hours.open, hours.close)
        }
        return null
    }
}

/** Why a moment is not a working one. The UI turns it into text. */
sealed interface ScheduleRejection {
    data class Holiday(val name: String) : ScheduleRejection
    data object ClosedDay : ScheduleRejection
    data class OutsideHours(val open: LocalTime, val close: LocalTime) : ScheduleRejection
}
