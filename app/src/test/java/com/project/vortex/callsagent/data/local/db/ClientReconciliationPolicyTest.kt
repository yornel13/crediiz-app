package com.project.vortex.callsagent.data.local.db

import com.project.vortex.callsagent.data.local.entity.ClientEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Contract of [ClientReconciliationPolicy] — the decision behind
 * `ClientDao.replaceAllAssigned`:
 *  - which per-agent attempt count is stored (server vs max(server, local)),
 *  - which cycle is stored (and at which precision),
 *  - which local clients left the assigned set,
 *  - how the single-client writers keep the device-owned columns.
 */
class ClientReconciliationPolicyTest {

    private val cycle1: Instant = Instant.parse("2026-11-01T10:00:00Z")
    private val cycle2: Instant = Instant.parse("2026-11-10T15:30:00Z")

    private fun local(id: String, attempts: Int = 0, cycle: Instant? = null) =
        LocalClientCycleState(id = id, agentCallAttempts = attempts, cycleStartedAt = cycle)

    private fun reconcile(
        local: List<LocalClientCycleState>,
        incoming: List<ClientEntity>,
        unsentCalls: Set<String> = emptySet(),
    ) = ClientReconciliationPolicy.reconcile(local, incoming, unsentCalls)

    // ─── New on the device ──────────────────────────────────────────────────

