package com.project.vortex.callsagent.data.repository

import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.data.local.db.OutboundMessageDao
import com.project.vortex.callsagent.data.local.entity.OutboundMessageEntity
import com.project.vortex.callsagent.domain.repository.OutboundMessageRepository
import com.project.vortex.callsagent.domain.repository.PendingOutboundMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val CHANNEL_WHATSAPP = "WHATSAPP"

@Singleton
class OutboundMessageRepositoryImpl @Inject constructor(
    private val dao: OutboundMessageDao,
) : OutboundMessageRepository {

    override suspend fun recordWhatsAppOpened(
        clientId: String,
        templateKey: String?,
        followUpMobileSyncId: String?,
    ) = withContext(Dispatchers.IO) {
        dao.insert(
            OutboundMessageEntity(
                mobileSyncId = UUID.randomUUID().toString(),
                clientId = clientId,
                channel = CHANNEL_WHATSAPP,
                templateKey = templateKey,
                followUpMobileSyncId = followUpMobileSyncId,
                openedAt = Instant.now(),
                syncStatus = SyncStatus.PENDING,
            ),
        )
    }

    override suspend fun pendingSync(): List<PendingOutboundMessage> = withContext(Dispatchers.IO) {
        dao.findPendingSync().map {
            PendingOutboundMessage(
                mobileSyncId = it.mobileSyncId,
                clientId = it.clientId,
                channel = it.channel,
                templateKey = it.templateKey,
                followUpMobileSyncId = it.followUpMobileSyncId,
                openedAt = it.openedAt.toString(),
            )
        }
    }

    override suspend fun markSynced(mobileSyncIds: List<String>) = withContext(Dispatchers.IO) {
        if (mobileSyncIds.isNotEmpty()) dao.deleteSynced(mobileSyncIds)
    }

    override fun observePendingCount(): Flow<Int> = dao.observeCountPending()
}
