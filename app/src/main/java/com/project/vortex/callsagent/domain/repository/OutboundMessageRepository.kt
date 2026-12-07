package com.project.vortex.callsagent.domain.repository

import kotlinx.coroutines.flow.Flow

/** Records that the agent opened WhatsApp towards a client (decision B2). */
interface OutboundMessageRepository {

    suspend fun recordWhatsAppOpened(clientId: String, templateKey: String?, followUpMobileSyncId: String?)

    suspend fun pendingSync(): List<PendingOutboundMessage>

    suspend fun markSynced(mobileSyncIds: List<String>)

    fun observePendingCount(): Flow<Int>
}

/** An opening waiting to be pushed. */
data class PendingOutboundMessage(
    val mobileSyncId: String,
    val clientId: String,
    val channel: String,
    val templateKey: String?,
    val followUpMobileSyncId: String?,
    val openedAt: String,
)
