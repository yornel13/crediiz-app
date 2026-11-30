package com.project.vortex.callsagent.data.local.db

import com.project.vortex.callsagent.data.local.entity.ClientEntity
import java.time.Instant

/**
 * What the device already knows about a client before a pull — the only local
 * columns the reconciliation decision depends on. Also the Room projection of
 * [ClientDao.localCycleStates].
 */
data class LocalClientCycleState(
    val id: String,
    val agentCallAttempts: Int,
    val cycleStartedAt: Instant?,
)

/** Outcome of [ClientReconciliationPolicy.reconcile] — applied by [ClientDao.replaceAllAssigned]. */
data class ClientReconciliationPlan(
    /** Incoming rows, adjusted, ready to be upserted as-is. */
    val clientsToUpsert: List<ClientEntity>,
    /** Local clients absent from the incoming set (unassigned / hard-deleted). */
    val departedClientIds: List<String>,
)

/**
 * Pure decision logic for mirroring `GET /clients/assigned` into the local
 * `clients` table. No Room, no clock, no I/O — unit-tested on the JVM.
 *
 * ## Rules
 *
 * **Cycle.** `cycleStartedAt` only moves forward on the server (the admin
 * "reassign" action stamps `now`; nothing clears it). So:
 *  - incoming non-null and different from the stored value → the cycle
 *    **changed** (covers `null → date`, `date → later date`, and a client that
 *    is new on the device but arrives with a cycle);
 *  - incoming `null` while a value is stored → the response simply did not
 *    carry the field (older backend / rollback). It is NOT a cycle change and
 *    the stored value is kept, so a later response with the same date is not
 *    mistaken for a new cycle.
 *
 * Cycles are compared — and stored — at **millisecond** precision, the one the
 * local column keeps (`Converters.instantToLong`). A server that serialized
 * more digits would otherwise look like a new cycle on every pull.
 *
 * **Per-agent attempts.** The server count is the truth, with ONE exception:
 * the device holds a call for that client that it has not pushed yet. The
 * server count is synthetic — it only reflects interactions the backend
 * already received — so a pull that races ahead of the push would bounce the
 * client back to "Sin llamar". Only in that window the count is floored with
 * the local value, `max(server, local)`. Concretely the server wins when:
 *  - the client is new on the device;
 *  - its cycle changed (a new cycle legitimately restarts at 0);
 *  - the device has no un-pushed interaction for it. This is the exit that
 *    keeps a locally inflated value (an optimistic bump for a call the server
 *    does not count, a stale response) from sticking for the whole cycle.
 *
 * **History.** Not decided here: old-cycle and orphan history is removed by a
 * set-based sweep on every pull ([LocalHistoryPurgeQueries]), driven by the
 * `cycleStartedAt` this plan stores.
 *
 * **Departures.** Local ids missing from the incoming set left the agent's
 * assignment and are reported in [ClientReconciliationPlan.departedClientIds].
 */
object ClientReconciliationPolicy {

    /**
     * @param clientIdsWithUnsentCalls clients that have at least one local
     *   interaction still waiting to be pushed ([ClientDao.clientIdsWithUnsentCalls]).
     */
    fun reconcile(
        local: List<LocalClientCycleState>,
        incoming: List<ClientEntity>,
        clientIdsWithUnsentCalls: Set<String>,
    ): ClientReconciliationPlan {
        val localById = local.associateBy { it.id }

        val clientsToUpsert = incoming.map { client ->
            val known = localById[client.id]
            val incomingCycle = client.cycleStartedAt?.atMillisPrecision()
            val cycleChanged = incomingCycle != null &&
                incomingCycle != known?.cycleStartedAt?.atMillisPrecision()

            val keepLocalFloor = known != null && !cycleChanged &&
                client.id in clientIdsWithUnsentCalls
            val attempts = if (keepLocalFloor) {
                maxOf(client.agentCallAttempts, known!!.agentCallAttempts)
            } else {
                client.agentCallAttempts
            }
            client.copy(
                agentCallAttempts = attempts,
                cycleStartedAt = incomingCycle ?: known?.cycleStartedAt,
            )
        }

        val incomingIds = incoming.mapTo(HashSet(incoming.size)) { it.id }
        return ClientReconciliationPlan(
            clientsToUpsert = clientsToUpsert,
            departedClientIds = local.map { it.id }.filterNot { it in incomingIds },
        )
    }

    /**
     * Merge for the single-client writers (`agent-status-change`, `quotation`):
     * those endpoints return the client in the same per-agent projection as
     * `GET /clients/assigned`, and the app writes it over the local row. Two
     * columns are owned by the assigned-set pull and survive that write:
     *  - `agentCallAttempts` — the stored value, which may carry an optimistic
     *    bump the server has not seen yet (taking the response value would
     *    bounce the client to "Sin llamar"). With no local row there is
     *    nothing to protect, so the response value is used;
     *  - `cycleStartedAt` — ALWAYS the stored value, even if the response
     *    carries a newer one. The cycle transition (attempts restart) is
     *    detected by comparing stored vs incoming in [reconcile]; storing a
     *    newer cycle here would make the next pull see "no change" and keep a
     *    stale local floor. An absent/null value in the response can't wipe it
     *    either.
     */
    fun carryLocalState(existing: ClientEntity?, incoming: ClientEntity): ClientEntity =
        incoming.copy(
            agentCallAttempts = existing?.agentCallAttempts ?: incoming.agentCallAttempts,
            cycleStartedAt = existing?.cycleStartedAt,
        )

    private fun Instant.atMillisPrecision(): Instant = Instant.ofEpochMilli(toEpochMilli())
}
