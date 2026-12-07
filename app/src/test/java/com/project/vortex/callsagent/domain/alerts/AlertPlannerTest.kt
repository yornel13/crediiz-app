package com.project.vortex.callsagent.domain.alerts

import com.project.vortex.callsagent.common.enums.FollowUpStatus
import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.domain.model.FollowUp
import com.project.vortex.callsagent.presentation.reminders.reminder
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class AlertPlannerTest {
    private val now = Instant.parse("2026-12-07T15:00:00Z")

    private fun followUp(id: String, at: String, status: FollowUpStatus = FollowUpStatus.PENDING) = FollowUp(
        mobileSyncId = id,
        clientId = "c-$id",
        clientName = "Cliente $id",
        clientPhone = null,
        interactionMobileSyncId = null,
        scheduledAt = Instant.parse(at),
        reason = "llamar",
        status = status,
        completedAt = null,
        deviceCreatedAt = Instant.EPOCH,
        syncStatus = SyncStatus.SYNCED,
        completionSyncStatus = SyncStatus.SYNCED,
    )

    @Test
    fun `plans only future pending items, at the exact time, ordered`() {
        val plan = AlertPlanner.plan(
            followUps = listOf(
                followUp("past", "2026-12-07T14:00:00Z"),
                followUp("next", "2026-12-07T18:00:00Z"),
                followUp("done", "2026-12-07T19:00:00Z", FollowUpStatus.COMPLETED),
            ),
            reminders = listOf(
                reminder("soon", "2026-12-07T16:00:00Z"),
                reminder("cancelled", "2026-12-07T17:00:00Z", ReminderStatus.CANCELLED),
            ),
            now = now,
        )
        assertEquals(listOf("rm:soon", "fu:next"), plan.map { it.key })
        assertEquals(Instant.parse("2026-12-07T16:00:00Z"), plan.first().triggerAt)
        assertEquals(AlertKind.FOLLOW_UP, plan.last().kind)
        assertEquals("c-next", plan.last().clientId)
    }

    @Test
    fun `stale keys are the previous ones no longer planned`() {
        val plan = AlertPlanner.plan(emptyList(), listOf(reminder("keep", "2026-12-08T15:00:00Z")), now)
        assertEquals(setOf("fu:gone"), AlertPlanner.stale(setOf("rm:keep", "fu:gone"), plan))
    }
}
