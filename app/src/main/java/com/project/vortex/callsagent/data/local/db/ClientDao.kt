package com.project.vortex.callsagent.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.ClientStatus
import com.project.vortex.callsagent.common.enums.RemovalReason
import com.project.vortex.callsagent.data.local.entity.ClientEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface ClientDao : LocalHistoryPurgeQueries {

    @Query("SELECT * FROM clients WHERE status = :status ORDER BY queueOrder ASC")
    fun observeByStatus(status: ClientStatus): Flow<List<ClientEntity>>

    /**
     * Pendientes feed — clients the LOGGED-IN agent has **never** called.
     *
     * "New" is derived: `PENDING` with `agentCallAttempts == 0` — i.e. THIS
     * agent has not dialed it yet. The split uses the per-agent count, NOT the
     * team-wide `callAttempts`: a client another assigned agent already called
     * still appears here until this agent personally dials it. The first
     * no-contact outcome keeps the client `PENDING` (the backend never promotes
     * to a separate state) but bumps `agentCallAttempts`, moving it to the
     * [observePendingForRetry] feed. See [ClientEntity.agentCallAttempts].
     */
    @Query(
        """
        SELECT * FROM clients
        WHERE status = 'PENDING' AND agentCallAttempts = 0
        ORDER BY queueOrder ASC
        """,
    )
    fun observePendingNeverCalled(): Flow<List<ClientEntity>>

    @Query(
        """
        SELECT * FROM clients
        WHERE status = 'PENDING' AND agentCallAttempts = 0
          AND (name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
        ORDER BY queueOrder ASC
        """,
    )
    fun searchPendingNeverCalled(query: String): Flow<List<ClientEntity>>

    /**
     * "Para reintentar" feed — `PENDING` clients the LOGGED-IN agent has
     * already called at least once without a closing outcome
     * (`agentCallAttempts > 0`). Per-agent on purpose: another agent's calls do
     * NOT move a client here for an agent who never dialed it. Sort by
     * `lastCalledAt` ascending so the oldest attempt floats to the top: those
     * are the most ready to dial again. NULL `lastCalledAt` sorts first thanks
     * to SQLite's NULL ordering. See [ClientEntity.agentCallAttempts].
     */
    @Query(
        """
        SELECT * FROM clients
        WHERE status = 'PENDING' AND agentCallAttempts > 0
        ORDER BY lastCalledAt ASC
        """,
    )
    fun observePendingForRetry(): Flow<List<ClientEntity>>

    @Query(
        """
        SELECT * FROM clients
        WHERE status = 'PENDING' AND agentCallAttempts > 0
          AND (name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
        ORDER BY lastCalledAt ASC
        """,
    )
    fun searchPendingForRetry(query: String): Flow<List<ClientEntity>>

    @Query("SELECT * FROM clients WHERE id = :id")
    suspend fun findById(id: String): ClientEntity?

    /** Reactive single-client stream — re-emits whenever the row changes. */
    @Query("SELECT * FROM clients WHERE id = :id")
    fun observeById(id: String): Flow<ClientEntity?>

    /**
     * Match by the last 8 digits of the (digits-only) phone number, so a
     * call from `+507 6680-1776` matches an assigned `66801776`,
     * `+5076680-1776`, etc. Returns the first match — KI / UX-12 covers
     * the duplicate-phone case if it ever surfaces.
     */
    @Query(
        """
        SELECT * FROM clients
        WHERE substr(
            replace(replace(replace(replace(phone, ' ', ''), '-', ''), '+', ''), '(', ''),
            -8
        ) = substr(
            replace(replace(replace(replace(:phone, ' ', ''), '-', ''), '+', ''), '(', ''),
            -8
        )
        LIMIT 1
        """,
    )
    suspend fun findByNormalizedPhone(phone: String): ClientEntity?

    @Query(
        """
        SELECT * FROM clients
        WHERE status = :status
          AND (name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
        ORDER BY queueOrder ASC
        """,
    )
    fun searchByStatus(status: ClientStatus, query: String): Flow<List<ClientEntity>>

    /**
     * Recent calls feed for the "Recientes" view. Includes any client
     * whose `lastCalledAt` falls inside the rolling window (24 h is the
     * v1.0 default — caller passes the cutoff). Ordered newest first.
     *
     * Outcome-agnostic: every [CallOutcome] shows up. The card variant in
     * the UI picks different visuals based on `lastOutcome`.
     */
    @Query(
        """
        SELECT * FROM clients
        WHERE lastCalledAt IS NOT NULL
          AND lastCalledAt >= :since
        ORDER BY lastCalledAt DESC
        """,
    )
    fun observeRecent(since: Instant): Flow<List<ClientEntity>>

    @Query(
        """
        SELECT * FROM clients
        WHERE lastCalledAt IS NOT NULL
          AND lastCalledAt >= :since
          AND (name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
        ORDER BY lastCalledAt DESC
        """,
    )
    fun searchRecent(since: Instant, query: String): Flow<List<ClientEntity>>

    /**
     * "Sin agendar" feed for the Agenda tab — active clients (INTERESTED or
     * CITED) with NO active follow-up at all (PENDING or EXPIRED). A client
     * that HAS a follow-up already shows under Vencidos/Programados/Pendientes,
     * so excluding them here keeps the same client from appearing twice.
     *
     * A client lands here when: admin reassigned them (prior follow-ups
     * cancelled), the agent completed a follow-up without scheduling the next,
     * etc. Sort: oldest `assignedAt` first — the older the orphan, the more
     * urgent (most likely to go cold).
     */
    @Query(
        """
        SELECT c.* FROM clients c
        WHERE c.status IN ('INTERESTED', 'CITED')
          AND NOT EXISTS (
            SELECT 1 FROM follow_ups f
            WHERE f.clientId = c.id
              AND f.status IN ('PENDING', 'EXPIRED')
          )
        ORDER BY c.assignedAt ASC
        """,
    )
    fun observeUnscheduledActive(): Flow<List<ClientEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(clients: List<ClientEntity>)

    /**
     * Full assignment mirror — the path Sync uses. The local table must equal
     * the agent's currently-assigned clients in ANY status, so [clients] is the
     * complete set from `GET /clients/assigned` (no status filter). Upserts all
     * of them and deletes any local row whose id is absent from the set: those
     * are clients that were **unassigned** or **hard-deleted** in the core.
     *
     * A client that merely turned terminal (REMOVED/CONVERTED) is still
     * assigned, so it stays — that's what keeps a just-removed client visible
     * in "Recientes" (and openable for a note) until it is truly detached,
     * instead of vanishing the instant its status flips. An empty [clients]
     * (no assignments) clears the table.
     *
     * The decisions live in [ClientReconciliationPolicy] (pure, unit-tested);
     * this method only applies them, atomically:
     *
     * 1. **Attempts.** The server's `agentCallAttempts` is stored as-is,
     *    except for a client that has a call on the device still waiting to
     *    be pushed: the server count is synthetic — it only reflects
     *    interactions the backend has ALREADY received — so a pull that races
     *    ahead of the push (pull-to-refresh, reconnect, the Clients screen's
     *    init refresh) would bounce the client back to "Sin llamar". For those
     *    clients only, the count is floored with the local value. A client
     *    that is new on the device, or whose `cycleStartedAt` changed (admin
     *    reassignment), always takes the server count: a new cycle restarts
     *    at 0.
     * 2. **Departures.** Local clients absent from the set are deleted.
     * 3. **History sweep.** With the table mirroring the server, one
     *    set-based pass ([sweepLocalHistory]) removes the already-pushed
     *    history of clients that are no longer on the device (closes KI-04)
     *    and the already-pushed history dated before each client's current
     *    cycle, so an agent who gets a client back sees it clean.
     *
     * Rows still waiting to be pushed are never deleted by step 3 (see
     * [LocalHistoryPurgeQueries]).
     */
    @Transaction
    suspend fun replaceAllAssigned(clients: List<ClientEntity>) {
        val plan = ClientReconciliationPolicy.reconcile(
            local = localCycleStates(),
            incoming = clients,
            clientIdsWithUnsentCalls = clientIdsWithUnsentCalls().toHashSet(),
        )
        if (plan.clientsToUpsert.isNotEmpty()) upsert(plan.clientsToUpsert)
        plan.departedClientIds.chunked(SQL_ID_CHUNK_SIZE).forEach { deleteByIds(it) }
        sweepLocalHistory()
    }

    /**
     * Write a client document returned by a single-client endpoint
     * (`agent-status-change`, `quotation`) over the local row, keeping the
     * columns only the assigned-set pull may change — see
     * [ClientReconciliationPolicy.carryLocalState]. Read + write share one
     * transaction so a concurrent [replaceAllAssigned] can't slip in between.
     */
    @Transaction
    suspend fun upsertServerSnapshot(client: ClientEntity) {
        upsert(listOf(ClientReconciliationPolicy.carryLocalState(findById(client.id), client)))
    }

    /**
     * What the device knows about every local client before a pull — the
     * input of [ClientReconciliationPolicy.reconcile]. Reads the whole table
     * (no `IN (:ids)`) so it is not bound by SQLite's variable limit.
     */
    @Query("SELECT id, agentCallAttempts, cycleStartedAt FROM clients")
    suspend fun localCycleStates(): List<LocalClientCycleState>

    /**
     * Clients with at least one interaction the server has not received yet
     * — the only ones whose local attempt count may outrank the server's in
     * [replaceAllAssigned].
     */
    @Query("SELECT DISTINCT clientId FROM interactions WHERE syncStatus = 'PENDING'")
    suspend fun clientIdsWithUnsentCalls(): List<String>

    /** Callers must chunk [ids] by [SQL_ID_CHUNK_SIZE]. */
    @Query("DELETE FROM clients WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    /**
     * Wipe the whole table — used by logout / fresh-install paths only.
     * Do NOT call from sync; use [replaceAllAssigned] there.
     */
    @Transaction
    suspend fun replaceAll(clients: List<ClientEntity>) {
        deleteAll()
        upsert(clients)
    }

    @Query("DELETE FROM clients")
    suspend fun deleteAll()

    /**
     * Local bookkeeping after a call. Bumps the attempt counters and
     * records the outcome — but **does NOT decide the status**. In the
     * 5-state model the backend derives the status from history; the app
     * only advances it locally for the safe high-water-mark outcomes
     * (INTERESTED/SCHEDULED/SOLD) via a separate [setStatus] call.
     *
     * Both counters are bumped because the call was placed BY THIS agent:
     * `callAttempts` (team-wide) and `agentCallAttempts` (per-agent). The
     * per-agent bump is the optimistic local move from "Sin llamar" to "Para
     * reintentar" before the next sync. While the call is still un-pushed,
     * `replaceAllAssigned` keeps this bump (max with the server count); once
     * it is pushed, the server's authoritative values (also `>= 1`) take over.
     */
    @Query(
        """
        UPDATE clients
        SET callAttempts = callAttempts + 1,
            agentCallAttempts = agentCallAttempts + 1,
            lastCalledAt = :lastCalledAt,
            lastOutcome = :lastOutcome,
            updatedAt = :now
        WHERE id = :clientId
        """,
    )
    suspend fun applyInteractionUpdate(
        clientId: String,
        lastCalledAt: Instant,
        lastOutcome: CallOutcome,
        now: Instant,
    )

    /**
     * Refine the outcome of a call already applied locally (PostCall
     * save, when the agent confirms or changes the placeholder outcome).
     * Does NOT touch `callAttempts` / `lastCalledAt`, nor the status.
     */
    @Query(
        """
        UPDATE clients
        SET lastOutcome = :outcome,
            updatedAt = :now
        WHERE id = :clientId
        """,
    )
    suspend fun refineOutcome(
        clientId: String,
        outcome: CallOutcome,
        now: Instant,
    )

    @Query("UPDATE clients SET lastNote = :note, updatedAt = :now WHERE id = :clientId")
    suspend fun updateLastNote(clientId: String, note: String, now: Instant)

    @Query("UPDATE clients SET status = :status, updatedAt = :now WHERE id = :clientId")
    suspend fun setStatus(clientId: String, status: ClientStatus, now: Instant)

    /**
     * Set the removal reason alongside a move to [ClientStatus.REMOVED].
     * Caller is responsible for also calling [setStatus]; kept separate
     * so the two writes share one transaction at the repository layer.
     */
    @Query("UPDATE clients SET removalReason = :reason, updatedAt = :now WHERE id = :clientId")
    suspend fun setRemovalReason(
        clientId: String,
        reason: RemovalReason?,
        now: Instant,
    )
}
