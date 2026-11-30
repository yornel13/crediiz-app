package com.project.vortex.callsagent.data.local.db

import android.app.Application
import com.project.vortex.callsagent.common.enums.SyncStatus.PENDING
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * `ClientDao.replaceAllAssigned` / `upsertServerSnapshot` and the history
 * sweep, executed against a real SQLite through the Room-generated DAO — the
 * SQL under test is the SQL that ships (see [RoomTestSupport]).
 *
 * The cases that matter most are the ones asserting what is NOT deleted:
 * anything the server has not received must survive every pull.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [ROOM_TEST_SDK], application = Application::class)
class ClientDaoReplaceAllAssignedTest {

    private val beforeCycle: Instant = Instant.parse("2026-11-01T09:00:00Z")
    private val cycleStart: Instant = Instant.parse("2026-11-10T12:00:00Z")
    private val afterCycle: Instant = Instant.parse("2026-11-11T08:00:00Z")

    private lateinit var db: AppDatabase
    private lateinit var dao: ClientDao

    @Before
    fun setUp() {
        db = inMemoryAppDatabase()
        dao = db.clientDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedClient(id: String, attempts: Int = 0, cycle: Instant? = null) {
        dao.upsert(listOf(testClientEntity(id, agentCallAttempts = attempts, cycleStartedAt = cycle)))
    }

    private suspend fun attemptsOf(id: String): Int = dao.findById(id)!!.agentCallAttempts

    // ─── Attempts ───────────────────────────────────────────────────────────

    @Test
    fun `local attempts are kept while the client has a call waiting to be pushed`() = runBlocking {
        seedClient("a", attempts = 1)
        db.interactionDao().insert(testInteractionEntity("call", "a", afterCycle, syncStatus = PENDING))

        dao.replaceAllAssigned(listOf(testClientEntity("a", agentCallAttempts = 0)))

        assertEquals(1, attemptsOf("a"))
    }

    @Test
    fun `server attempts win once the client has nothing waiting to be pushed`() = runBlocking {
        // An inflated local value (a call the server does not count, a stale
        // response) must not stick for the rest of the cycle.
        seedClient("a", attempts = 5)
        db.interactionDao().insert(testInteractionEntity("pushed", "a", afterCycle))

        dao.replaceAllAssigned(listOf(testClientEntity("a", agentCallAttempts = 2)))

        assertEquals(2, attemptsOf("a"))
    }

    @Test
    fun `an unsent call of another client does not protect this client's attempts`() = runBlocking {
        seedClient("a", attempts = 5)
        seedClient("b", attempts = 1)
        db.interactionDao().insert(testInteractionEntity("call-b", "b", afterCycle, syncStatus = PENDING))

        dao.replaceAllAssigned(
            listOf(
                testClientEntity("a", agentCallAttempts = 0),
                testClientEntity("b", agentCallAttempts = 0),
            ),
        )

        assertEquals(0, attemptsOf("a"))
        assertEquals(1, attemptsOf("b"))
    }

    @Test
    fun `changed cycle takes the server attempts even with a call waiting to be pushed`() = runBlocking {
        seedClient("a", attempts = 6)
        db.interactionDao().insert(testInteractionEntity("old-call", "a", beforeCycle, syncStatus = PENDING))

        dao.replaceAllAssigned(listOf(testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycleStart)))

        assertEquals(0, attemptsOf("a"))
        assertEquals(cycleStart, dao.findById("a")!!.cycleStartedAt)
    }

    // ─── History sweep: previous cycle ──────────────────────────────────────

    @Test
    fun `client without a cycle keeps all its history`() = runBlocking {
        seedClient("a")
        db.interactionDao().insert(testInteractionEntity("i1", "a", beforeCycle))
        db.noteDao().insert(testNoteEntity("n1", "a", beforeCycle))
        db.followUpDao().insert(testFollowUpEntity("f1", "a", beforeCycle))
        db.localAgentStatusChangeDao().insert(testStatusChangeEntity("s1", "a", beforeCycle))

        dao.replaceAllAssigned(listOf(testClientEntity("a")))

        assertEquals(listOf("i1"), db.interactionIds())
        assertEquals(listOf("n1"), db.noteIds())
        assertEquals(listOf("f1"), db.followUpIds())
        assertEquals(listOf("s1"), db.statusChangeIds())
    }

