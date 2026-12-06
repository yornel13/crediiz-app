package com.project.vortex.callsagent.data.repository

import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.data.local.db.ReminderDao
import com.project.vortex.callsagent.data.local.entity.ReminderEntity
import com.project.vortex.callsagent.data.mapper.toDomain
import com.project.vortex.callsagent.data.mapper.toEntity
import com.project.vortex.callsagent.data.remote.api.RemindersApi
import com.project.vortex.callsagent.domain.model.Reminder
import com.project.vortex.callsagent.domain.repository.ReminderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reminders live on the device: every change rewrites the row with a new
 * `deviceUpdatedAt` and queues it (PENDING); the sync pushes the full state.
 */
@Singleton
class ReminderRepositoryImpl @Inject constructor(
    private val api: RemindersApi,
    private val dao: ReminderDao,
) : ReminderRepository {

    override fun observeAll(): Flow<List<Reminder>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeForClient(clientId: String): Flow<List<Reminder>> =
        dao.observeForClient(clientId).map { rows -> rows.map { it.toDomain() } }

    override fun observePending(): Flow<List<Reminder>> =
        dao.observePending().map { rows -> rows.map { it.toDomain() } }

    override suspend fun create(
        clientId: String?,
        clientName: String?,
        clientPhone: String?,
        note: String,
        scheduledAt: Instant,
    ) = withContext(Dispatchers.IO) {
        val now = Instant.now()
        dao.upsert(
            ReminderEntity(
                mobileSyncId = UUID.randomUUID().toString(),
                clientId = clientId,
                clientName = clientName,
                clientPhone = clientPhone,
                note = note.trim().take(Reminder.NOTE_MAX_LENGTH),
                scheduledAt = scheduledAt,
                status = ReminderStatus.PENDING,
                doneAt = null,
                cancelledAt = null,
                cancelReason = null,
                deviceCreatedAt = now,
                deviceUpdatedAt = now,
                syncStatus = SyncStatus.PENDING,
            ),
        )
    }

    override suspend fun edit(mobileSyncId: String, note: String, scheduledAt: Instant) =
        change(mobileSyncId) { row, _ ->
            if (row.status != ReminderStatus.PENDING) null
            else row.copy(note = note.trim().take(Reminder.NOTE_MAX_LENGTH), scheduledAt = scheduledAt)
        }

    override suspend fun markDone(mobileSyncId: String) = change(mobileSyncId) { row, now ->
        if (row.status != ReminderStatus.PENDING) null
        else row.copy(status = ReminderStatus.DONE, doneAt = now)
    }

    override suspend fun reopen(mobileSyncId: String) = change(mobileSyncId) { row, _ ->
        if (row.status != ReminderStatus.DONE) null
        else row.copy(status = ReminderStatus.PENDING, doneAt = null)
    }

    override suspend fun cancel(mobileSyncId: String) = change(mobileSyncId) { row, now ->
        if (row.status != ReminderStatus.PENDING) null
        else row.copy(
            status = ReminderStatus.CANCELLED,
            cancelledAt = now,
            cancelReason = Reminder.CANCEL_REASON_AGENT,
        )
    }

    override suspend fun pendingSync(): List<Reminder> = withContext(Dispatchers.IO) {
        dao.findPendingSync().map { it.toDomain() }
    }

    override suspend fun markSynced(pushed: List<Reminder>) = withContext(Dispatchers.IO) {
        pushed.forEach { dao.markSyncedIfUnchanged(it.mobileSyncId, it.deviceUpdatedAt) }
    }

    override suspend fun refresh(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { dao.replaceSynced(api.getMine().data.map { it.toEntity() }) }
    }

    override fun observePendingCount(): Flow<Int> = dao.observeCountPending()

    /**
     * Applies [transform] to the stored row and queues it. A transition that
     * does not apply (null) leaves the row untouched — e.g. a reminder the
     * server cancelled can't be marked done.
     */
    private suspend fun change(
        mobileSyncId: String,
        transform: (ReminderEntity, Instant) -> ReminderEntity?,
    ) = withContext(Dispatchers.IO) {
        val row = dao.findById(mobileSyncId) ?: return@withContext
        val now = Instant.now()
        val next = transform(row, now) ?: return@withContext
        dao.upsert(next.copy(deviceUpdatedAt = now, syncStatus = SyncStatus.PENDING))
    }
}
