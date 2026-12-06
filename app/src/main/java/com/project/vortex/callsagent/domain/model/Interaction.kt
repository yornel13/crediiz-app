package com.project.vortex.callsagent.domain.model

import com.project.vortex.callsagent.common.enums.CallDirection
import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.SyncStatus
import java.time.Instant

data class Interaction(
    val mobileSyncId: String,
    val clientId: String,
    val direction: CallDirection = CallDirection.OUTBOUND,
    val callStartedAt: Instant,
    val callEndedAt: Instant,
    val durationSeconds: Int,
    val outcome: CallOutcome,
    val disconnectCause: String?,
    val deviceCreatedAt: Instant,
    val syncStatus: SyncStatus,
    /**
     * Whether the agent confirmed the outcome in Post-Call. Read-only
     * snapshot of the stored row: `InteractionRepository.save` ignores it
     * (the flag only moves through `markConfirmed` / `autoConfirmStale`).
     * It travels with the model so the sync can tell whether the row it
     * pushed is still the row on the device (`markSynced`).
     */
    val confirmedByAgent: Boolean = false,
    /**
     * Who made the call — read-only snapshot of the stored row.
     * `InteractionRepository.save` stamps the logged-in agent when these
     * are null. Null on pre-v16 rows that were never backfilled.
     */
    val agentId: String? = null,
    val agentName: String? = null,
)
