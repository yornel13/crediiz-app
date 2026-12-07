package com.project.vortex.callsagent.data.local.db

import androidx.room.Query

/**
 * Set-based sweep that removes from the device the local history
 * (interactions, notes, follow-ups, local status-change audit) the agent must
 * no longer see. Runs on EVERY assigned-set pull, inside the same transaction
 * that mirrors `clients` ([ClientDao.replaceAllAssigned]) — which is why it is
 * mixed into [ClientDao] instead of being a standalone DAO: a Room
 * `@Transaction` method can only reach its own DAO's queries.
 *
 * A row is swept when it is **already pushed** and either:
 *  - its client is no longer in `clients` (unassigned / hard-deleted), or
 *  - it is dated before its client's `cycleStartedAt` (it belongs to a
 *    previous work cycle; a `NULL` cycle means "since forever" and sweeps
 *    nothing — the comparison with NULL is never true).
 *
 * ## The rule that must never break
 *
 * **Nothing the server has not received is ever deleted.** "Already pushed"
 * is spelled once per table in the constants below and every DELETE embeds it:
 *  - interaction: `SYNCED` **and** confirmed by the agent. An unconfirmed row
 *    is still inside the Post-Call / orphan-recovery flow, which re-saves it
 *    as `PENDING` with the final outcome; deleting it would lose that edit;
 *  - note: `SYNCED`;
 *  - follow-up: creation `SYNCED` **and** completion `SYNCED` (a completion
 *    marked locally is its own outbox item);
 *  - `local_agent_status_changes`: no outbox state — rows are written only
 *    after the server accepted the change and are never pushed.
 *
 * A row that is not pushed yet is simply left for a later pull: because the
 * sweep is not tied to the moment the cycle changes, it is removed as soon as
 * it becomes pushed (same for history that a late hydration re-inserts).
 *
 * ## Cost
 *
 * One statement per table, each a single scan of that history table with a
 * primary-key probe into `clients` per row — independent of how many clients
 * were reassigned. No per-client query, no ids loaded into memory, and no
 * `clientId` index needed (the probe goes history → `clients.id`, never the
 * other way). `id` is the NOT NULL primary key, so `NOT IN` is NULL-safe.
 *
 * The SQL itself is executed against a real SQLite in
 * `ClientDaoReplaceAllAssignedTest`.
 */
interface LocalHistoryPurgeQueries {

    @Query(
        """
        DELETE FROM interactions
        WHERE $INTERACTION_ALREADY_PUSHED
          AND (
            clientId NOT IN (SELECT id FROM clients)
            OR callStartedAt < (
              SELECT c.cycleStartedAt FROM clients c WHERE c.id = interactions.clientId
            )
          )
        """,
    )
    suspend fun sweepPushedInteractions(): Int

    @Query(
        """
        DELETE FROM notes
        WHERE $NOTE_ALREADY_PUSHED
          AND (
            clientId NOT IN (SELECT id FROM clients)
            OR deviceCreatedAt < (
              SELECT c.cycleStartedAt FROM clients c WHERE c.id = notes.clientId
            )
          )
        """,
    )
    suspend fun sweepPushedNotes(): Int

    @Query(
        """
        DELETE FROM follow_ups
        WHERE $FOLLOW_UP_ALREADY_PUSHED
          AND (
            clientId NOT IN (SELECT id FROM clients)
            OR deviceCreatedAt < (
              SELECT c.cycleStartedAt FROM clients c WHERE c.id = follow_ups.clientId
            )
          )
        """,
    )
    suspend fun sweepPushedFollowUps(): Int

    @Query(
        """
        DELETE FROM local_agent_status_changes
        WHERE clientId NOT IN (SELECT id FROM clients)
           OR timestamp < (
             SELECT c.cycleStartedAt FROM clients c
             WHERE c.id = local_agent_status_changes.clientId
           )
        """,
    )
    suspend fun sweepStatusChanges(): Int

    /**
     * Run the whole sweep. Must be called AFTER `clients` has been brought in
     * line with the server (rows upserted with their current `cycleStartedAt`,
     * departed clients deleted) and inside that same transaction.
     */
    suspend fun sweepLocalHistory() {
        sweepPushedInteractions()
        sweepPushedNotes()
        sweepPushedFollowUps()
        sweepStatusChanges()
    }
}

/** "The server already holds everything the device knows about this row." */
internal const val INTERACTION_ALREADY_PUSHED = "syncStatus = 'SYNCED' AND confirmedByAgent = 1"
internal const val NOTE_ALREADY_PUSHED = "syncStatus = 'SYNCED'"
internal const val FOLLOW_UP_ALREADY_PUSHED =
    "syncStatus = 'SYNCED' AND completionSyncStatus = 'SYNCED'"

/**
 * Max ids bound to one `IN (:ids)` statement. SQLite caps bound variables per
 * statement (999 on the SQLite shipped with Android 11, our minSdk), and Room
 * does not split the list for us.
 */
internal const val SQL_ID_CHUNK_SIZE = 500
