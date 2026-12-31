package com.project.vortex.callsagent.data.local.db

import com.project.vortex.callsagent.data.local.entity.AppointmentEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory [AppointmentDao] for repository tests: one row per client, like the table. */
class InMemoryAppointmentDao : AppointmentDao {

    val rows = MutableStateFlow<Map<String, AppointmentEntity>>(emptyMap())

    override fun observeByClient(clientId: String): Flow<AppointmentEntity?> = rows.map { it[clientId] }

    override fun observeAll(): Flow<List<AppointmentEntity>> = rows.map { it.values.toList() }

    override suspend fun upsert(appointment: AppointmentEntity) {
        rows.value = rows.value + (appointment.clientId to appointment)
    }

    override suspend fun deleteByClient(clientId: String) {
        rows.value = rows.value - clientId
    }

    override suspend fun deleteAll() {
        rows.value = emptyMap()
    }

    override suspend fun upsertAll(appointments: List<AppointmentEntity>) {
        rows.value = rows.value + appointments.associateBy { it.clientId }
    }

    override suspend fun replaceAll(appointments: List<AppointmentEntity>) {
        rows.value = appointments.associateBy { it.clientId }
    }
}
