package com.project.vortex.callsagent.presentation.reminders

import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.domain.model.Reminder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which cancellation label a reminder gets: a client transfer has its own
 * ("Cancelado: cliente traspasado"); any other server reason keeps the
 * reassignment one; the agent's own cancel is a plain "Cancelado".
 */
class ReminderCancelReasonTest {

    private fun cancelled(reason: String?) =
        reminder("r", "2026-12-01T15:00:00Z", status = ReminderStatus.CANCELLED).copy(cancelReason = reason)

    @Test
    fun `a transfer cancel is recognised as such`() {
        val r = cancelled(Reminder.CANCEL_REASON_CLIENT_TRANSFERRED)

        assertTrue(r.cancelledByTransfer)
        assertTrue(r.cancelledByServer)
    }

    @Test
    fun `other server reasons keep the reassignment label`() {
        val r = cancelled("CLIENT_REASSIGNED")

        assertFalse(r.cancelledByTransfer)
        assertTrue(r.cancelledByServer)
    }

    @Test
    fun `the agent's own cancel is neither`() {
        val r = cancelled(Reminder.CANCEL_REASON_AGENT)

        assertFalse(r.cancelledByTransfer)
        assertFalse(r.cancelledByServer)
    }

    @Test
    fun `a pending reminder with a stale reason is not cancelled`() {
        val r = reminder("r", "2026-12-01T15:00:00Z").copy(
            cancelReason = Reminder.CANCEL_REASON_CLIENT_TRANSFERRED,
        )

        assertFalse(r.cancelledByTransfer)
    }
}
