package com.project.vortex.callsagent.data.repository

import android.util.Log
import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.ClientStatus
import com.project.vortex.callsagent.common.enums.RemovalReason
import com.project.vortex.callsagent.data.error.ErrorMapper
import com.project.vortex.callsagent.data.local.db.AppointmentDao
import com.project.vortex.callsagent.data.local.db.ClientDao
import com.project.vortex.callsagent.data.local.db.FollowUpDao
import com.project.vortex.callsagent.data.local.db.LocalAgentStatusChangeDao
import com.project.vortex.callsagent.data.local.db.ReminderDao
import com.project.vortex.callsagent.data.local.entity.LocalAgentStatusChangeEntity
import com.project.vortex.callsagent.data.mapper.toDomain
import com.project.vortex.callsagent.data.mapper.toEntity
import com.project.vortex.callsagent.data.remote.api.ClientsApi
import com.project.vortex.callsagent.data.remote.dto.AgentStatusChangeDto
import com.project.vortex.callsagent.data.remote.dto.AppointmentResponse
import com.project.vortex.callsagent.data.remote.dto.UpsertQuotationDto
import com.project.vortex.callsagent.data.sync.AssignedMirrorLock
import com.project.vortex.callsagent.domain.call.advanceTargetStatus
import com.project.vortex.callsagent.domain.error.ClientError
import com.project.vortex.callsagent.domain.model.AgentStatusChangeLocal
import com.project.vortex.callsagent.domain.model.Client
import com.project.vortex.callsagent.domain.model.ClientStatusChange
import com.project.vortex.callsagent.domain.repository.ClientRepository
import com.project.vortex.callsagent.domain.result.OperationResult
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Default [ClientRepository] backed by Room + Retrofit.
 *
 * **Project invariant — read before adding new methods:**
 * In the 5-state model the backend is the source of truth for status.
 * The app never decides a status from an outcome except for the safe
 * high-water-mark advances in [advanceTargetStatus]. Writes
 * that depend on a server decision (see [agentStatusChange]) reconcile
 * against the returned client instead of guessing.
 */
