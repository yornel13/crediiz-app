package com.project.vortex.callsagent.data.repository

import android.util.Log
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.data.local.db.InteractionDao
import com.project.vortex.callsagent.data.local.db.PushedInteraction
import com.project.vortex.callsagent.data.local.entity.InteractionEntity
import com.project.vortex.callsagent.data.local.preferences.AuthPreferences
import com.project.vortex.callsagent.data.mapper.toDomain
import com.project.vortex.callsagent.domain.model.Interaction
import com.project.vortex.callsagent.domain.repository.InteractionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "InteractionRepository"

@Singleton
class InteractionRepositoryImpl @Inject constructor(
    private val dao: InteractionDao,
    private val authPreferences: AuthPreferences,
) : InteractionRepository {

    override suspend fun save(interaction: Interaction) = withContext(Dispatchers.IO) {
        // Preserve `confirmedByAgent` if the row already exists — Room's
        // REPLACE strategy would otherwise reset it to the default `false`
        // on a Post-Call re-save, defeating the orphan-recovery flag.
        val existing = dao.findById(interaction.mobileSyncId)
        dao.insert(
            InteractionEntity(
                mobileSyncId = interaction.mobileSyncId,
                clientId = interaction.clientId,
                direction = interaction.direction,
                callStartedAt = interaction.callStartedAt,
                callEndedAt = interaction.callEndedAt,
                durationSeconds = interaction.durationSeconds,
                outcome = interaction.outcome,
                disconnectCause = interaction.disconnectCause,
                deviceCreatedAt = interaction.deviceCreatedAt,
                syncStatus = interaction.syncStatus,
                confirmedByAgent = existing?.confirmedByAgent ?: false,
                // Author stamped HERE — the single choke point for every
                // call-saving flow — exactly like note authors. A re-save
                // keeps the original author. Display-only mirror: the push
                // never sends it, the server takes the agent from the JWT.
                agentId = interaction.agentId
                    ?: existing?.agentId
                    ?: authPreferences.agentIdFlow.first(),
                agentName = interaction.agentName
                    ?: existing?.agentName
                    ?: authPreferences.agentNameFlow.first(),
            ),
        )
    }

    override suspend fun findById(mobileSyncId: String): Interaction? =
        withContext(Dispatchers.IO) { dao.findById(mobileSyncId)?.toDomain() }

    override suspend fun pendingSync(): List<Interaction> = withContext(Dispatchers.IO) {
        dao.findBySyncStatus(SyncStatus.PENDING).map { it.toDomain() }
    }

    override suspend fun markSynced(pushed: List<Interaction>) = withContext(Dispatchers.IO) {
        if (pushed.isEmpty()) return@withContext
        val marked = dao.markPushedAsSynced(
            pushed.map {
                PushedInteraction(
                    mobileSyncId = it.mobileSyncId,
                    outcome = it.outcome,
                    durationSeconds = it.durationSeconds,
                    disconnectCause = it.disconnectCause,
                    confirmedByAgent = it.confirmedByAgent,
                )
            },
        )
        if (marked < pushed.size) {
            Log.i(
                TAG,
                "${pushed.size - marked} interaction(s) changed while being pushed — " +
                    "left PENDING for the next sync",
            )
        }
    }

    override suspend fun countPending(): Int = withContext(Dispatchers.IO) {
        dao.countBySyncStatus(SyncStatus.PENDING)
    }

    override fun observePendingCount(): kotlinx.coroutines.flow.Flow<Int> =
        dao.observeCountBySyncStatus(SyncStatus.PENDING)

    override fun observeByClient(clientId: String): Flow<List<Interaction>> =
        dao.observeByClient(clientId).map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun findMostRecentUnconfirmed(since: Instant): Interaction? =
        withContext(Dispatchers.IO) {
            dao.findMostRecentUnconfirmed(since)?.toDomain()
        }

    override suspend fun markConfirmed(mobileSyncId: String) = withContext(Dispatchers.IO) {
        dao.markConfirmed(mobileSyncId)
    }

    override suspend fun autoConfirmStale(before: Instant): Int = withContext(Dispatchers.IO) {
        dao.autoConfirmStale(before)
    }
}
