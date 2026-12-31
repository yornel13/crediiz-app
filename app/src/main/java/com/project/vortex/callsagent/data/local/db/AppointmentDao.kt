package com.project.vortex.callsagent.data.local.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.project.vortex.callsagent.data.local.entity.AppointmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppointmentDao {

    @Query("SELECT * FROM appointments WHERE clientId = :clientId")
    fun observeByClient(clientId: String): Flow<AppointmentEntity?>

    @Query("SELECT * FROM appointments")
    fun observeAll(): Flow<List<AppointmentEntity>>

    @Upsert
    suspend fun upsert(appointment: AppointmentEntity)

    @Query("DELETE FROM appointments WHERE clientId = :clientId")
    suspend fun deleteByClient(clientId: String)

    @Query("DELETE FROM appointments")
    suspend fun deleteAll()

    @Upsert
    suspend fun upsertAll(appointments: List<AppointmentEntity>)

    /** The assigned pull is the whole truth: what it does not carry is gone. */
    @Transaction
    suspend fun replaceAll(appointments: List<AppointmentEntity>) {
        deleteAll()
        upsertAll(appointments)
    }
}
