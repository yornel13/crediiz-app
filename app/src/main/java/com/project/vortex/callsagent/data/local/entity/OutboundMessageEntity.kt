package com.project.vortex.callsagent.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.project.vortex.callsagent.common.enums.SyncStatus
import java.time.Instant

/**
 * The agent OPENED a message app towards a client from the app (decision B2).
 * Insert-only: pushed once, never edited. Whether the message was actually
 * sent is unknowable.
 */
@Entity(tableName = "outbound_messages")
data class OutboundMessageEntity(
    @PrimaryKey val mobileSyncId: String,
    val clientId: String,
    /** `WHATSAPP`. */
    val channel: String,
    /** Preset message used, e.g. `FOLLOW_UP_NO_ANSWER`; `null` = free text. */
    val templateKey: String?,
    /** Follow-up that prompted it, when there was one. */
    val followUpMobileSyncId: String?,
    val openedAt: Instant,
    val syncStatus: SyncStatus,
)