@Singleton
class ClientRepositoryImpl @Inject constructor(
    private val api: ClientsApi,
    private val dao: ClientDao,
    private val statusChangeDao: LocalAgentStatusChangeDao,
    private val followUpDao: FollowUpDao,
    private val reminderDao: ReminderDao,
    private val appointmentDao: AppointmentDao,
    private val errorMapper: ErrorMapper,
    private val mirrorLock: AssignedMirrorLock,
) : ClientRepository {

    /**
     * Serializes "fetch + apply" of the assigned-set pull. Several callers
     * can pull at once (`SyncManager`, `ClientsViewModel.refresh()`,
     * `LoginViewModel.hydrate()`); without this, a response fetched EARLIER
     * could be applied AFTER a newer one and roll the mirror back to a stale
     * snapshot (stale attempts, a client that already left, an old cycle).
     * Holding the lock across the request guarantees the snapshot being
     * applied is never older than the one applied before it. The lock is
     * shared with the appointment actions ([AssignedMirrorLock]).
     */
    private val refreshAssignedMutex get() = mirrorLock.mutex

    override suspend fun refreshAssigned(): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                refreshAssignedMutex.withLock {
                    // No status filter → the server returns EVERY client assigned to
                    // this agent, in any status. Mirror the full set locally so a
                    // client stays on the device until it is unassigned/hard-deleted,
                    // not when it merely turns terminal (see [ClientDao.replaceAllAssigned]).
                    // One round-trip replaces the old per-status fetches.
                    val envelope = api.getAssigned(null)
                    val entities = envelope.data.map { it.toEntity() }
                    dao.replaceAllAssigned(entities)
                    // Each client's current appointment rides the same pull
                    // (Fase 2, punto 3); a client without one loses its row.
                    appointmentDao.replaceAll(
                        envelope.data.mapNotNull { client ->
                            client.currentAppointment?.let { runCatching { it.toEntity(client.id) }.getOrNull() }
                        },
                    )
                }
            }
        }

    override fun observeAssigned(status: ClientStatus): Flow<List<Client>> =
        dao.observeByStatus(status).map { list -> list.map { it.toDomain() } }

    override fun searchAssigned(status: ClientStatus, query: String): Flow<List<Client>> =
        dao.searchByStatus(status, query).map { list -> list.map { it.toDomain() } }

    override fun observePendingNeverCalled(): Flow<List<Client>> =
        dao.observePendingNeverCalled().map { list -> list.map { it.toDomain() } }

    override fun searchPendingNeverCalled(query: String): Flow<List<Client>> =
        dao.searchPendingNeverCalled(query).map { list -> list.map { it.toDomain() } }

    override fun observePendingForRetry(): Flow<List<Client>> =
        dao.observePendingForRetry().map { list -> list.map { it.toDomain() } }

    override fun searchPendingForRetry(query: String): Flow<List<Client>> =
        dao.searchPendingForRetry(query).map { list -> list.map { it.toDomain() } }

    override fun observeRecent(since: Instant): Flow<List<Client>> =
        dao.observeRecent(since).map { list -> list.map { it.toDomain() } }

    override fun searchRecent(since: Instant, query: String): Flow<List<Client>> =
        dao.searchRecent(since, query).map { list -> list.map { it.toDomain() } }

    override fun observeUnscheduledActive(): Flow<List<Client>> =
        dao.observeUnscheduledActive().map { list -> list.map { it.toDomain() } }

    override suspend fun findById(id: String): Client? = withContext(Dispatchers.IO) {
        dao.findById(id)?.toDomain()
    }

    override fun observeClient(id: String): Flow<Client?> =
        dao.observeById(id).map { it?.toDomain() }

    override suspend fun findByPhone(phone: String): Client? = withContext(Dispatchers.IO) {
        dao.findByNormalizedPhone(phone)?.toDomain()
    }

    override suspend fun applyInteractionLocally(
        clientId: String,
        outcome: CallOutcome,
        callStartedAt: Instant,
    ) = withContext(Dispatchers.IO) {
        val now = Instant.now()
        dao.applyInteractionUpdate(
            clientId = clientId,
            lastCalledAt = callStartedAt,
            lastOutcome = outcome,
            now = now,
        )
        val advance = outcome.advanceTargetStatus
        if (advance != null) dao.setStatus(clientId, advance, now)
    }

    override suspend fun refineInteractionOutcome(
        clientId: String,
        outcome: CallOutcome,
    ) = withContext(Dispatchers.IO) {
        val now = Instant.now()
        dao.refineOutcome(clientId = clientId, outcome = outcome, now = now)
        val advance = outcome.advanceTargetStatus
        if (advance != null) dao.setStatus(clientId, advance, now)
    }

    override suspend fun updateLastNoteLocally(clientId: String, note: String) =
        withContext(Dispatchers.IO) {
            dao.updateLastNote(clientId, note, Instant.now())
        }

    override suspend fun agentStatusChange(
        clientId: String,
        toStatus: ClientStatus,
        removalReason: RemovalReason?,
        reason: String?,
    ): OperationResult<ClientStatus, ClientError> = withContext(Dispatchers.IO) {
        val existing = dao.findById(clientId)
        val fromStatus = existing?.status
        try {
            // No optimistic write: the result may be a 200 no-op (blocked
            // transition / quorum). We apply the server-returned client as
            // the single source of truth and report the resulting status.
            // Request + store under the mirror lock: a pull fetched before
            // this change must not land after it and bring the old state back.
            val entity = refreshAssignedMutex.withLock {
                val response = api.agentStatusChange(
                    clientId,
                    AgentStatusChangeDto(
                        toStatus = toStatus.name,
                        removalReason = removalReason?.name?.takeIf { toStatus == ClientStatus.REMOVED },
                        reason = reason?.takeIf { it.isNotBlank() },
                    ),
                )
                // The response is the client in the same per-agent projection as
                // `GET /clients/assigned`. `upsertServerSnapshot` still keeps the
                // two columns the assigned-set pull owns: the stored
                // `agentCallAttempts` (it may carry an optimistic bump for a call
                // the server has not received, so a still-PENDING client doesn't
                // bounce back to "Sin llamar") and `cycleStartedAt` (so the next
                // pull still detects a new cycle).
                val snapshot = response.data.toEntity()
                dao.upsertServerSnapshot(snapshot)
                // The server may have closed the appointment (leaving Citado).
                mirrorAppointment(clientId, response.data.currentAppointment)
                snapshot
            }

            // Mirror the backend's BE-04 cascade locally: the server just
            // cancelled every pending follow-up for this client (any
            // resulting status ≠ INTERESTED does — see changeStatus in
            // calls-core). Without this, the local PENDING/EXPIRED rows
            // linger in the agenda until the next /follow-ups/agenda pull.
            if (entity.status != ClientStatus.INTERESTED) {
                followUpDao.cancelActiveForClient(clientId)
            }
            // Same mirror for reminders: entering REMOVED cancels every
            // pending reminder of the client on the server, so its alarm
            // must go away now, not on the next pull.
            if (entity.status == ClientStatus.REMOVED && fromStatus != ClientStatus.REMOVED) {
                reminderDao.cancelPendingForRemovedClient(clientId, Instant.now())
            }

            // Record the action for the Recientes feed only when it
            // actually moved the client (a no-op shouldn't show up there).
            if (fromStatus != null && entity.status != fromStatus) {
                statusChangeDao.insert(
                    LocalAgentStatusChangeEntity(
                        id = UUID.randomUUID().toString(),
                        clientId = clientId,
                        fromStatus = fromStatus,
                        toStatus = entity.status,
                        removalReason = entity.removalReason,
                        reason = reason?.takeIf { it.isNotBlank() },
                        timestamp = Instant.now(),
                    ),
                )
            }
            OperationResult.Success(entity.status)
        } catch (err: Throwable) {
            Log.w(TAG, "agentStatusChange($clientId, $toStatus) failed", err)
            OperationResult.Failure(errorMapper.toClientError(err))
        }
    }

    override suspend fun fetchStatusHistory(
        clientId: String,
        limit: Int,
    ): Result<List<ClientStatusChange>> = withContext(Dispatchers.IO) {
        runCatching {
            api.getStatusHistory(clientId, page = 1, limit = limit)
                .data.data.mapNotNull { it.toDomain() }
        }
    }

    /** The client's current appointment as the server just returned it (none = no row). */
    private suspend fun mirrorAppointment(clientId: String, appointment: AppointmentResponse?) {
        val entity = appointment?.let { runCatching { it.toEntity(clientId) }.getOrNull() }
        if (entity == null) appointmentDao.deleteByClient(clientId) else appointmentDao.upsert(entity)
    }

    override suspend fun upsertQuotation(
        clientId: String,
        bank: String,
        quotedAmount: Double,
        biweeklyPayment: Double,
        notes: String?,
    ): OperationResult<Unit, ClientError> = withContext(Dispatchers.IO) {
        try {
            // Request + store under the mirror lock (see agentStatusChange).
            refreshAssignedMutex.withLock {
                val response = api.upsertQuotation(
                    clientId,
                    UpsertQuotationDto(
                        bank = bank,
                        quotedAmount = quotedAmount,
                        biweeklyPayment = biweeklyPayment,
                        notes = notes?.takeIf { it.isNotBlank() },
                    ),
                )
                // The PUT returns the full client with the quotation embedded —
                // write it as the source of truth so the detail reflects it.
                // `upsertServerSnapshot` keeps the per-agent `agentCallAttempts`
                // and `cycleStartedAt` already on the device (see its KDoc).
                dao.upsertServerSnapshot(response.data.toEntity())
                mirrorAppointment(clientId, response.data.currentAppointment)
            }
            OperationResult.Success(Unit)
        } catch (err: Throwable) {
            Log.w(TAG, "upsertQuotation($clientId) failed", err)
            OperationResult.Failure(errorMapper.toClientError(err))
        }
    }

    override fun observeRecentAgentStatusChanges(
        since: Instant,
    ): Flow<List<AgentStatusChangeLocal>> =
        statusChangeDao.observeRecent(since).map { list ->
            list.map { e ->
                AgentStatusChangeLocal(
                    id = e.id,
                    clientId = e.clientId,
                    fromStatus = e.fromStatus,
                    toStatus = e.toStatus,
                    removalReason = e.removalReason,
                    reason = e.reason,
                    timestamp = e.timestamp,
                )
            }
        }

    companion object {
        private const val TAG = "ClientRepository"
    }
}
