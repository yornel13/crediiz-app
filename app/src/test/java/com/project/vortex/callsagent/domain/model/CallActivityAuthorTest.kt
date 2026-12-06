package com.project.vortex.callsagent.domain.model

import com.project.vortex.callsagent.common.enums.CallOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Timeline author rule for calls: only another agent's call (history
 * inherited through a client transfer) shows its author; the agent's own
 * calls — and calls whose author is unknown — render exactly as before.
 */
class CallActivityAuthorTest {

    private fun call(agentId: String?, authorName: String?, currentAgentId: String?) = ActivityEvent.Call(
        occurredAt = Instant.EPOCH,
        agentId = agentId,
        durationSeconds = 154,
        outcome = CallOutcome.NO_ANSWER,
        authorName = authorName,
        byOtherAgent = ActivityEvent.Call.isByOtherAgent(agentId, currentAgentId),
    )

    @Test
    fun `another agent's call shows its author`() {
        val event = call(agentId = "agent-a", authorName = "Ana", currentAgentId = "agent-b")

        assertTrue(event.byOtherAgent)
        assertEquals("Ana", event.authorLabel(UNKNOWN))
    }

    @Test
    fun `the agent's own call shows no author`() {
        val event = call(agentId = "agent-b", authorName = "Beto", currentAgentId = "agent-b")

        assertFalse(event.byOtherAgent)
        assertNull(event.authorLabel(UNKNOWN))
    }

    @Test
    fun `a call with unknown author is treated as own`() {
        assertNull(call(agentId = null, authorName = null, currentAgentId = "agent-b").authorLabel(UNKNOWN))
    }

    @Test
    fun `with no session nothing is labelled`() {
        assertNull(call(agentId = "agent-a", authorName = "Ana", currentAgentId = null).authorLabel(UNKNOWN))
    }

    @Test
    fun `another agent's call without a name shows the generic label, not as own`() {
        val event = call(agentId = "agent-a", authorName = null, currentAgentId = "agent-b")

        assertTrue(event.byOtherAgent)
        assertEquals(UNKNOWN, event.authorLabel(UNKNOWN))
    }

    private companion object {
        const val UNKNOWN = "Otro agente"
    }
}
