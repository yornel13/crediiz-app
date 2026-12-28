package com.project.vortex.callsagent.presentation.banks

import com.project.vortex.callsagent.domain.model.BusinessCalendar
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** One line of a branch's week: "Lunes 08:30 – 16:00" or closed. */
data class HoursRow(
    val day: DayOfWeek,
    val label: String,
    /** `null` = closed that day. */
    val hours: String?,
    val isToday: Boolean,
)

private val HH_MM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Pure: Monday to Saturday, plus Sunday only when the branch opens then
 * (banks rarely do; seven lines for six would be noise). Empty hours =
 * not loaded yet, so no rows: the caller shows "Horario por confirmar".
 */
fun hoursRows(
    weeklyHours: Map<DayOfWeek, BusinessCalendar.OpeningHours>,
    today: DayOfWeek,
    locale: Locale,
): List<HoursRow> {
    if (weeklyHours.isEmpty()) return emptyList()
    val days = DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY || it in weeklyHours }
    return days.map { day ->
        val opening = weeklyHours[day]
        HoursRow(
            day = day,
            label = day.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.titlecase(locale) },
            hours = opening?.let { "${it.open.format(HH_MM)} – ${it.close.format(HH_MM)}" },
            isToday = day == today,
        )
    }
}
