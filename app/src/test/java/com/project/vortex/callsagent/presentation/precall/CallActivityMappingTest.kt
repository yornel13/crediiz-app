package com.project.vortex.callsagent.presentation.precall

import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.domain.model.Interaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** How PreCall turns a stored call into a timeline event for the logged-in agent. */
class CallActivityMappingTest {

    private val at: Instant = Instant.parse("2026-11-01T09:00:00Z")

    private fun call(agentId: String?, agentName: String?) = Interaction(
        mobileSyncId = "call",
        clientId = "client",
        callStartedAt = at,
        callEndedAt = at.plusSeconds(154),
        durationSeconds = 154,
        outcome = CallOutcome.INTERESTED,
        disconnectCause = null,
        deviceCreatedAt = at,
        syncStatus = SyncStatus.SYNCED,
        agentId = agentId,
        agentName = agentName,
    )

    @Test
    fun `a call inherited from another agent carries its author and is marked as other`() {
        val event = call(agentId = "agent-a", agentName = "Ana").toCallEvent(currentAgentId = "agent-b")

        assertEquals(at, event.occurredAt)
        assertEquals("agent-a", event.agentId)
        assertEquals("Ana", event.authorName)
        assertEquals(154, event.durationSeconds)
        assertEquals(CallOutcome.INTERESTED, event.outcome)
        assertTrue(event.byOtherAgent)
    }

    @Test
    fun `the agent's own call is not marked as other`() {
        assertFalse(call(agentId = "agent-b", agentName = "Beto").toCallEvent("agent-b").byOtherAgent)
    }

    @Test
    fun `a call without author is not marked as other`() {
        assertFalse(call(agentId = null, agentName = null).toCallEvent("agent-b").byOtherAgent)
    }
}
