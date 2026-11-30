package com.project.vortex.callsagent.data.local.db

import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.ClientStatus
import com.project.vortex.callsagent.common.enums.RemovalReason
import com.project.vortex.callsagent.data.local.entity.ClientEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.Instant

/**
 * In-memory [ClientDao] for repository tests that only need the `clients`
 * table as a map (no Room, no Android runtime). The transactional default
 * methods ([ClientDao.replaceAllAssigned], [ClientDao.upsertServerSnapshot])
 * run for real on top of it.
 *
 * It deliberately does NOT model the history tables: the history sweep is a
 * no-op here. Anything that depends on the SQL — the sweep, the "pending rows
 * are never deleted" rule — is tested against a real SQLite in
 * `ClientDaoReplaceAllAssignedTest`, never against this fake.
 */
open class InMemoryClientDao : ClientDao {

    val clients = linkedMapOf<String, ClientEntity>()

    /** What [clientIdsWithUnsentCalls] reports. */
    val clientIdsWithUnsentCalls = mutableSetOf<String>()

    override suspend fun findById(id: String): ClientEntity? = clients[id]

    override suspend fun upsert(clients: List<ClientEntity>) {
        clients.forEach { this.clients[it.id] = it }
    }

    override suspend fun localCycleStates(): List<LocalClientCycleState> =
        clients.values.map { LocalClientCycleState(it.id, it.agentCallAttempts, it.cycleStartedAt) }

    override suspend fun clientIdsWithUnsentCalls(): List<String> = clientIdsWithUnsentCalls.toList()

    override suspend fun deleteByIds(ids: List<String>) {
        check(ids.size <= SQL_ID_CHUNK_SIZE) { "IN list not chunked: ${ids.size} ids" }
        ids.forEach { clients.remove(it) }
    }

    override suspend fun deleteAll() {
        clients.clear()
    }

    // ─── history sweep: not modelled (see class KDoc) ───────────────────────

    override suspend fun sweepPushedInteractions(): Int = 0
    override suspend fun sweepPushedNotes(): Int = 0
    override suspend fun sweepPushedFollowUps(): Int = 0
    override suspend fun sweepStatusChanges(): Int = 0

    // ─── not exercised by the tests that use this fake ──────────────────────

    override suspend fun setStatus(clientId: String, status: ClientStatus, now: Instant) {}
    override suspend fun setRemovalReason(clientId: String, reason: RemovalReason?, now: Instant) {}
    override suspend fun applyInteractionUpdate(
        clientId: String,
        lastCalledAt: Instant,
        lastOutcome: CallOutcome,
        now: Instant,
    ) {}
    override suspend fun refineOutcome(clientId: String, outcome: CallOutcome, now: Instant) {}
    override suspend fun updateLastNote(clientId: String, note: String, now: Instant) {}
    override suspend fun findByNormalizedPhone(phone: String): ClientEntity? = null

    override fun observeByStatus(status: ClientStatus): Flow<List<ClientEntity>> = flowOf(emptyList())
    override fun observePendingNeverCalled(): Flow<List<ClientEntity>> = flowOf(emptyList())
    override fun searchPendingNeverCalled(query: String): Flow<List<ClientEntity>> = flowOf(emptyList())
    override fun observePendingForRetry(): Flow<List<ClientEntity>> = flowOf(emptyList())
    override fun searchPendingForRetry(query: String): Flow<List<ClientEntity>> = flowOf(emptyList())
    override fun observeById(id: String): Flow<ClientEntity?> = flowOf(null)
    override fun searchByStatus(status: ClientStatus, query: String): Flow<List<ClientEntity>> = flowOf(emptyList())
    override fun observeRecent(since: Instant): Flow<List<ClientEntity>> = flowOf(emptyList())
    override fun searchRecent(since: Instant, query: String): Flow<List<ClientEntity>> = flowOf(emptyList())
    override fun observeUnscheduledActive(): Flow<List<ClientEntity>> = flowOf(emptyList())
}
