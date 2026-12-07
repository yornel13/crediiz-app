package com.project.vortex.callsagent.domain.repository

import com.project.vortex.callsagent.domain.model.Reminder
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface ReminderRepository {

    /** Every reminder on the device (pending, done, cancelled), by time. */
    fun observeAll(): Flow<List<Reminder>>

    fun observeForClient(clientId: String): Flow<List<Reminder>>

    /** PENDING reminders, the ones that still raise an alert. */
    fun observePending(): Flow<List<Reminder>>

    /** Create a reminder (PENDING, queued for push). */
    suspend fun create(clientId: String?, clientName: String?, clientPhone: String?, note: String, scheduledAt: Instant)

    /** Change note and time of a PENDING reminder. */
    suspend fun edit(mobileSyncId: String, note: String, scheduledAt: Instant)

    suspend fun markDone(mobileSyncId: String)

    /** Back to PENDING from DONE (the agent tapped "hecho" by mistake). */
    suspend fun reopen(mobileSyncId: String)

    suspend fun cancel(mobileSyncId: String)

    suspend fun pendingSync(): List<Reminder>

    /** Marks each pushed reminder SYNCED unless it changed again meanwhile. */
    suspend fun markSynced(pushed: List<Reminder>)

    /** Pull `/reminders/mine` and replace the rows without local changes. */
    suspend fun refresh(): Result<Unit>

    fun observePendingCount(): Flow<Int>
}
