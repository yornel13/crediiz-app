package com.project.vortex.callsagent.data.local.db

import android.app.Application
import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.SyncStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * Activity hydration (`mergeFromServer`) against the real DAO SQL: new rows
 * are inserted, and the ONLY change to an existing row is filling a missing
 * author on a SYNCED row — so history inherited through a client transfer is
 * attributed even when it was cached before the author columns existed.
 * PENDING rows and rows that already have an author are never touched.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [ROOM_TEST_SDK], application = Application::class)
class HydrationAuthorBackfillTest {

    private val at: Instant = Instant.parse("2026-11-01T09:00:00Z")
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = inMemoryAppDatabase()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun serverCall(id: String, outcome: CallOutcome = CallOutcome.NO_ANSWER) =
        testInteractionEntity(id = id, clientId = "client", callStartedAt = at, outcome = outcome)
            .copy(agentId = "agent-a", agentName = "Ana")

    private fun serverNote(id: String) =
        testNoteEntity(id = id, clientId = "client", deviceCreatedAt = at)
            .copy(authorId = "agent-a", authorName = "Ana", authorRole = "AGENT", content = "server")

    // ─── Calls ──────────────────────────────────────────────────────────────

    @Test
    fun `a new call is inserted with its author`() = runBlocking {
        db.interactionDao().mergeFromServer(listOf(serverCall("call")))

        val stored = db.interactionDao().findById("call")!!
        assertEquals("agent-a", stored.agentId)
        assertEquals("Ana", stored.agentName)
    }

    @Test
    fun `a synced call cached without author gets it, and nothing else changes`() = runBlocking {
        db.interactionDao().insert(
            testInteractionEntity(id = "call", clientId = "client", callStartedAt = at, outcome = CallOutcome.INTERESTED),
        )

        db.interactionDao().mergeFromServer(listOf(serverCall("call", outcome = CallOutcome.NO_ANSWER)))

        val stored = db.interactionDao().findById("call")!!
        assertEquals("agent-a", stored.agentId)
        assertEquals("Ana", stored.agentName)
        assertEquals(CallOutcome.INTERESTED, stored.outcome)
    }

    @Test
    fun `a pending call is never modified by hydration`() = runBlocking {
        db.interactionDao().insert(
            testInteractionEntity(id = "call", clientId = "client", callStartedAt = at, syncStatus = SyncStatus.PENDING),
        )

        db.interactionDao().mergeFromServer(listOf(serverCall("call")))

        val stored = db.interactionDao().findById("call")!!
        assertNull(stored.agentId)
        assertNull(stored.agentName)
        assertEquals(SyncStatus.PENDING, stored.syncStatus)
    }

    @Test
    fun `a call that already has an author keeps it`() = runBlocking {
        db.interactionDao().insert(
            testInteractionEntity(id = "call", clientId = "client", callStartedAt = at)
                .copy(agentId = "agent-b", agentName = "Beto"),
        )

        db.interactionDao().mergeFromServer(listOf(serverCall("call")))

        assertEquals("Beto", db.interactionDao().findById("call")!!.agentName)
    }

    @Test
    fun `a server call without author name leaves the cached row as it was`() = runBlocking {
        db.interactionDao().insert(testInteractionEntity(id = "call", clientId = "client", callStartedAt = at))

        db.interactionDao().mergeFromServer(listOf(serverCall("call").copy(agentName = null)))

        assertNull(db.interactionDao().findById("call")!!.agentId)
    }

    // ─── Notes (author nullable on rows cached before v13) ──────────────────

    @Test
    fun `a synced note cached without author gets it, and nothing else changes`() = runBlocking {
        db.noteDao().insert(testNoteEntity(id = "note", clientId = "client", deviceCreatedAt = at))

        db.noteDao().mergeFromServer(listOf(serverNote("note")))

        val stored = db.noteDao().findBySyncStatus(SyncStatus.SYNCED).single()
        assertEquals("agent-a", stored.authorId)
        assertEquals("Ana", stored.authorName)
        assertEquals("AGENT", stored.authorRole)
        assertEquals("note", stored.content)
    }

    @Test
    fun `a pending note is never modified by hydration`() = runBlocking {
        db.noteDao().insert(
            testNoteEntity(id = "note", clientId = "client", deviceCreatedAt = at, syncStatus = SyncStatus.PENDING),
        )

        db.noteDao().mergeFromServer(listOf(serverNote("note")))

        val stored = db.noteDao().findBySyncStatus(SyncStatus.PENDING).single()
        assertNull(stored.authorName)
        assertEquals("note", stored.content)
    }
}
