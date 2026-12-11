package com.project.vortex.callsagent.data.local.db

import android.app.Application
import com.project.vortex.callsagent.common.enums.FollowUpStatus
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
 * `FollowUpDao.replaceAgenda` against a real SQLite (see [RoomTestSupport]):
 * a pull that runs before the push must not undo what the agent just did —
 * the stuck-vencido bug of 2026-12-11.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [ROOM_TEST_SDK], application = Application::class)
class FollowUpDaoReplaceAgendaTest {

    private val created: Instant = Instant.parse("2026-12-01T14:00:00Z")
    private val callAt: Instant = Instant.parse("2026-12-10T15:00:00Z")

    private lateinit var db: AppDatabase
    private lateinit var dao: FollowUpDao

    @Before
    fun setUp() {
        db = inMemoryAppDatabase()
        dao = db.followUpDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun serverExpired(id: String, clientId: String) =
        testFollowUpEntity(id, clientId, created).copy(status = FollowUpStatus.EXPIRED)

    @Test
    fun `a vencido completed on the device survives a pull that runs before the push`() = runBlocking {
        dao.insert(serverExpired("vencido", "c-1"))
        dao.markPendingCompletedForClient("c-1", callAt)

        // The server has not received the completion yet: it still says EXPIRED.
        dao.replaceAgenda(listOf(serverExpired("vencido", "c-1")))

        val row = dao.findById("vencido")!!
        assertEquals(FollowUpStatus.COMPLETED, row.status)
        // Still queued: the completion reaches the server on the next push.
        assertEquals(SyncStatus.PENDING, row.completionSyncStatus)
    }

    @Test
    fun `a rescheduled vencido does not come back while the new schedule is un-pushed`() = runBlocking {
        dao.insert(serverExpired("vencido", "c-1"))
        dao.cancelActiveForClient("c-1")
        dao.insert(
            testFollowUpEntity("new", "c-1", callAt, syncStatus = SyncStatus.PENDING),
        )

        dao.replaceAgenda(listOf(serverExpired("vencido", "c-1")))

        assertEquals(FollowUpStatus.CANCELLED, dao.findById("vencido")!!.status)
        assertEquals(FollowUpStatus.PENDING, dao.findById("new")!!.status)
    }

    @Test
    fun `a synced open row of a client with an un-pushed schedule is dropped, not kept`() = runBlocking {
        dao.insert(serverExpired("vencido", "c-1"))
        dao.insert(testFollowUpEntity("new", "c-1", callAt, syncStatus = SyncStatus.PENDING))

        dao.replaceAgenda(listOf(serverExpired("vencido", "c-1")))

        // The server closes it when the new schedule lands; the agenda already
        // shows only the new one.
        assertNull(dao.findById("vencido"))
        assertEquals(FollowUpStatus.PENDING, dao.findById("new")!!.status)
    }

    @Test
    fun `other clients take the server snapshot as-is`() = runBlocking {
        dao.insert(serverExpired("vencido", "c-1"))
        dao.markPendingCompletedForClient("c-1", callAt)

        dao.replaceAgenda(
            listOf(serverExpired("vencido", "c-1"), serverExpired("other", "c-2")),
        )

        assertEquals(FollowUpStatus.EXPIRED, dao.findById("other")!!.status)
        assertEquals(SyncStatus.SYNCED, dao.findById("other")!!.completionSyncStatus)
    }

    @Test
    fun `once the completion is pushed the server snapshot wins again`() = runBlocking {
        dao.insert(serverExpired("vencido", "c-1"))
        dao.markPendingCompletedForClient("c-1", callAt)
        dao.markCompletionSyncStatus(listOf("vencido"), SyncStatus.SYNCED)

        // A server that (wrongly) still reports it open is believed: the rule
        // only shields writes the server has not received.
        dao.replaceAgenda(listOf(serverExpired("vencido", "c-1")))

        assertEquals(FollowUpStatus.EXPIRED, dao.findById("vencido")!!.status)
    }
}
