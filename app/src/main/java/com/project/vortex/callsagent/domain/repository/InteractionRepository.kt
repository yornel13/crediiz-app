package com.project.vortex.callsagent.domain.repository

import com.project.vortex.callsagent.domain.model.Interaction
import java.time.Instant

interface InteractionRepository {

    /**
     * Upsert a call interaction locally with `syncStatus = PENDING`. The DAO
     * uses `OnConflictStrategy.REPLACE`, so saving an existing
     * `mobileSyncId` updates the row in place — used by Post-Call to amend
     * the outcome captured during the call.
     */
    suspend fun save(interaction: Interaction)

    /** Look up a single interaction by its local mobile-sync id. */
    suspend fun findById(mobileSyncId: String): Interaction?

    /** All pending-sync interactions (to be pushed on next sync). */
    suspend fun pendingSync(): List<Interaction>

    /**
     * Mark as SYNCED the interactions the server acknowledged. [pushed] are
     * the very instances returned by [pendingSync] that went out in the
     * request: an interaction that changed on the device since then (the
     * agent saved Post-Call while the push was in flight) is left PENDING so
     * its final version is pushed by the next sync instead of being lost.
     */
    suspend fun markSynced(pushed: List<Interaction>)

    suspend fun countPending(): Int

    /** Live count of PENDING-sync interactions — drives the sync indicator. */
    fun observePendingCount(): kotlinx.coroutines.flow.Flow<Int>

    /**
     * All interactions for a single client, ordered most-recent first.
     * Backs the per-client activity timeline on PreCall.
     */
    fun observeByClient(clientId: String): kotlinx.coroutines.flow.Flow<List<Interaction>>

    /**
     * Phase 7.5 — orphan-call recovery.
     *
     * Returns the most recent interaction the agent never confirmed
     * via Post-Call save (within the [since] window). Used at app
     * start to surface a Post-Call screen for any call that ended
     * without the agent finishing the wrap-up (app crashed, force
     * killed, battery died, etc.).
     */
    suspend fun findMostRecentUnconfirmed(since: Instant): Interaction?

    /**
     * Mark the interaction as confirmed by the agent. Called from
     * `PostCallViewModel.save()` so subsequent app launches stop
     * surfacing this interaction as a recovery candidate.
     */
    suspend fun markConfirmed(mobileSyncId: String)

    /**
     * Sweep step: auto-confirm interactions whose `callEndedAt` is
     * older than [before]. Run at app start to prevent eternal
     * recovery prompts for calls the agent will never wrap up.
     * Returns the number of rows updated.
     */
    suspend fun autoConfirmStale(before: Instant): Int
}