    @Test
    fun `new cycle removes the pushed history dated before it and nothing else`() = runBlocking {
        seedClient("a", attempts = 6)
        seedClient("other", attempts = 1)
        listOf(
            testInteractionEntity("old", "a", beforeCycle),
            testInteractionEntity("new", "a", afterCycle),
            testInteractionEntity("at-boundary", "a", cycleStart),
            testInteractionEntity("other-old", "other", beforeCycle),
        ).forEach { db.interactionDao().insert(it) }
        listOf(
            testNoteEntity("old", "a", beforeCycle),
            testNoteEntity("new", "a", afterCycle),
            testNoteEntity("other-old", "other", beforeCycle),
        ).forEach { db.noteDao().insert(it) }
        listOf(
            testFollowUpEntity("old", "a", beforeCycle),
            testFollowUpEntity("new", "a", afterCycle),
            testFollowUpEntity("other-old", "other", beforeCycle),
        ).forEach { db.followUpDao().insert(it) }
        listOf(
            testStatusChangeEntity("old", "a", beforeCycle),
            testStatusChangeEntity("new", "a", afterCycle),
            testStatusChangeEntity("other-old", "other", beforeCycle),
        ).forEach { db.localAgentStatusChangeDao().insert(it) }

        dao.replaceAllAssigned(
            listOf(
                testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycleStart),
                testClientEntity("other", agentCallAttempts = 1),
            ),
        )

