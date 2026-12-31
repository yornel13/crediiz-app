package com.project.vortex.callsagent.data.repository

import com.project.vortex.callsagent.common.telemetry.TelemetryLogger
import com.project.vortex.callsagent.data.error.ErrorMapper
import com.project.vortex.callsagent.data.local.db.InMemoryAppointmentDao
import com.project.vortex.callsagent.data.local.db.InMemoryClientDao
import com.project.vortex.callsagent.data.remote.api.ClientsApi
import com.project.vortex.callsagent.data.remote.dto.AgentStatusChangeDto
import com.project.vortex.callsagent.data.remote.dto.ApiEnvelope
import com.project.vortex.callsagent.data.remote.dto.ClientActivityResponse
import com.project.vortex.callsagent.data.remote.dto.ClientResponse
import com.project.vortex.callsagent.data.remote.dto.StatusHistoryResponse
import com.project.vortex.callsagent.data.remote.dto.UpsertQuotationDto
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import com.project.vortex.callsagent.data.sync.AssignedMirrorLock

/**
 * [ClientRepositoryImpl.refreshAssigned] must apply server snapshots in the
 * order they were fetched. Several callers pull concurrently (sync, the
 * Clients screen, login); if "fetch" and "apply" were not one critical
 * section, a response fetched first could be applied last and roll the local
 * mirror back to stale data.
 */
class ClientRepositoryRefreshAssignedTest {

    private val dao = InMemoryClientDao()
    private val api = GatedClientsApi()

    private val repo = ClientRepositoryImpl(
        api = api,
        dao = dao,
        statusChangeDao = unused(),
        followUpDao = unused(),
        reminderDao = unused(),
        appointmentDao = InMemoryAppointmentDao(),
        errorMapper = ErrorMapper(Moshi.Builder().build(), TelemetryLogger()),
        mirrorLock = AssignedMirrorLock(),
    )

    @Test
    fun `a second pull does not start fetching until the first one has been applied`() = runBlocking {
        api.respond(call = 1, attempts = 1) // older snapshot
        api.respond(call = 2, attempts = 2) // newer snapshot

        val first = async { repo.refreshAssigned() }
        withTimeout(TIMEOUT_MS) { api.started(1).await() }
        val second = async { repo.refreshAssigned() }

        // The first request is still in flight: the second pull must be
        // waiting for the lock, not racing it on the network.
        delay(SETTLE_MS)
        assertEquals(1, api.fetches.get())
        assertTrue(dao.clients.isEmpty())

        api.release(1)
        withTimeout(TIMEOUT_MS) { api.started(2).await() }
        // By the time the second request goes out, the first is on disk.
        assertEquals(1, dao.clients.getValue(CLIENT_ID).agentCallAttempts)

        api.release(2)
        assertTrue(first.await().isSuccess)
        assertTrue(second.await().isSuccess)
        assertEquals(2, api.fetches.get())
        assertEquals(2, dao.clients.getValue(CLIENT_ID).agentCallAttempts)
    }

    @Test
    fun `a failed pull releases the lock for the next one`() = runBlocking {
        api.fail(call = 1, error = IOException("offline"))
        api.respond(call = 2, attempts = 3)
        api.release(1)
        api.release(2)

        val failed = repo.refreshAssigned()
        val ok = withTimeout(TIMEOUT_MS) { repo.refreshAssigned() }

        assertTrue(failed.isFailure)
        assertTrue(ok.isSuccess)
        assertEquals(3, dao.clients.getValue(CLIENT_ID).agentCallAttempts)
    }

    // ─── Fakes ──────────────────────────────────────────────────────────────

    /** `getAssigned` call N blocks until [release]d, then answers what was scripted for N. */
    private class GatedClientsApi : ClientsApi {
        val fetches = AtomicInteger(0)
        private val started = ConcurrentHashMap<Int, CompletableDeferred<Unit>>()
        private val gates = ConcurrentHashMap<Int, CompletableDeferred<Unit>>()
        private val answers = ConcurrentHashMap<Int, () -> List<ClientResponse>>()

        fun started(call: Int): CompletableDeferred<Unit> =
            started.getOrPut(call) { CompletableDeferred() }

        fun release(call: Int) {
            gates.getOrPut(call) { CompletableDeferred() }.complete(Unit)
        }

        fun respond(call: Int, attempts: Int) {
            answers[call] = { listOf(clientResponse(CLIENT_ID, attempts)) }
        }

        fun fail(call: Int, error: Throwable) {
            answers[call] = { throw error }
        }

        override suspend fun getAssigned(status: String?): ApiEnvelope<List<ClientResponse>> {
            val call = fetches.incrementAndGet()
            started(call).complete(Unit)
            gates.getOrPut(call) { CompletableDeferred() }.await()
            return ApiEnvelope(data = answers.getValue(call).invoke(), statusCode = 200)
        }

        override suspend fun getStatusHistory(
            clientId: String,
            page: Int,
            limit: Int,
        ): ApiEnvelope<StatusHistoryResponse> = error("not used")

        override suspend fun getActivity(
            clientId: String,
            limit: Int,
        ): ApiEnvelope<ClientActivityResponse> = error("not used")

        override suspend fun upsertQuotation(
            clientId: String,
            body: UpsertQuotationDto,
        ): ApiEnvelope<ClientResponse> = error("not used")

        override suspend fun agentStatusChange(
            clientId: String,
            body: AgentStatusChangeDto,
        ): ApiEnvelope<ClientResponse> = error("not used")
    }

    private companion object {
        const val CLIENT_ID = "client-1"
        const val TIMEOUT_MS = 5_000L
        const val SETTLE_MS = 150L

        /** A collaborator the code under test must not touch. */
        inline fun <reified T> unused(): T = Proxy.newProxyInstance(
            T::class.java.classLoader,
            arrayOf(T::class.java),
        ) { _, method, _ -> error("${method.name} must not be called") } as T

        fun clientResponse(id: String, agentCallAttempts: Int): ClientResponse = ClientResponse(
            id = id,
            name = "Stub",
            phone = "0",
            cedula = null,
            ssNumber = null,
            salary = null,
            status = "PENDING",
            removalReason = null,
            assignedTo = null,
            assignedAt = null,
            callAttempts = agentCallAttempts,
            agentCallAttempts = agentCallAttempts,
            lastCalledAt = null,
            lastOutcome = null,
            lastNote = null,
            queueOrder = 0,
            extraData = null,
            quotation = null,
            uploadBatchId = null,
            createdAt = "2026-05-14T00:00:00Z",
            updatedAt = "2026-05-14T00:00:00Z",
        )
    }
}
