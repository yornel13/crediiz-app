package com.project.vortex.callsagent.domain.model

import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.common.enums.SyncStatus
import java.time.Instant

data class Reminder(
    val mobileSyncId: String,
    /** `null` = free reminder. */
    val clientId: String?,
    val clientName: String?,
    val clientPhone: String?,
    val note: String,
    val scheduledAt: Instant,
    val status: ReminderStatus,
    val doneAt: Instant?,
    val cancelledAt: Instant?,
    val cancelReason: String?,
    val deviceCreatedAt: Instant,
    val deviceUpdatedAt: Instant,
    val syncStatus: SyncStatus,
) {
    /** PENDING whose time already passed. Never stored: derived against [now]. */
    fun isOverdue(now: Instant): Boolean = status == ReminderStatus.PENDING && scheduledAt.isBefore(now)

    /** The server cancelled it (the agent lost the client, or it became REMOVED). */
    val cancelledByServer: Boolean
        get() = status == ReminderStatus.CANCELLED && cancelReason != null && cancelReason != CANCEL_REASON_AGENT

    /**
     * The server cancelled it because the admin transferred the client to
     * another agent (keeps its cycle) — a [cancelledByServer] case with its
     * own label, distinct from a reassignment.
     */
    val cancelledByTransfer: Boolean
        get() = status == ReminderStatus.CANCELLED && cancelReason == CANCEL_REASON_CLIENT_TRANSFERRED

    /**
     * The server cancelled it because the client became REMOVED (Desistido) —
     * a [cancelledByServer] case with its own label.
     */
    val cancelledByRemoval: Boolean
        get() = status == ReminderStatus.CANCELLED && cancelReason == CANCEL_REASON_CLIENT_REMOVED

    companion object {
        const val NOTE_MAX_LENGTH = 500
        const val CANCEL_REASON_AGENT = "AGENT"
        const val CANCEL_REASON_CLIENT_TRANSFERRED = "CLIENT_TRANSFERRED"
        const val CANCEL_REASON_CLIENT_REMOVED = "CLIENT_REMOVED"
    }
}
