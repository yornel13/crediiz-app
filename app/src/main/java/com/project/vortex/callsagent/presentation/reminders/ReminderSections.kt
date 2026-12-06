package com.project.vortex.callsagent.presentation.reminders

import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.domain.model.Reminder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Buckets of the reminders list, rendered in declaration order. */
enum class ReminderSection { OVERDUE, TODAY, UPCOMING }

/**
 * Pure: PENDING reminders grouped as "Vencidos" (time already passed),
 * "Hoy" (later today) and "Próximos días". Done and cancelled ones are not
 * in the list: the calendar shows them on their day. Empty buckets are
 * omitted.
 */
fun buildReminderSections(
    reminders: List<Reminder>,
    now: Instant,
    zone: ZoneId,
): Map<ReminderSection, List<Reminder>> {
    val today = now.atZone(zone).toLocalDate()
    val grouped = reminders
        .filter { it.status == ReminderStatus.PENDING }
        .sortedBy { it.scheduledAt }
        .groupBy { reminder ->
            when {
                reminder.isOverdue(now) -> ReminderSection.OVERDUE
                reminder.scheduledAt.atZone(zone).toLocalDate() == today -> ReminderSection.TODAY
                else -> ReminderSection.UPCOMING
            }
        }
    return ReminderSection.entries
        .mapNotNull { section -> grouped[section]?.let { section to it } }
        .toMap(linkedMapOf())
}

/** Pure: days (business clock) that have at least one PENDING reminder. */
fun daysWithPendingReminders(reminders: List<Reminder>, zone: ZoneId): Set<LocalDate> =
    reminders
        .filter { it.status == ReminderStatus.PENDING }
        .mapTo(mutableSetOf()) { it.scheduledAt.atZone(zone).toLocalDate() }

/** Pure: every reminder (any status) of [date], by time. */
fun remindersOn(reminders: List<Reminder>, date: LocalDate, zone: ZoneId): List<Reminder> =
    reminders
        .filter { it.scheduledAt.atZone(zone).toLocalDate() == date }
        .sortedBy { it.scheduledAt }
