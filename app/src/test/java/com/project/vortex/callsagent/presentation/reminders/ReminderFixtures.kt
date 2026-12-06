package com.project.vortex.callsagent.presentation.reminders

import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.domain.model.Reminder
import java.time.Instant

internal fun reminder(
    id: String,
    at: String,
    status: ReminderStatus = ReminderStatus.PENDING,
    clientId: String? = null,
) = Reminder(
    mobileSyncId = id,
    clientId = clientId,
    clientName = clientId?.let { "Cliente $it" },
    clientPhone = null,
    note = "note $id",
    scheduledAt = Instant.parse(at),
    status = status,
    doneAt = null,
    cancelledAt = null,
    cancelReason = null,
    deviceCreatedAt = Instant.EPOCH,
    deviceUpdatedAt = Instant.EPOCH,
    syncStatus = SyncStatus.SYNCED,
)
