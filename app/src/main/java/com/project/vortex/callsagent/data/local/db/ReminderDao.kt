package com.project.vortex.callsagent.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.project.vortex.callsagent.data.local.entity.ReminderEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface ReminderDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reminder: ReminderEntity)

    /** Server rows never overwrite a local change still waiting to be pushed. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(reminders: List<ReminderEntity>)

    @Query("SELECT * FROM reminders WHERE mobileSyncId = :id")
    suspend fun findById(id: String): ReminderEntity?

    /** Every reminder on the device (pending, done and cancelled), by time. */
    @Query("SELECT * FROM reminders ORDER BY scheduledAt ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE clientId = :clientId ORDER BY scheduledAt ASC")
    fun observeForClient(clientId: String): Flow<List<ReminderEntity>>

    /** What the alert scheduler needs: every reminder still to happen. */
    @Query("SELECT * FROM reminders WHERE status = 'PENDING' ORDER BY scheduledAt ASC")
    fun observePending(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE syncStatus = 'PENDING'")
    suspend fun findPendingSync(): List<ReminderEntity>

    /**
     * Local mirror of the server cascade when the client becomes REMOVED
     * (Desistido): every PENDING reminder of the client is cancelled with
     * `CLIENT_REMOVED`, so its alarm goes away at once. Rows the server
     * already has stay SYNCED (the server cancelled them too); a row still
     * waiting to be pushed gets a newer [ReminderEntity.deviceUpdatedAt] so
     * the push carries the cancellation instead of a live reminder.
     */
    @Query(
        """
        UPDATE reminders
        SET status = 'CANCELLED', cancelReason = 'CLIENT_REMOVED', cancelledAt = :now,
            doneAt = NULL,
            deviceUpdatedAt = CASE WHEN syncStatus = 'PENDING' THEN :now ELSE deviceUpdatedAt END
        WHERE clientId = :clientId AND status = 'PENDING'
        """,
    )
    suspend fun cancelPendingForRemovedClient(clientId: String, now: Instant): Int

    @Query("SELECT COUNT(*) FROM reminders WHERE syncStatus = 'PENDING'")
    fun observeCountPending(): Flow<Int>

    /**
     * Marks a pushed reminder SYNCED only if it was not edited again while
     * the push was in flight: a newer edit has a newer [deviceUpdatedAt] and
     * must go out on the next sync.
     */
    @Query(
        """
        UPDATE reminders SET syncStatus = 'SYNCED'
        WHERE mobileSyncId = :id AND deviceUpdatedAt = :pushedUpdatedAt
        """,
    )
    suspend fun markSyncedIfUnchanged(id: String, pushedUpdatedAt: Instant): Int

    /**
     * The server snapshot replaces every SYNCED row; rows with a change not
     * pushed yet stay as they are (the push wins, then the next pull agrees).
     */
    @Transaction
    suspend fun replaceSynced(fromServer: List<ReminderEntity>) {
        deleteSynced()
        insertIfAbsent(fromServer)
    }

    @Query("DELETE FROM reminders WHERE syncStatus = 'SYNCED'")
    suspend fun deleteSynced()
}
