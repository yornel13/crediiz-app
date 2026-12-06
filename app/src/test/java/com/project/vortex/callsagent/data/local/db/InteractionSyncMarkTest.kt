package com.project.vortex.callsagent.data.local.db

import android.app.Application
import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.data.local.preferences.AuthPreferences
import com.project.vortex.callsagent.data.repository.InteractionRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * The outbox reads PENDING interactions, pushes them and marks them SYNCED
 * afterwards. These tests reproduce what happens when the row changes while
 * the push is in flight — the agent saving Post-Call — against the real DAO
 * SQL: a row the server has not received in its current form must stay
 * PENDING, and therefore must survive the history sweep.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [ROOM_TEST_SDK], application = Application::class)
class InteractionSyncMarkTest {

    private val callAt: Instant = Instant.parse("2026-11-01T09:00:00Z")
    private val laterCycle: Instant = Instant.parse("2026-11-10T12:00:00Z")

    private lateinit var db: AppDatabase
    private lateinit var repo: InteractionRepositoryImpl

    @Before
    fun setUp() {
        db = inMemoryAppDatabase()
        repo = InteractionRepositoryImpl(db.interactionDao(), AuthPreferences(RuntimeEnvironment.getApplication()))
    }

    @After
    fun tearDown() {
        db.close()
    }

    /** The row `CallController` writes at hang-up: placeholder outcome, unconfirmed, PENDING. */
    private suspend fun seedJustEndedCall(disconnectCause: String? = "Remote") {
        db.interactionDao().insert(
            testInteractionEntity(
                id = "call",
                clientId = "client",
                callStartedAt = callAt,
                syncStatus = SyncStatus.PENDING,
                confirmedByAgent = false,
                outcome = CallOutcome.NO_SELECTED,
                disconnectCause = disconnectCause,
            ),
        )
    }

    /** What `PostCallViewModel.save()` does to the interaction. */
    private suspend fun agentSavesPostCall(outcome: CallOutcome) {
        val current = repo.findById("call")!!
        repo.save(current.copy(outcome = outcome, syncStatus = SyncStatus.PENDING))
        repo.markConfirmed("call")
    }

    private suspend fun stored() = db.interactionDao().findById("call")!!

    @Test
    fun `an interaction that did not change while being pushed is marked synced`() = runBlocking {
        seedJustEndedCall()
        val pushed = repo.pendingSync()

        repo.markSynced(pushed)

        assertEquals(SyncStatus.SYNCED, stored().syncStatus)
        assertTrue(repo.pendingSync().isEmpty())
    }

    @Test
    fun `a null disconnect cause still matches`() = runBlocking {
        seedJustEndedCall(disconnectCause = null)
        val pushed = repo.pendingSync()

        repo.markSynced(pushed)

        assertEquals(SyncStatus.SYNCED, stored().syncStatus)
    }

    @Test
    fun `Post-Call saved while the push is in flight keeps the final outcome pending`() = runBlocking {
        seedJustEndedCall()
        val pushed = repo.pendingSync() // read for the request: NO_SELECTED, unconfirmed

        agentSavesPostCall(CallOutcome.INTERESTED) // …POST still in flight
        repo.markSynced(pushed) // server acked the placeholder version

        assertEquals(SyncStatus.PENDING, stored().syncStatus)
        assertEquals(CallOutcome.INTERESTED, stored().outcome)
        // The next sync picks up the final version.
        val next = repo.pendingSync().single()
        assertEquals(CallOutcome.INTERESTED, next.outcome)
        assertTrue(next.confirmedByAgent)

        repo.markSynced(listOf(next))
        assertEquals(SyncStatus.SYNCED, stored().syncStatus)
    }

    @Test
    fun `confirming the same outcome while the push is in flight is pushed again`() = runBlocking {
        // Outcome unchanged, but the row was re-saved by Post-Call: re-pushing
        // it is harmless (server upsert by mobileSyncId) and keeps the rule
        // simple — any Post-Call save after the read invalidates the ack.
        seedJustEndedCall()
        val pushed = repo.pendingSync()

        agentSavesPostCall(CallOutcome.NO_SELECTED)
        repo.markSynced(pushed)

        assertEquals(SyncStatus.PENDING, stored().syncStatus)
    }

    @Test
    fun `the unsent final outcome survives the history sweep of a new cycle`() = runBlocking {
        db.clientDao().upsert(listOf(testClientEntity("client")))
        seedJustEndedCall()
        val pushed = repo.pendingSync()
        agentSavesPostCall(CallOutcome.INTERESTED)
        repo.markSynced(pushed)

        // The client comes back in a new cycle that starts after the call.
        db.clientDao().replaceAllAssigned(listOf(testClientEntity("client", cycleStartedAt = laterCycle)))

        assertEquals(listOf("call"), db.interactionIds())
        assertEquals(CallOutcome.INTERESTED, repo.pendingSync().single().outcome)
    }

    @Test
    fun `an ack for an interaction that is no longer on the device is ignored`() = runBlocking {
        seedJustEndedCall()
        val pushed = repo.pendingSync()
        db.openHelper.writableDatabase.execSQL("DELETE FROM interactions")

        repo.markSynced(pushed)

        assertTrue(db.interactionIds().isEmpty())
    }
}
