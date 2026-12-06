package com.project.vortex.callsagent.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.project.vortex.callsagent.data.local.entity.OutboundMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OutboundMessageDao {

    @Insert
    suspend fun insert(message: OutboundMessageEntity)

    @Query("SELECT * FROM outbound_messages WHERE syncStatus = 'PENDING'")
    suspend fun findPendingSync(): List<OutboundMessageEntity>

    @Query("SELECT COUNT(*) FROM outbound_messages WHERE syncStatus = 'PENDING'")
    fun observeCountPending(): Flow<Int>

    /** Insert-only rows: once the server has them they are not needed anymore. */
    @Query("DELETE FROM outbound_messages WHERE mobileSyncId IN (:ids)")
    suspend fun deleteSynced(ids: List<String>)
}
