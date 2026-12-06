package com.project.vortex.callsagent.data.local.db

import android.app.Application
import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.data.local.preferences.AuthPreferences
import com.project.vortex.callsagent.data.mapper.toDomain
import com.project.vortex.callsagent.data.repository.InteractionRepositoryImpl
import com.project.vortex.callsagent.presentation.precall.toCallEvent
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * `InteractionRepository.save` stamps the logged-in agent as the call's
 * author (like note authors), and a Post-Call re-save keeps the original one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [ROOM_TEST_SDK], application = Application::class)
class InteractionAuthorStampTest {

    private val at: Instant = Instant.parse("2026-11-01T09:00:00Z")
    private lateinit var db: AppDatabase
    private lateinit var auth: AuthPreferences
    private lateinit var repo: InteractionRepositoryImpl

    @Before
    fun setUp() = runBlocking {
        db = inMemoryAppDatabase()
        auth = AuthPreferences(RuntimeEnvironment.getApplication())
        auth.saveSession(token = "t", agentId = "agent-a", email = "a@x", name = "Ana")
        repo = InteractionRepositoryImpl(db.interactionDao(), auth)
    }

    @After
    fun tearDown() = runBlocking {
        auth.clear()
        db.close()
    }

    private fun newCall() = testInteractionEntity(
        id = "call",
        clientId = "client",
        callStartedAt = at,
        syncStatus = SyncStatus.PENDING,
    ).toDomain()

    @Test
    fun `a new call is stamped with the logged-in agent`() = runBlocking {
        repo.save(newCall())

        val stored = db.interactionDao().findById("call")!!
        assertEquals("agent-a", stored.agentId)
        assertEquals("Ana", stored.agentName)
    }

    @Test
    fun `a re-save keeps the original author`() = runBlocking {
        db.interactionDao().insert(
            testInteractionEntity(id = "call", clientId = "client", callStartedAt = at, syncStatus = SyncStatus.PENDING)
                .copy(agentId = "agent-b", agentName = "Beto"),
        )

        repo.save(newCall().copy(outcome = CallOutcome.INTERESTED))

        val stored = db.interactionDao().findById("call")!!
        assertEquals("agent-b", stored.agentId)
        assertEquals("Beto", stored.agentName)
        assertEquals(CallOutcome.INTERESTED, stored.outcome)
    }

    @Test
    fun `with no session the call is saved without author and counts as own`() = runBlocking {
        auth.clear()

        repo.save(newCall())

        val stored = db.interactionDao().findById("call")!!
        assertNull(stored.agentId)
        assertNull(stored.agentName)
        assertFalse(stored.toDomain().toCallEvent(currentAgentId = "agent-b").byOtherAgent)
    }
}
