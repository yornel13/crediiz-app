package com.project.vortex.callsagent.data.mapper

import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.data.local.entity.ReminderEntity
import com.project.vortex.callsagent.data.remote.dto.ReminderResponse
import com.project.vortex.callsagent.data.remote.dto.SyncReminderDto
import com.project.vortex.callsagent.domain.model.Reminder

// ─── Server → Entity (pull) ────────────────────────────────────────────────
fun ReminderResponse.toEntity(): ReminderEntity = ReminderEntity(
    mobileSyncId = mobileSyncId,
    clientId = client?.id,
    clientName = client?.name,
    clientPhone = client?.phone,
    note = note,
    scheduledAt = scheduledAt.toInstant(),
    status = runCatching { ReminderStatus.valueOf(status) }.getOrDefault(ReminderStatus.PENDING),
    doneAt = doneAt.toInstantOrNull(),
    cancelledAt = cancelledAt.toInstantOrNull(),
    cancelReason = cancelReason,
    deviceCreatedAt = deviceCreatedAt.toInstant(),
    deviceUpdatedAt = deviceUpdatedAt.toInstant(),
    syncStatus = SyncStatus.SYNCED,
)

// ─── Entity ↔ Domain ───────────────────────────────────────────────────────
fun ReminderEntity.toDomain(): Reminder = Reminder(
    mobileSyncId = mobileSyncId,
    clientId = clientId,
    clientName = clientName,
    clientPhone = clientPhone,
    note = note,
    scheduledAt = scheduledAt,
    status = status,
    doneAt = doneAt,
    cancelledAt = cancelledAt,
    cancelReason = cancelReason,
    deviceCreatedAt = deviceCreatedAt,
    deviceUpdatedAt = deviceUpdatedAt,
    syncStatus = syncStatus,
)

fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
    mobileSyncId = mobileSyncId,
    clientId = clientId,
    clientName = clientName,
    clientPhone = clientPhone,
    note = note,
    scheduledAt = scheduledAt,
    status = status,
    doneAt = doneAt,
    cancelledAt = cancelledAt,
    cancelReason = cancelReason,
    deviceCreatedAt = deviceCreatedAt,
    deviceUpdatedAt = deviceUpdatedAt,
    syncStatus = syncStatus,
)

// ─── Domain → Sync DTO ─────────────────────────────────────────────────────
fun Reminder.toSyncDto(): SyncReminderDto = SyncReminderDto(
    mobileSyncId = mobileSyncId,
    clientId = clientId,
    note = note,
    scheduledAt = scheduledAt.toString(),
    status = status.name,
    doneAt = doneAt?.toString(),
    deviceCreatedAt = deviceCreatedAt.toString(),
    deviceUpdatedAt = deviceUpdatedAt.toString(),
)
