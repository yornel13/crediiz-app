package com.project.vortex.callsagent.data.local.db

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import org.junit.After
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Opens real database files with the SHIPPED builder configuration
 * ([withMigrationPolicy]) and checks what happens to the data:
 *
 *  - 13 → 16 (through 14 and 15) migrates in place, keeps the un-pushed rows
 *    and yields exactly the schema Room creates for a fresh database;
 *  - 14 → 16 (from the exported `14.json`) runs both later steps in place;
 *  - 15 → 16 (the database of the reminders build, created from the exported
 *    `app/schemas/…/15.json`) gains the call author columns, empty;
 *  - 16 → 17 adds the empty `appointments` table (Fase 2, punto 3);
 *  - a downgrade fails loudly and leaves the file untouched (it used to wipe);
 *  - only databases older than the first hand-written migration are rebuilt.
 *
 * On top of the explicit schema comparison, Room itself validates the
 * migrated schema against the current entities when it opens the file and throws
 * "Migration didn't properly handle…" on any mismatch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [ROOM_TEST_SDK], application = Application::class)
class MigrationTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val opened = mutableListOf<AppDatabase>()

    @Before
    fun cleanFiles() {
        listOf(MIGRATED_DB, FRESH_DB).forEach { context.deleteDatabase(it) }
    }

    @After
    fun tearDown() {
        opened.forEach { it.close() }
        listOf(MIGRATED_DB, FRESH_DB).forEach { context.deleteDatabase(it) }
    }

    // ─── 13 → 16 ────────────────────────────────────────────────────────────

    @Test
    fun `13 to 16 keeps every row, including the ones waiting to be pushed`() {
        createV13Database(version = 13) { db ->
            db.execSQL(INSERT_V13_CLIENT)
            db.execSQL(INSERT_PENDING_INTERACTION)
            db.execSQL(INSERT_PENDING_NOTE)
            db.execSQL(INSERT_PENDING_FOLLOW_UP)
        }

        val room = openWithShippedPolicy(MIGRATED_DB)

        assertEquals(LATEST_VERSION, room.openHelper.readableDatabase.version)
        assertEquals(listOf("client-1"), room.clientIds())
        assertEquals(listOf("call-1"), room.interactionIds())
        assertEquals(listOf("note-1"), room.noteIds())
        assertEquals(listOf("follow-up-1"), room.followUpIds())
        assertEquals(listOf("PENDING"), room.columnValues("interactions", "syncStatus"))
        assertEquals(listOf("PENDING"), room.columnValues("notes", "syncStatus"))
        assertEquals(listOf("PENDING"), room.columnValues("follow_ups", "syncStatus"))
        // Existing clients start with no cycle ("since forever").
        room.openHelper.readableDatabase
            .query("SELECT cycleStartedAt, agentCallAttempts FROM clients").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
                assertEquals(3, cursor.getInt(1))
            }
        // The new tables start empty.
        assertTrue(room.columnValues("reminders", "mobileSyncId").isEmpty())
        assertTrue(room.columnValues("outbound_messages", "mobileSyncId").isEmpty())
        // Existing calls have no author yet (hydration backfills SYNCED ones).
        room.assertInteractionAuthorsAreNull()
    }

    @Test
    fun `13 to 16 yields exactly the schema Room creates for a fresh database`() {
        createV13Database(version = 13)

        val migrated = openWithShippedPolicy(MIGRATED_DB)
        val fresh = openWithShippedPolicy(FRESH_DB)

        val migratedSchema = describeSchema(migrated)
        assertTrue(migratedSchema.any { it.startsWith("clients.cycleStartedAt|") })
        assertTrue(migratedSchema.any { it.startsWith("reminders.deviceUpdatedAt|") })
        assertTrue(migratedSchema.any { it.startsWith("outbound_messages.openedAt|") })
        assertTrue(migratedSchema.any { it.startsWith("interactions.agentName|") })
        assertEquals(describeSchema(fresh), migratedSchema)
    }

    // ─── 14 → 16 ────────────────────────────────────────────────────────────

    @Test
    fun `14 to 16 keeps every call and yields the fresh schema`() {
        createDatabaseFromExportedSchema(version = 14) { db ->
            db.execSQL(INSERT_V13_CLIENT)
            db.execSQL(INSERT_PENDING_INTERACTION)
            db.execSQL(INSERT_SYNCED_INTERACTION)
        }

        val migrated = openWithShippedPolicy(MIGRATED_DB)
        val fresh = openWithShippedPolicy(FRESH_DB)

        assertEquals(LATEST_VERSION, migrated.openHelper.readableDatabase.version)
        assertEquals(listOf("call-1", "call-2"), migrated.interactionIds())
        assertEquals(listOf("PENDING", "SYNCED"), migrated.columnValues("interactions", "syncStatus"))
        migrated.assertInteractionAuthorsAreNull()
        assertTrue(migrated.columnValues("reminders", "mobileSyncId").isEmpty())
        assertEquals(describeSchema(fresh), describeSchema(migrated))
    }

    // ─── 15 → 16 ────────────────────────────────────────────────────────────

    @Test
    fun `15 to 16 adds the call author columns and keeps every call`() {
        createDatabaseFromExportedSchema(version = 15) { db ->
            db.execSQL(INSERT_V13_CLIENT)
            db.execSQL(INSERT_PENDING_INTERACTION)
            db.execSQL(INSERT_SYNCED_INTERACTION)
        }

        val room = openWithShippedPolicy(MIGRATED_DB)

        assertEquals(LATEST_VERSION, room.openHelper.readableDatabase.version)
        assertEquals(listOf("call-1", "call-2"), room.interactionIds())
        assertEquals(listOf("PENDING", "SYNCED"), room.columnValues("interactions", "syncStatus"))
        room.assertInteractionAuthorsAreNull()
    }

    @Test
    fun `15 to 16 yields exactly the schema Room creates for a fresh database`() {
        createDatabaseFromExportedSchema(version = 15)

        val migrated = openWithShippedPolicy(MIGRATED_DB)
        val fresh = openWithShippedPolicy(FRESH_DB)

        val migratedSchema = describeSchema(migrated)
        assertTrue(migratedSchema.contains("interactions.agentId|TEXT|0|null|0"))
        assertTrue(migratedSchema.contains("interactions.agentName|TEXT|0|null|0"))
        assertEquals(describeSchema(fresh), migratedSchema)
    }

    // ─── 16 → 17 ────────────────────────────────────────────────────────────

    @Test
    fun `16 to 17 adds the empty appointments table and keeps every call`() {
        createDatabaseFromExportedSchema(version = 16) { db ->
            db.execSQL(INSERT_V13_CLIENT)
            db.execSQL(INSERT_PENDING_INTERACTION)
        }

        val room = openWithShippedPolicy(MIGRATED_DB)

        assertEquals(LATEST_VERSION, room.openHelper.readableDatabase.version)
        assertEquals(listOf("call-1"), room.interactionIds())
        assertEquals(listOf("PENDING"), room.columnValues("interactions", "syncStatus"))
        assertEquals(emptyList<String>(), room.columnValues("appointments", "clientId"))
    }

    @Test
    fun `16 to 17 yields exactly the schema Room creates for a fresh database`() {
        createDatabaseFromExportedSchema(version = 16)

        val migrated = openWithShippedPolicy(MIGRATED_DB)
        val fresh = openWithShippedPolicy(FRESH_DB)

        assertEquals(describeSchema(fresh), describeSchema(migrated))
    }

    // ─── No migration path ──────────────────────────────────────────────────

    @Test
    fun `a downgrade crashes on open instead of wiping the database`() {
        // A tablet that already ran a later schema version than this build.
        createV13Database(version = LATEST_VERSION + 1) { db -> db.execSQL(INSERT_PENDING_INTERACTION) }

        val room = buildWithShippedPolicy(MIGRATED_DB)
        assertThrows(IllegalStateException::class.java) { room.openHelper.writableDatabase }
        room.close()

        // The file is intact: same version, the un-pushed row still there.
        openRaw(MIGRATED_DB).use { db ->
            assertEquals(LATEST_VERSION + 1, db.version)
            db.rawQuery("SELECT mobileSyncId, syncStatus FROM interactions", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("call-1", cursor.getString(0))
                assertEquals("PENDING", cursor.getString(1))
            }
        }
    }

    @Test
    fun `a database older than the first hand-written migration is rebuilt`() {
        // Pre-v12 builds treated Room as a disposable cache; that is the only
        // range where dropping the tables is still allowed.
        createV13Database(version = FIRST_MIGRATABLE_VERSION - 1) { db ->
            db.execSQL(INSERT_PENDING_INTERACTION)
        }

        val room = openWithShippedPolicy(MIGRATED_DB)

        assertEquals(LATEST_VERSION, room.openHelper.readableDatabase.version)
        assertTrue(room.interactionIds().isEmpty())
        assertEquals(describeSchema(openWithShippedPolicy(FRESH_DB)), describeSchema(room))
    }

    // ─── Helpers ────────────────────────────────────────────────────────────

    /** A database file with the v13 tables, stamped with [version]. */
    private fun createV13Database(version: Int, seed: (SQLiteDatabase) -> Unit = {}) {
        openRaw(MIGRATED_DB).use { db ->
            ROOM_V13_CREATE_STATEMENTS.forEach(db::execSQL)
            seed(db)
            db.version = version
        }
    }

    /**
     * A database file built from the schema Room exported for [version]
     * (`app/schemas/…/<version>.json`): its tables, indexes and identity
     * hash — exactly what a tablet on that build holds.
     */
    private fun createDatabaseFromExportedSchema(version: Int, seed: (SQLiteDatabase) -> Unit = {}) {
        val database = JSONObject(exportedSchemaFile(version).readText()).getJSONObject("database")
        val entities = database.getJSONArray("entities")
        openRaw(MIGRATED_DB).use { db ->
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = database.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            seed(db)
            db.version = version
        }
    }

    /** Unit tests run from the module dir; fall back to the project root. */
    private fun exportedSchemaFile(version: Int): File =
        listOf("schemas", "app/schemas")
            .map { File(it, "${AppDatabase::class.java.name}/$version.json") }
            .first { it.exists() }

    private fun AppDatabase.assertInteractionAuthorsAreNull() {
        openHelper.readableDatabase.query("SELECT agentId, agentName FROM interactions").use { cursor ->
            assertTrue(cursor.count > 0)
            while (cursor.moveToNext()) {
                assertTrue(cursor.isNull(0))
                assertTrue(cursor.isNull(1))
            }
        }
    }

    private fun openRaw(name: String): SQLiteDatabase {
        val file: File = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        return SQLiteDatabase.openOrCreateDatabase(file, null)
    }

    private fun buildWithShippedPolicy(name: String): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, name)
            .withMigrationPolicy()
            .allowMainThreadQueries()
            .build()
            .also { opened += it }

    private fun openWithShippedPolicy(name: String): AppDatabase =
        buildWithShippedPolicy(name).also { it.openHelper.writableDatabase }

    /**
     * Every column (`table.name|type|notnull|default|pk-position`) and every
     * index of the app tables, in a stable order — the shape Room validates.
     */
    private fun describeSchema(db: AppDatabase): List<String> {
        val sqlite = db.openHelper.readableDatabase
        val tables = sqlite.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' " +
                "AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' " +
                "AND name != 'room_master_table' ORDER BY name",
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }
        assertEquals(EXPECTED_TABLES, tables)

        return tables.flatMap { table ->
            val columns = sqlite.query("PRAGMA table_info(`$table`)").use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            "$table.${cursor.getString(1)}|${cursor.getString(2)}|" +
                                "${cursor.getInt(3)}|${cursor.getString(4)}|${cursor.getInt(5)}",
                        )
                    }
                }
            }
            val indexes = sqlite.query(
                "SELECT name, sql FROM sqlite_master WHERE type = 'index' AND tbl_name = '$table' " +
                    "ORDER BY name",
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add("$table#index ${cursor.getString(0)}|${cursor.getString(1)}")
                    }
                }
            }
            columns.sorted() + indexes
        }
    }

    private companion object {
        const val MIGRATED_DB = "migration-test.db"
        const val FRESH_DB = "migration-test-fresh.db"

        /** The version `AppDatabase` declares. */
        const val LATEST_VERSION = 17

        val EXPECTED_TABLES = listOf(
            "appointments",
            "clients",
            "follow_ups",
            "interactions",
            "local_agent_status_changes",
            "missed_calls",
            "notes",
            "outbound_messages",
            "reminders",
        )

        const val INSERT_V13_CLIENT =
            "INSERT INTO clients (id, name, phone, status, callAttempts, agentCallAttempts, " +
                "queueOrder, createdAt, updatedAt) " +
                "VALUES ('client-1', 'Ana', '60000000', 'PENDING', 3, 3, 0, 1, 1)"

        const val INSERT_PENDING_INTERACTION =
            "INSERT INTO interactions (mobileSyncId, clientId, direction, callStartedAt, " +
                "callEndedAt, durationSeconds, outcome, disconnectCause, deviceCreatedAt, " +
                "syncStatus, confirmedByAgent) " +
                "VALUES ('call-1', 'client-1', 'OUTBOUND', 1000, 2000, 1, 'NO_SELECTED', NULL, " +
                "2000, 'PENDING', 0)"

        const val INSERT_SYNCED_INTERACTION =
            "INSERT INTO interactions (mobileSyncId, clientId, direction, callStartedAt, " +
                "callEndedAt, durationSeconds, outcome, disconnectCause, deviceCreatedAt, " +
                "syncStatus, confirmedByAgent) " +
                "VALUES ('call-2', 'client-1', 'OUTBOUND', 3000, 4000, 1, 'NO_ANSWER', NULL, " +
                "4000, 'SYNCED', 1)"

        const val INSERT_PENDING_NOTE =
            "INSERT INTO notes (mobileSyncId, clientId, interactionMobileSyncId, content, type, " +
                "deviceCreatedAt, syncStatus) " +
                "VALUES ('note-1', 'client-1', 'call-1', 'call back', 'POST_CALL', 2000, 'PENDING')"

        const val INSERT_PENDING_FOLLOW_UP =
            "INSERT INTO follow_ups (mobileSyncId, clientId, scheduledAt, reason, status, " +
                "deviceCreatedAt, syncStatus, completionSyncStatus) " +
                "VALUES ('follow-up-1', 'client-1', 9000, '', 'PENDING', 2000, 'PENDING', 'SYNCED')"
    }
}
