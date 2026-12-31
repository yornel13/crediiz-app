package com.project.vortex.callsagent.data.repository

import android.util.Log
import com.project.vortex.callsagent.common.enums.ClientStatus
import com.project.vortex.callsagent.data.error.ErrorMapper
import com.project.vortex.callsagent.data.local.db.AppointmentDao
import com.project.vortex.callsagent.data.local.db.ClientDao
import com.project.vortex.callsagent.data.local.db.FollowUpDao
import com.project.vortex.callsagent.data.mapper.toDomain
import com.project.vortex.callsagent.data.mapper.toDto
import com.project.vortex.callsagent.data.mapper.toEntity
import com.project.vortex.callsagent.data.remote.api.AppointmentsApi
import com.project.vortex.callsagent.data.remote.dto.AppointmentResponse
import com.project.vortex.callsagent.data.remote.dto.LocationNoteDto
import com.project.vortex.callsagent.data.sync.AssignedMirrorLock
import com.project.vortex.callsagent.domain.error.AppointmentError
import com.project.vortex.callsagent.domain.model.Appointment
import com.project.vortex.callsagent.domain.model.AppointmentMessages
import com.project.vortex.callsagent.domain.model.AppointmentRequest
import com.project.vortex.callsagent.domain.model.ScheduledAppointment
import com.project.vortex.callsagent.domain.repository.AppointmentRepository
import com.project.vortex.callsagent.domain.repository.ClientRepository
import com.project.vortex.callsagent.domain.result.OperationResult
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "AppointmentRepo"

/**
 * Online appointment actions mirrored into Room. After each success the local
 * client follows the status the server just set (Citado on scheduling,
 * Interesado on cancelling) and, like `agentStatusChange`, the follow-ups the
 * server closed on leaving Interesado are closed here too, so the agenda does
 * not wait for the next pull.
 *
 * Each action holds [AssignedMirrorLock] across "request + store", so a pull
 * fetched before the action cannot be applied after it. When the server says
 * the appointment changed elsewhere (admin, cascade, another agent), the
 * mirror is refreshed right away instead of waiting for the next pull.
 */
@Singleton
class AppointmentRepositoryImpl @Inject constructor(
    private val api: AppointmentsApi,
    private val dao: AppointmentDao,
    private val clientDao: ClientDao,
    private val followUpDao: FollowUpDao,
    private val errorMapper: ErrorMapper,
    private val mirrorLock: AssignedMirrorLock,
    private val clients: dagger.Lazy<ClientRepository>,
) : AppointmentRepository {

    /** Background re-syncs outlive the screen that triggered them. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun observeForClient(clientId: String): Flow<Appointment?> =
        dao.observeByClient(clientId).map { it?.toDomain() }

    override fun observeAll(): Flow<Map<String, Appointment>> =
        dao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() }.associateBy { it.clientId } }

    override suspend fun schedule(
        clientId: String,
        request: AppointmentRequest,
    ): OperationResult<ScheduledAppointment, AppointmentError> = call("schedule($clientId)") {
        val response = api.schedule(clientId, request.toDto()).data
        val appointment = store(clientId, response.appointment)
        if (clientDao.findById(clientId)?.status != ClientStatus.CITED) {
            clientDao.setStatus(clientId, ClientStatus.CITED, Instant.now())
            followUpDao.cancelActiveForClient(clientId)
        }
        ScheduledAppointment(appointment, response.messages.toDomain())
    }

    override suspend fun updateLocationNote(
        appointment: Appointment,
        note: String,
    ): OperationResult<Appointment, AppointmentError> = call("updateLocationNote(${appointment.id})") {
        store(appointment.clientId, api.updateLocationNote(appointment.id, LocationNoteDto(note.trim())).data)
    }

    override suspend fun cancel(appointment: Appointment): OperationResult<Unit, AppointmentError> =
        call("cancel(${appointment.id})") {
            api.cancel(appointment.id)
            dao.deleteByClient(appointment.clientId)
            if (clientDao.findById(appointment.clientId)?.status == ClientStatus.CITED) {
                clientDao.setStatus(appointment.clientId, ClientStatus.INTERESTED, Instant.now())
            }
        }

    override suspend fun markSigned(appointment: Appointment): OperationResult<Appointment, AppointmentError> =
        call("markSigned(${appointment.id})") {
            store(appointment.clientId, api.markSigned(appointment.id).data)
        }

    override suspend fun messages(appointmentId: String): OperationResult<AppointmentMessages, AppointmentError> =
        call("messages($appointmentId)", writes = false) { api.messages(appointmentId).data.toDomain() }

    /** Writes the server's answer; a value this build does not know is still stored, but not shown. */
    private suspend fun store(clientId: String, response: AppointmentResponse): Appointment {
        val entity = response.toEntity(clientId)
        dao.upsert(entity)
        return entity.toDomain() ?: error("Unknown appointment value from the server")
    }

    private suspend fun <T> call(
        label: String,
        writes: Boolean = true,
        block: suspend () -> T,
    ): OperationResult<T, AppointmentError> = withContext(Dispatchers.IO) {
        val result = try {
            OperationResult.Success(if (writes) mirrorLock.mutex.withLock { block() } else block())
        } catch (err: Throwable) {
            Log.w(TAG, "$label failed", err)
            OperationResult.Failure(errorMapper.toAppointmentError(err))
        }
        // Not awaited (the error shows at once) and outside the lock (the pull takes it).
        if (result is OperationResult.Failure && result.error.meansChangedElsewhere()) {
            scope.launch { clients.get().refreshAssigned() }
        }
        result
    }

    private fun AppointmentError.meansChangedElsewhere(): Boolean =
        this == AppointmentError.NotEditable ||
            this == AppointmentError.NotFound ||
            this == AppointmentError.NotAssigned ||
            this == AppointmentError.NotEligible
}
