package com.project.vortex.callsagent.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.common.enums.SyncStatus
import java.time.Instant

/**
 * A note the agent leaves to themself for a given time (RF-02), optionally
 * tied to a client. The device owns it: every change bumps
 * [deviceUpdatedAt] and the full state is pushed again (last write wins on
 * the server). The server may cancel it on its own when the agent loses the
 * client ([cancelReason] `CLIENT_REASSIGNED` / `CLIENT_UNASSIGNED` /
 * `CLIENT_TRANSFERRED`) or when the client becomes REMOVED (`CLIENT_REMOVED`).
 */
@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey val mobileSyncId: String,
    /** `null` = free reminder, not tied to a client. */
    val clientId: String?,
    val clientName: String?,
    val clientPhone: String?,
    val note: String,
    val scheduledAt: Instant,
    val status: ReminderStatus,
    val doneAt: Instant?,
    val cancelledAt: Instant?,
    /** `AGENT`, `CLIENT_REASSIGNED`, `CLIENT_UNASSIGNED`, `CLIENT_TRANSFERRED` or `CLIENT_REMOVED`. */
    val cancelReason: String?,
    val deviceCreatedAt: Instant,
    val deviceUpdatedAt: Instant,
    val syncStatus: SyncStatus,
)
