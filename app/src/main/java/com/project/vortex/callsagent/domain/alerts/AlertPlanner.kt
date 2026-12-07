package com.project.vortex.callsagent.domain.alerts

import com.project.vortex.callsagent.common.enums.FollowUpStatus
import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.domain.model.FollowUp
import com.project.vortex.callsagent.domain.model.Reminder
import java.time.Instant

enum class AlertKind { FOLLOW_UP, REMINDER }

/**
 * One local alert to fire at [triggerAt]. [key] is stable per source row, so
 * re-planning after an edit replaces the alarm instead of adding a second.
 */
data class PlannedAlert(
    val key: String,
    val kind: AlertKind,
    val triggerAt: Instant,
    val clientId: String?,
    val clientName: String?,
    val body: String,
)

/**
 * Pure: what should ring. Only PENDING rows strictly in the future, at the
 * exact scheduled time (decision B7). Past items are already visible as
 * "vencidos" in the Agenda; ringing for them on every re-plan would spam.
 */
object AlertPlanner {
    const val FOLLOW_UP_PREFIX = "fu:"
    const val REMINDER_PREFIX = "rm:"

    fun plan(followUps: List<FollowUp>, reminders: List<Reminder>, now: Instant): List<PlannedAlert> {
        val forFollowUps = followUps
            .filter { it.status == FollowUpStatus.PENDING && it.scheduledAt.isAfter(now) }
            .map {
                PlannedAlert(
                    key = FOLLOW_UP_PREFIX + it.mobileSyncId,
                    kind = AlertKind.FOLLOW_UP,
                    triggerAt = it.scheduledAt,
                    clientId = it.clientId,
                    clientName = it.clientName,
                    body = it.reason,
                )
            }
        val forReminders = reminders
            .filter { it.status == ReminderStatus.PENDING && it.scheduledAt.isAfter(now) }
            .map {
                PlannedAlert(
                    key = REMINDER_PREFIX + it.mobileSyncId,
                    kind = AlertKind.REMINDER,
                    triggerAt = it.scheduledAt,
                    clientId = it.clientId,
                    clientName = it.clientName,
                    body = it.note,
                )
            }
        return (forFollowUps + forReminders).sortedBy { it.triggerAt }
    }

    /** Keys that were scheduled before and are no longer wanted. */
    fun stale(previous: Set<String>, planned: List<PlannedAlert>): Set<String> =
        previous - planned.mapTo(mutableSetOf()) { it.key }
}