    @Test
    fun `client new on the device takes the server attempts`() {
        val plan = reconcile(
            local = emptyList(),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 3)),
        )

        assertEquals(3, plan.clientsToUpsert.single().agentCallAttempts)
        assertNull(plan.clientsToUpsert.single().cycleStartedAt)
        assertTrue(plan.departedClientIds.isEmpty())
    }

    @Test
    fun `client new on the device stores the cycle it arrives with`() {
        // Leftover unsent calls of a client the agent lost and got back must
        // not resurrect an attempt count for a row that is not on the device.
        val plan = reconcile(
            local = emptyList(),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycle1)),
            unsentCalls = setOf("a"),
        )

        assertEquals(0, plan.clientsToUpsert.single().agentCallAttempts)
        assertEquals(cycle1, plan.clientsToUpsert.single().cycleStartedAt)
    }

    // ─── Same cycle, a call still waiting to be pushed → max ────────────────

    @Test
    fun `unsent call keeps the higher local attempts`() {
        val plan = reconcile(
            local = listOf(local("a", attempts = 2)),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 0)),
            unsentCalls = setOf("a"),
        )

        assertEquals(2, plan.clientsToUpsert.single().agentCallAttempts)
    }

    @Test
    fun `unsent call still takes the server attempts when they are higher`() {
        val plan = reconcile(
            local = listOf(local("a", attempts = 1)),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 4)),
            unsentCalls = setOf("a"),
        )

        assertEquals(4, plan.clientsToUpsert.single().agentCallAttempts)
    }

    @Test
    fun `unsent call inside a dated cycle keeps the higher local attempts`() {
        val plan = reconcile(
            local = listOf(local("a", attempts = 2, cycle = cycle1)),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 1, cycleStartedAt = cycle1)),
            unsentCalls = setOf("a"),
        )

        assertEquals(2, plan.clientsToUpsert.single().agentCallAttempts)
        assertEquals(cycle1, plan.clientsToUpsert.single().cycleStartedAt)
    }

    // ─── Same cycle, nothing waiting to be pushed → server wins ─────────────

    @Test
    fun `without an unsent call the server attempts replace an inflated local value`() {
        val plan = reconcile(
            local = listOf(local("a", attempts = 5, cycle = cycle1)),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 2, cycleStartedAt = cycle1)),
        )

        assertEquals(2, plan.clientsToUpsert.single().agentCallAttempts)
    }

    @Test
    fun `an unsent call of another client does not keep this client's local attempts`() {
        val plan = reconcile(
            local = listOf(local("a", attempts = 5), local("b", attempts = 3)),
            incoming = listOf(
                testClientEntity("a", agentCallAttempts = 1),
                testClientEntity("b", agentCallAttempts = 1),
            ),
            unsentCalls = setOf("b"),
        )

        assertEquals(listOf(1, 3), plan.clientsToUpsert.map { it.agentCallAttempts })
    }

    // ─── Cycle changed → server wins, even with an unsent call ──────────────

    @Test
    fun `cycle null to date - server attempts win`() {
        val plan = reconcile(
            local = listOf(local("a", attempts = 5, cycle = null)),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycle1)),
            unsentCalls = setOf("a"),
        )

        assertEquals(0, plan.clientsToUpsert.single().agentCallAttempts)
        assertEquals(cycle1, plan.clientsToUpsert.single().cycleStartedAt)
    }

    @Test
    fun `cycle date to later date - server attempts win and the new date is stored`() {
        val plan = reconcile(
            local = listOf(local("a", attempts = 7, cycle = cycle1)),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 1, cycleStartedAt = cycle2)),
            unsentCalls = setOf("a"),
        )

        assertEquals(1, plan.clientsToUpsert.single().agentCallAttempts)
        assertEquals(cycle2, plan.clientsToUpsert.single().cycleStartedAt)
    }

    // ─── Cycle precision ────────────────────────────────────────────────────

    @Test
    fun `a cycle that differs only below the millisecond is the same cycle`() {
        // The column stores milliseconds; a server sending more digits must
        // not look like a new cycle on every pull.
        val plan = reconcile(
            local = listOf(local("a", attempts = 3, cycle = cycle1)),
            incoming = listOf(
                testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycle1.plusNanos(999_999)),
            ),
            unsentCalls = setOf("a"),
        )

        assertEquals(3, plan.clientsToUpsert.single().agentCallAttempts)
        assertEquals(cycle1, plan.clientsToUpsert.single().cycleStartedAt)
    }

    @Test
    fun `a cycle one millisecond later is a new cycle`() {
        val plan = reconcile(
            local = listOf(local("a", attempts = 3, cycle = cycle1)),
            incoming = listOf(
                testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycle1.plusMillis(1)),
            ),
            unsentCalls = setOf("a"),
        )

        assertEquals(0, plan.clientsToUpsert.single().agentCallAttempts)
        assertEquals(cycle1.plusMillis(1), plan.clientsToUpsert.single().cycleStartedAt)
    }

    // ─── Field absent from the response (older backend / rollback) ──────────

    @Test
    fun `incoming null cycle is not a change - the stored cycle is kept`() {
        val plan = reconcile(
            local = listOf(local("a", attempts = 3, cycle = cycle1)),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = null)),
            unsentCalls = setOf("a"),
        )

        assertEquals(3, plan.clientsToUpsert.single().agentCallAttempts)
        assertEquals(cycle1, plan.clientsToUpsert.single().cycleStartedAt)
    }

    // ─── Departures ─────────────────────────────────────────────────────────

    @Test
    fun `local clients missing from the incoming set are reported as departed`() {
        val plan = reconcile(
            local = listOf(local("stays"), local("leaves-1"), local("leaves-2", cycle = cycle1)),
            incoming = listOf(testClientEntity("stays"), testClientEntity("new")),
        )

        assertEquals(listOf("leaves-1", "leaves-2"), plan.departedClientIds)
        assertEquals(listOf("stays", "new"), plan.clientsToUpsert.map { it.id })
    }

    @Test
    fun `empty incoming set marks every local client as departed`() {
        val plan = reconcile(local = listOf(local("a"), local("b")), incoming = emptyList())

        assertTrue(plan.clientsToUpsert.isEmpty())
        assertEquals(listOf("a", "b"), plan.departedClientIds)
    }

    @Test
    fun `each client is decided independently`() {
        val plan = reconcile(
            local = listOf(local("same", attempts = 2), local("recycled", attempts = 9)),
            incoming = listOf(
                testClientEntity("same", agentCallAttempts = 1),
                testClientEntity("recycled", agentCallAttempts = 0, cycleStartedAt = cycle2),
            ),
            unsentCalls = setOf("same", "recycled"),
        )

        assertEquals(listOf(2, 0), plan.clientsToUpsert.map { it.agentCallAttempts })
    }

    // ─── Single-client writers ──────────────────────────────────────────────

    @Test
    fun `carryLocalState keeps the stored attempts and cycle when the response has none`() {
        val merged = ClientReconciliationPolicy.carryLocalState(
            existing = testClientEntity("a", agentCallAttempts = 4, cycleStartedAt = cycle1),
            incoming = testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = null),
        )

        assertEquals(4, merged.agentCallAttempts)
        assertEquals(cycle1, merged.cycleStartedAt)
    }

    @Test
    fun `carryLocalState ignores a newer cycle in the response so the next pull detects it`() {
        val merged = ClientReconciliationPolicy.carryLocalState(
            existing = testClientEntity("a", agentCallAttempts = 4, cycleStartedAt = cycle1),
            incoming = testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycle2),
        )

        assertEquals(cycle1, merged.cycleStartedAt)
        // …and that pull then treats it as a changed cycle: server attempts win.
        val plan = reconcile(
            local = listOf(local("a", merged.agentCallAttempts, merged.cycleStartedAt)),
            incoming = listOf(testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycle2)),
            unsentCalls = setOf("a"),
        )
        assertEquals(0, plan.clientsToUpsert.single().agentCallAttempts)
        assertEquals(cycle2, plan.clientsToUpsert.single().cycleStartedAt)
    }

    @Test
    fun `carryLocalState with no local row takes the response attempts and stores no cycle`() {
        val merged = ClientReconciliationPolicy.carryLocalState(
            existing = null,
            incoming = testClientEntity("a", agentCallAttempts = 6, cycleStartedAt = cycle1),
        )

        assertEquals(6, merged.agentCallAttempts)
        assertNull(merged.cycleStartedAt)
    }
}
