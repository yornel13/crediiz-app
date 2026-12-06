package com.project.vortex.callsagent.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.data.local.entity.InteractionEntity
import java.time.Instant

@Dao
interface InteractionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(interaction: InteractionEntity)

    /**
     * Server-hydration insert. IGNORE (not REPLACE) on purpose: an existing
     * row may be a PENDING re-classification from Post-Call the server
     * hasn't seen, or carries local-only state the server can't provide
     * (`confirmedByAgent`). Hydration must never clobber local rows.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(interactions: List<InteractionEntity>)

    /**
     * Fills the author of an already-stored call that has none (rows written
     * before v16). Only `SYNCED` rows: a `PENDING` row is a local write the
     * hydration never touches. Returns 1 when filled, 0 otherwise.
     */
    @Query(
        """
        UPDATE interactions
        SET agentId = :agentId, agentName = :agentName
        WHERE mobileSyncId = :mobileSyncId
          AND syncStatus = 'SYNCED'
          AND agentName IS NULL
        """,
    )
    suspend fun backfillAuthorIfMissing(mobileSyncId: String, agentId: String?, agentName: String): Int

    /**
     * Server-hydration merge: [insertIfAbsent] for new rows, then the author
     * backfill for existing ones — nothing else of an existing row changes.
     */
    @Transaction
    suspend fun mergeFromServer(interactions: List<InteractionEntity>) {
        insertIfAbsent(interactions)
        interactions.forEach { call ->
            val name = call.agentName ?: return@forEach
            backfillAuthorIfMissing(call.mobileSyncId, call.agentId, name)
        }
    }

    @Query("SELECT * FROM interactions WHERE syncStatus = :status ORDER BY deviceCreatedAt ASC")
    suspend fun findBySyncStatus(status: SyncStatus): List<InteractionEntity>

    @Query("SELECT * FROM interactions WHERE mobileSyncId = :id")
    suspend fun findById(id: String): InteractionEntity?

    @Query("SELECT COUNT(*) FROM interactions WHERE syncStatus = :status")
    suspend fun countBySyncStatus(status: SyncStatus): Int

    @Query("SELECT COUNT(*) FROM interactions WHERE syncStatus = :status")
    fun observeCountBySyncStatus(status: SyncStatus): kotlinx.coroutines.flow.Flow<Int>

    /**
     * All interactions for a single client, ordered most-recent first.
     * Backs the activity timeline on PreCall.
     */
    @Query("SELECT * FROM interactions WHERE clientId = :clientId ORDER BY callStartedAt DESC")
    fun observeByClient(clientId: String): kotlinx.coroutines.flow.Flow<List<InteractionEntity>>

    /**
     * Mark one interaction `SYNCED` **only if it is still the row that was
     * pushed**. Returns 1 when marked, 0 when the row changed (or is gone).
     *
     * The outbox reads `PENDING` rows into memory, pushes them and marks them
     * afterwards — with the network call in between. If Post-Call re-saves
     * the row meanwhile (final outcome, `PENDING` again, `confirmedByAgent`
     * set), an unconditional mark would flag as `SYNCED` an outcome the
     * server never received: it would never be pushed and the history sweep
     * could then delete it. Comparing the mutable pushed columns — plus
     * `confirmedByAgent`, the marker of a Post-Call save — leaves such a row
     * `PENDING`, so the next sync pushes the final version (the server
     * upserts by `mobileSyncId`).
     *
     * `IS` (not `=`) for `disconnectCause`: it is nullable and `NULL = NULL`
     * is not true in SQL.
     */
    @Query(
        """
        UPDATE interactions
        SET syncStatus = 'SYNCED'
        WHERE mobileSyncId = :mobileSyncId
          AND syncStatus = 'PENDING'
          AND outcome = :outcome
          AND durationSeconds = :durationSeconds
          AND disconnectCause IS :disconnectCause
          AND confirmedByAgent = :confirmedByAgent
        """,
    )
    suspend fun markSyncedIfUnchanged(
        mobileSyncId: String,
        outcome: CallOutcome,
        durationSeconds: Int,
        disconnectCause: String?,
        confirmedByAgent: Boolean,
    ): Int

    /**
     * [markSyncedIfUnchanged] for a pushed batch, in one transaction.
     * Returns how many rows were actually marked.
     */
    @Transaction
    suspend fun markPushedAsSynced(pushed: List<PushedInteraction>): Int =
        pushed.sumOf {
            markSyncedIfUnchanged(
                mobileSyncId = it.mobileSyncId,
                outcome = it.outcome,
                durationSeconds = it.durationSeconds,
                disconnectCause = it.disconnectCause,
                confirmedByAgent = it.confirmedByAgent,
            )
        }

    /**
     * Most recent interaction the agent never confirmed via Post-Call,
     * within the recovery window (24 h is what the recovery code uses).
     * Drives the orphan-call recovery flow on app start (Phase 7.5).
     */
    @Query(
        """
        SELECT * FROM interactions
        WHERE confirmedByAgent = 0 AND callEndedAt >= :since
        ORDER BY callEndedAt DESC
        LIMIT 1
        """,
    )
    suspend fun findMostRecentUnconfirmed(since: Instant): InteractionEntity?

    @Query("UPDATE interactions SET confirmedByAgent = 1 WHERE mobileSyncId = :id")
    suspend fun markConfirmed(id: String)

    /**
     * Sweep step: any interaction older than the recovery window that
     * is still unconfirmed gets auto-confirmed silently. Prevents
     * eternal re-prompting if the agent ignored the recovery sheet.
     */
    @Query(
        """
        UPDATE interactions
        SET confirmedByAgent = 1
        WHERE confirmedByAgent = 0 AND callEndedAt < :before
        """,
    )
    suspend fun autoConfirmStale(before: Instant): Int
}

/**
 * The state an interaction had when it was read for a push — what
 * [InteractionDao.markPushedAsSynced] compares the current row against.
 */
data class PushedInteraction(
    val mobileSyncId: String,
    val outcome: CallOutcome,
    val durationSeconds: Int,
    val disconnectCause: String?,
    val confirmedByAgent: Boolean,
)
