package com.project.vortex.callsagent.data.local.db

import androidx.room.Room
import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.ClientStatus
import com.project.vortex.callsagent.common.enums.FollowUpStatus
import com.project.vortex.callsagent.common.enums.NoteType
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.data.local.entity.ClientEntity
import com.project.vortex.callsagent.data.local.entity.FollowUpEntity
import com.project.vortex.callsagent.data.local.entity.InteractionEntity
import com.project.vortex.callsagent.data.local.entity.LocalAgentStatusChangeEntity
import com.project.vortex.callsagent.data.local.entity.NoteEntity
import org.robolectric.RuntimeEnvironment
import java.time.Instant

/**
 * Support for tests that run the REAL Room-generated SQL on the JVM.
 *
 * Robolectric provides the Android runtime and a native SQLite, so the
 * statements Room generated from the `@Query` annotations are the ones that
 * execute — nothing is re-implemented by hand. Test classes using this must
 * be annotated with:
 *
 * ```
 * @RunWith(RobolectricTestRunner::class)
 * @Config(sdk = [ROOM_TEST_SDK], application = Application::class)
 * ```
 *
 * `application = Application::class` keeps the Hilt application (Firebase,
 * Linphone) out of these tests; they only need a `Context` for Room.
 */
internal const val ROOM_TEST_SDK = 34

/** Fresh, empty, in-memory [AppDatabase] at the current schema version. */
internal fun inMemoryAppDatabase(): AppDatabase =
    Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()

/** Values of [column] for every row of [table], ordered by that column. */
internal fun AppDatabase.columnValues(table: String, column: String): List<String> =
    openHelper.readableDatabase.query("SELECT $column FROM $table ORDER BY $column").use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
    }

internal fun AppDatabase.interactionIds(): List<String> = columnValues("interactions", "mobileSyncId")
internal fun AppDatabase.noteIds(): List<String> = columnValues("notes", "mobileSyncId")
internal fun AppDatabase.followUpIds(): List<String> = columnValues("follow_ups", "mobileSyncId")
internal fun AppDatabase.statusChangeIds(): List<String> =
    columnValues("local_agent_status_changes", "id")
internal fun AppDatabase.clientIds(): List<String> = columnValues("clients", "id")

/** Minimal valid [ClientEntity] for tests — override only what the case needs. */
fun testClientEntity(
    id: String,
    status: ClientStatus = ClientStatus.PENDING,
    agentCallAttempts: Int = 0,
    cycleStartedAt: Instant? = null,
): ClientEntity = ClientEntity(
    id = id,
    name = "Stub",
    phone = "0",
    cedula = null,
    ssNumber = null,
    salary = null,
    status = status,
    removalReason = null,
    assignedTo = null,
    assignedAt = null,
    callAttempts = 0,
    agentCallAttempts = agentCallAttempts,
    lastCalledAt = null,
    lastOutcome = null,
    lastNote = null,
    queueOrder = 0,
    extraData = null,
    quotationValidation = null,
    quotationBank = null,
    quotationQuotedAmount = null,
    quotationBiweeklyPayment = null,
    quotationNotes = null,
    quotationUpdatedBy = null,
    quotationUpdatedAt = null,
    uploadBatchId = null,
    createdAt = Instant.EPOCH,
    updatedAt = Instant.EPOCH,
    cycleStartedAt = cycleStartedAt,
)

/** An interaction that is already pushed and confirmed unless stated otherwise. */
fun testInteractionEntity(
    id: String,
    clientId: String,
    callStartedAt: Instant,
    syncStatus: SyncStatus = SyncStatus.SYNCED,
    confirmedByAgent: Boolean = true,
    outcome: CallOutcome = CallOutcome.NO_ANSWER,
    disconnectCause: String? = null,
): InteractionEntity = InteractionEntity(
    mobileSyncId = id,
    clientId = clientId,
    callStartedAt = callStartedAt,
    callEndedAt = callStartedAt.plusSeconds(30),
    durationSeconds = 30,
    outcome = outcome,
    disconnectCause = disconnectCause,
    deviceCreatedAt = callStartedAt.plusSeconds(30),
    syncStatus = syncStatus,
    confirmedByAgent = confirmedByAgent,
)

/** A note that is already pushed unless stated otherwise. */
fun testNoteEntity(
    id: String,
    clientId: String,
    deviceCreatedAt: Instant,
    syncStatus: SyncStatus = SyncStatus.SYNCED,
): NoteEntity = NoteEntity(
    mobileSyncId = id,
    clientId = clientId,
    interactionMobileSyncId = null,
    content = "note",
    type = NoteType.MANUAL,
    deviceCreatedAt = deviceCreatedAt,
    syncStatus = syncStatus,
)

/** A follow-up whose creation and completion are already pushed unless stated otherwise. */
fun testFollowUpEntity(
    id: String,
    clientId: String,
    deviceCreatedAt: Instant,
    syncStatus: SyncStatus = SyncStatus.SYNCED,
    completionSyncStatus: SyncStatus = SyncStatus.SYNCED,
): FollowUpEntity = FollowUpEntity(
    mobileSyncId = id,
    clientId = clientId,
    interactionMobileSyncId = null,
    scheduledAt = deviceCreatedAt.plusSeconds(3600),
    reason = "",
    status = FollowUpStatus.PENDING,
    completedAt = null,
    cancelledAt = null,
    cancelReason = null,
    deviceCreatedAt = deviceCreatedAt,
    syncStatus = syncStatus,
    completionSyncStatus = completionSyncStatus,
    clientName = null,
    clientPhone = null,
)

fun testStatusChangeEntity(
    id: String,
    clientId: String,
    timestamp: Instant,
): LocalAgentStatusChangeEntity = LocalAgentStatusChangeEntity(
    id = id,
    clientId = clientId,
    fromStatus = ClientStatus.PENDING,
    toStatus = ClientStatus.INTERESTED,
    removalReason = null,
    reason = null,
    timestamp = timestamp,
)
