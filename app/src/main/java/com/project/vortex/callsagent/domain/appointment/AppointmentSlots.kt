package com.project.vortex.callsagent.domain.appointment

import com.project.vortex.callsagent.domain.model.AppointmentMode
import com.project.vortex.callsagent.domain.model.AppointmentPlace
import com.project.vortex.callsagent.domain.model.BusinessCalendar
import com.project.vortex.callsagent.domain.model.CatalogBank
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * Pure mirror of the server's schedule rules (calls-core
 * `appointment-schedule.policy.ts`) used to build the pickers: the server
 * still validates, this only avoids offering what it would reject. Every day
 * and time is Panama wall-clock, whatever the tablet's own zone.
 */
object AppointmentSlots {

    /** Step of the time picker. */
    const val STEP_MINUTES = 30L

    /** How far ahead the day picker goes. */
    const val HORIZON_DAYS = 60L

    /** Range offered when no hours are loaded (the server accepts any time then). */
    private val DEFAULT_OPEN: LocalTime = LocalTime.of(7, 0)
    private val DEFAULT_CLOSE: LocalTime = LocalTime.of(19, 0)

    /** Places the agent may pick for [bank], in display order. */
    fun placesFor(bank: CatalogBank): List<AppointmentPlace> = buildList {
        add(
            if (bank.appointmentMode == AppointmentMode.BANK_COORDINATES) AppointmentPlace.TO_BE_DEFINED
            else AppointmentPlace.BRANCH,
        )
        if (bank.allowsExternalSigning) add(AppointmentPlace.EXTERNAL)
    }

    fun needsDate(place: AppointmentPlace): Boolean = place != AppointmentPlace.TO_BE_DEFINED

    fun needsTime(place: AppointmentPlace, mode: AppointmentMode): Boolean = when (place) {
        AppointmentPlace.TO_BE_DEFINED -> false
        AppointmentPlace.EXTERNAL -> true
        AppointmentPlace.BRANCH -> mode != AppointmentMode.WALK_IN
    }

    /**
     * Days from [today] on (for [HORIZON_DAYS]) that open under [hours] (empty =
     * every day) and are not Crediiz holidays. Today stays only while a time
     * slot is still ahead, when [withTime].
     */
    fun availableDays(
        hours: Map<DayOfWeek, BusinessCalendar.OpeningHours>,
        holidays: Set<LocalDate>,
        today: LocalDate,
        now: LocalTime,
        withTime: Boolean,
    ): List<LocalDate> = (0 until HORIZON_DAYS).map { today.plusDays(it) }.filter { day ->
        val opens = hours.isEmpty() || day.dayOfWeek in hours
        val stillPossibleToday = day != today || !withTime || availableTimes(hours, day, today, now).isNotEmpty()
        opens && day !in holidays && stillPossibleToday
    }

    /**
     * Start times of [day] in [STEP_MINUTES] steps inside [hours] (`open` ≤ t
     * < `close`, like the server); past times are dropped when [day] is today.
     */
    fun availableTimes(
        hours: Map<DayOfWeek, BusinessCalendar.OpeningHours>,
        day: LocalDate,
        today: LocalDate,
        now: LocalTime,
    ): List<LocalTime> {
        val window = if (hours.isEmpty()) {
            BusinessCalendar.OpeningHours(DEFAULT_OPEN, DEFAULT_CLOSE)
        } else {
            hours[day.dayOfWeek] ?: return emptyList()
        }
        return generateSequence(window.open) { previous ->
            previous.plusMinutes(STEP_MINUTES).takeIf { it.isAfter(previous) }
        }
            .takeWhile { it.isBefore(window.close) }
            .filter { day != today || it.isAfter(now) }
            .toList()
    }
}