        // A row dated exactly at the cycle start belongs to the new cycle.
        assertEquals(listOf("at-boundary", "new", "other-old"), db.interactionIds())
        assertEquals(listOf("new", "other-old"), db.noteIds())
        assertEquals(listOf("new", "other-old"), db.followUpIds())
        assertEquals(listOf("new", "other-old"), db.statusChangeIds())
    }

    @Test
    fun `new cycle never deletes rows that are still waiting to be pushed`() = runBlocking {
        seedClient("a", attempts = 3)
        listOf(
            testInteractionEntity("pending", "a", beforeCycle, syncStatus = PENDING),
            testInteractionEntity("pending-unconfirmed", "a", beforeCycle, syncStatus = PENDING, confirmedByAgent = false),
            testInteractionEntity("unconfirmed", "a", beforeCycle, confirmedByAgent = false),
            testInteractionEntity("pushed", "a", beforeCycle),
        ).forEach { db.interactionDao().insert(it) }
        listOf(
            testNoteEntity("pending", "a", beforeCycle, syncStatus = PENDING),
            testNoteEntity("pushed", "a", beforeCycle),
        ).forEach { db.noteDao().insert(it) }
        listOf(
            testFollowUpEntity("creation-pending", "a", beforeCycle, syncStatus = PENDING),
            testFollowUpEntity("completion-pending", "a", beforeCycle, completionSyncStatus = PENDING),
            testFollowUpEntity("both-pending", "a", beforeCycle, syncStatus = PENDING, completionSyncStatus = PENDING),
            testFollowUpEntity("pushed", "a", beforeCycle),
        ).forEach { db.followUpDao().insert(it) }

        dao.replaceAllAssigned(listOf(testClientEntity("a", cycleStartedAt = cycleStart)))

        assertEquals(listOf("pending", "pending-unconfirmed", "unconfirmed"), db.interactionIds())
        assertEquals(listOf("pending"), db.noteIds())
        assertEquals(listOf("both-pending", "completion-pending", "creation-pending"), db.followUpIds())
    }

    @Test
    fun `old-cycle rows kept because they were unsent are swept by a later pull once pushed`() = runBlocking {
        seedClient("a")
        val incoming = listOf(testClientEntity("a", cycleStartedAt = cycleStart))
        db.interactionDao().insert(
            testInteractionEntity("late", "a", beforeCycle, syncStatus = PENDING, confirmedByAgent = false),
        )
        db.noteDao().insert(testNoteEntity("late", "a", beforeCycle, syncStatus = PENDING))
        db.followUpDao().insert(testFollowUpEntity("late", "a", beforeCycle, completionSyncStatus = PENDING))

        dao.replaceAllAssigned(incoming) // the cycle "changes" here; nothing is pushed yet
        assertEquals(listOf("late"), db.interactionIds())
        assertEquals(listOf("late"), db.noteIds())
        assertEquals(listOf("late"), db.followUpIds())

        // The outbox drains and the agent confirms the call.
        db.interactionDao().insert(testInteractionEntity("late", "a", beforeCycle))
        db.noteDao().insert(testNoteEntity("late", "a", beforeCycle))
        db.followUpDao().insert(testFollowUpEntity("late", "a", beforeCycle))
        // …and a hydration re-inserts a pre-cycle row the server still had.
        db.interactionDao().insertIfAbsent(listOf(testInteractionEntity("hydrated", "a", beforeCycle)))

        dao.replaceAllAssigned(incoming) // same cycle as before: still swept

        assertTrue(db.interactionIds().isEmpty())
        assertTrue(db.noteIds().isEmpty())
        assertTrue(db.followUpIds().isEmpty())
    }

    @Test
    fun `a pull with the same cycle keeps the history of the current cycle`() = runBlocking {
        seedClient("a", attempts = 4)
        val incoming = listOf(testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycleStart))
        dao.replaceAllAssigned(incoming)
        // The agent calls in the new cycle: optimistic bump + a fresh row.
        dao.upsert(listOf(dao.findById("a")!!.copy(agentCallAttempts = 1)))
        db.interactionDao().insert(testInteractionEntity("new-call", "a", afterCycle, syncStatus = PENDING))
        db.interactionDao().insert(testInteractionEntity("new-pushed", "a", afterCycle))

        dao.replaceAllAssigned(incoming) // server hasn't received the call yet

        assertEquals(1, attemptsOf("a"))
        assertEquals(listOf("new-call", "new-pushed"), db.interactionIds())
    }

    @Test
    fun `a cycle sent with sub-millisecond precision is the same cycle`() = runBlocking {
        seedClient("a", attempts = 2, cycle = cycleStart)
        db.interactionDao().insert(testInteractionEntity("call", "a", afterCycle, syncStatus = PENDING))

        dao.replaceAllAssigned(
            listOf(testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = cycleStart.plusNanos(123_456))),
        )

        // Not a cycle change: the local floor for the unsent call still applies.
        assertEquals(2, attemptsOf("a"))
        assertEquals(cycleStart, dao.findById("a")!!.cycleStartedAt)
    }

    // ─── History sweep: departures (KI-04) ──────────────────────────────────

    @Test
    fun `departed client is removed together with its pushed history`() = runBlocking {
        seedClient("stays")
        seedClient("leaves")
        db.interactionDao().insert(testInteractionEntity("stays-i", "stays", beforeCycle))
        db.interactionDao().insert(testInteractionEntity("leaves-i", "leaves", beforeCycle))
        db.noteDao().insert(testNoteEntity("stays-n", "stays", beforeCycle))
        db.noteDao().insert(testNoteEntity("leaves-n", "leaves", beforeCycle))
        db.followUpDao().insert(testFollowUpEntity("stays-f", "stays", beforeCycle))
        db.followUpDao().insert(testFollowUpEntity("leaves-f", "leaves", beforeCycle))
        db.localAgentStatusChangeDao().insert(testStatusChangeEntity("stays-s", "stays", beforeCycle))
        db.localAgentStatusChangeDao().insert(testStatusChangeEntity("leaves-s", "leaves", beforeCycle))

        dao.replaceAllAssigned(listOf(testClientEntity("stays")))

        assertEquals(listOf("stays"), db.clientIds())
        assertEquals(listOf("stays-i"), db.interactionIds())
        assertEquals(listOf("stays-n"), db.noteIds())
        assertEquals(listOf("stays-f"), db.followUpIds())
        assertEquals(listOf("stays-s"), db.statusChangeIds())
    }

    @Test
    fun `departed client keeps the rows that are still waiting to be pushed`() = runBlocking {
        seedClient("leaves")
        listOf(
            testInteractionEntity("pending", "leaves", afterCycle, syncStatus = PENDING),
            testInteractionEntity("unconfirmed", "leaves", afterCycle, confirmedByAgent = false),
            testInteractionEntity("pushed", "leaves", afterCycle),
        ).forEach { db.interactionDao().insert(it) }
        db.noteDao().insert(testNoteEntity("pending", "leaves", afterCycle, syncStatus = PENDING))
        db.noteDao().insert(testNoteEntity("pushed", "leaves", afterCycle))
        listOf(
            testFollowUpEntity("creation-pending", "leaves", afterCycle, syncStatus = PENDING),
            testFollowUpEntity("completion-pending", "leaves", afterCycle, completionSyncStatus = PENDING),
            testFollowUpEntity("pushed", "leaves", afterCycle),
        ).forEach { db.followUpDao().insert(it) }

        dao.replaceAllAssigned(listOf(testClientEntity("someone-else")))

        assertEquals(listOf("someone-else"), db.clientIds())
        assertEquals(listOf("pending", "unconfirmed"), db.interactionIds())
        assertEquals(listOf("pending"), db.noteIds())
        assertEquals(listOf("completion-pending", "creation-pending"), db.followUpIds())
    }

    @Test
    fun `history left behind by an earlier departure is swept once it has been pushed`() = runBlocking {
        // Orphans from before this build (or a row that was PENDING when its
        // client left and got pushed since): no client row, now SYNCED.
        seedClient("a")
        db.interactionDao().insert(testInteractionEntity("orphan", "gone-long-ago", beforeCycle))
        db.noteDao().insert(testNoteEntity("orphan", "gone-long-ago", beforeCycle))

        dao.replaceAllAssigned(listOf(testClientEntity("a")))

        assertTrue(db.interactionIds().isEmpty())
        assertTrue(db.noteIds().isEmpty())
    }

    @Test
    fun `empty assigned set clears clients and pushed history but keeps the outbox`() = runBlocking {
        seedClient("a")
        seedClient("b")
        db.interactionDao().insert(testInteractionEntity("pushed", "a", beforeCycle))
        db.interactionDao().insert(testInteractionEntity("pending", "b", beforeCycle, syncStatus = PENDING))

        dao.replaceAllAssigned(emptyList())

        assertTrue(db.clientIds().isEmpty())
        assertEquals(listOf("pending"), db.interactionIds())
    }

    @Test
    fun `more departures than one SQL statement can bind are handled`() = runBlocking {
        val total = SQL_ID_CHUNK_SIZE * 2 + 7
        dao.upsert(List(total) { testClientEntity("c$it") })
        repeat(total) { db.interactionDao().insert(testInteractionEntity("i$it", "c$it", beforeCycle)) }

        dao.replaceAllAssigned(listOf(testClientEntity("keep")))

        assertEquals(listOf("keep"), db.clientIds())
        assertTrue(db.interactionIds().isEmpty())
    }

    @Test
    fun `sweep handles thousands of reassigned clients in one pass`() = runBlocking {
        val total = 3_000
        dao.upsert(List(total) { testClientEntity("c$it") })
        repeat(total) {
            db.interactionDao().insert(testInteractionEntity("old$it", "c$it", beforeCycle))
            db.interactionDao().insert(
                testInteractionEntity("unsent$it", "c$it", beforeCycle, syncStatus = PENDING),
            )
        }

        dao.replaceAllAssigned(List(total) { testClientEntity("c$it", cycleStartedAt = cycleStart) })

        val remaining = db.interactionIds()
        assertEquals(total, remaining.size)
        assertTrue(remaining.all { it.startsWith("unsent") })
    }

    // ─── Single-client writers ──────────────────────────────────────────────

    @Test
    fun `upsertServerSnapshot keeps the stored attempts and cycle`() = runBlocking {
        seedClient("a", attempts = 3, cycle = cycleStart)

        dao.upsertServerSnapshot(testClientEntity("a", agentCallAttempts = 0, cycleStartedAt = null))

        assertEquals(3, attemptsOf("a"))
        assertEquals(cycleStart, dao.findById("a")!!.cycleStartedAt)
    }

    @Test
    fun `upsertServerSnapshot of a client that is not on the device takes the response attempts`() = runBlocking {
        dao.upsertServerSnapshot(testClientEntity("a", agentCallAttempts = 4))

        assertEquals(4, attemptsOf("a"))
    }
}
