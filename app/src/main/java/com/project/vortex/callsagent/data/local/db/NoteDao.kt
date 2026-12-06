package com.project.vortex.callsagent.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.data.local.entity.NoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity)

    /**
     * Server-hydration insert. IGNORE (not REPLACE) on purpose: an existing
     * row is either a PENDING local write the server hasn't seen (replacing
     * it with the stale server copy would silently destroy it and it would
     * never push) or an already-hydrated/SYNCED row that can't differ —
     * notes are append-only in this domain. Never clobber local state.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(notes: List<NoteEntity>)

    /**
     * Fills the author snapshot of an already-stored note that has none
     * (rows written before v13). Only `SYNCED` rows: a `PENDING` row is a
     * local write the hydration never touches. Returns 1 when filled.
     */
    @Query(
        """
        UPDATE notes
        SET authorId = :authorId, authorName = :authorName, authorRole = :authorRole
        WHERE mobileSyncId = :mobileSyncId
          AND syncStatus = 'SYNCED'
          AND authorName IS NULL
        """,
    )
    suspend fun backfillAuthorIfMissing(
        mobileSyncId: String,
        authorId: String?,
        authorName: String,
        authorRole: String?,
    ): Int

    /**
     * Server-hydration merge: [insertIfAbsent] for new rows, then the author
     * backfill for existing ones — nothing else of an existing row changes.
     */
    @Transaction
    suspend fun mergeFromServer(notes: List<NoteEntity>) {
        insertIfAbsent(notes)
        notes.forEach { note ->
            val name = note.authorName ?: return@forEach
            backfillAuthorIfMissing(note.mobileSyncId, note.authorId, name, note.authorRole)
        }
    }

    @Query("SELECT * FROM notes WHERE clientId = :clientId ORDER BY deviceCreatedAt DESC")
    fun observeByClient(clientId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE syncStatus = :status ORDER BY deviceCreatedAt ASC")
    suspend fun findBySyncStatus(status: SyncStatus): List<NoteEntity>

    @Query("SELECT COUNT(*) FROM notes WHERE syncStatus = :status")
    suspend fun countBySyncStatus(status: SyncStatus): Int

    @Query("SELECT COUNT(*) FROM notes WHERE syncStatus = :status")
    fun observeCountBySyncStatus(status: SyncStatus): kotlinx.coroutines.flow.Flow<Int>

    @Query("UPDATE notes SET syncStatus = :status WHERE mobileSyncId IN (:ids)")
    suspend fun markSyncStatus(ids: List<String>, status: SyncStatus)
}
