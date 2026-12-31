package com.project.vortex.callsagent.data.local.db

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Hand-written Room migrations and the policy for what happens when no
 * migration path exists ([withMigrationPolicy]).
 *
 * Required since the identity-keyed-wipe model (v1.0.7): Room persists
 * un-synced PENDING rows across logouts, so wiping the database on a schema
 * bump would destroy field data. Every forward schema change MUST ship its
 * migration here.
 *
 * ## Rules (read before changing the Room version)
 *
 * 1. **Never go below Room version 15 again.** A build that declares a lower
 *    version than the one already on the tablet is a downgrade. It no longer
 *    wipes the database — it crashes on open (see [withMigrationPolicy]) —
 *    but that still takes the whole fleet down until a fixed build ships.
 *    Rolling a feature back means shipping a NEW, higher version with a
 *    forward migration, not re-publishing an old schema number.
 * 2. Every bump adds a `Migration(n, n + 1)` to [ALL_MIGRATIONS] and a case to
 *    `MigrationTest` (the exported schema JSONs live in `app/schemas`).
 */

/** v13: author snapshot on notes (who wrote it — N:M shared clients). */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE notes ADD COLUMN authorId TEXT")
        db.execSQL("ALTER TABLE notes ADD COLUMN authorName TEXT")
        db.execSQL("ALTER TABLE notes ADD COLUMN authorRole TEXT")
    }
}

/**
 * v14: `clients.cycleStartedAt` — start of the client's current work cycle
 * (admin reassignment). `Instant?` goes through `Converters.instantToLong`, so
 * Room expects a nullable INTEGER column with no default — same shape as
 * `assignedAt` / `lastCalledAt`. Existing rows get NULL ("since forever").
 */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE clients ADD COLUMN cycleStartedAt INTEGER")
    }
}

/**
 * v15: `reminders` (RF-02) and `outbound_messages` (WhatsApp opened from the
 * app). Two new tables, nothing existing is touched. The SQL is the one Room
 * exports for these entities (app/schemas/…/15.json).
 */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `reminders` (`mobileSyncId` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientName` TEXT, `clientPhone` TEXT, `note` TEXT NOT NULL, " +
                "`scheduledAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `doneAt` INTEGER, " +
                "`cancelledAt` INTEGER, `cancelReason` TEXT, `deviceCreatedAt` INTEGER NOT NULL, " +
                "`deviceUpdatedAt` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, " +
                "PRIMARY KEY(`mobileSyncId`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `outbound_messages` (`mobileSyncId` TEXT NOT NULL, " +
                "`clientId` TEXT NOT NULL, `channel` TEXT NOT NULL, `templateKey` TEXT, " +
                "`followUpMobileSyncId` TEXT, `openedAt` INTEGER NOT NULL, " +
                "`syncStatus` TEXT NOT NULL, PRIMARY KEY(`mobileSyncId`))",
        )
    }
}

/**
 * v16: author of each call (`interactions.agentId` / `agentName`), so the
 * timeline can label calls inherited through a client transfer. Nullable
 * TEXT with no default, like the note author columns of v13. Existing rows
 * get NULL; the next activity hydration backfills SYNCED ones.
 */
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE interactions ADD COLUMN agentId TEXT")
        db.execSQL("ALTER TABLE interactions ADD COLUMN agentName TEXT")
    }
}

/**
 * v17: `appointments` — the client's current appointment (Fase 2, punto 3),
 * one row per client. New table only: nothing existing changes. It fills on
 * the next assigned pull.
 */
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `appointments` (`clientId` TEXT NOT NULL, `id` TEXT NOT NULL, " +
                "`bankId` TEXT NOT NULL, `bankCode` TEXT NOT NULL, `bankName` TEXT NOT NULL, " +
                "`appointmentMode` TEXT NOT NULL, `place` TEXT NOT NULL, `branchId` TEXT, " +
                "`branchName` TEXT, `branchCity` TEXT, `branchAddress` TEXT, `externalAddress` TEXT, " +
                "`locationNote` TEXT, `date` TEXT, `time` TEXT, `startsAt` INTEGER, " +
                "`status` TEXT NOT NULL, `declineReason` TEXT, `signingStatus` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`clientId`))",
        )
    }
}

/** All migrations, in order — registered through [withMigrationPolicy]. */
val ALL_MIGRATIONS =
    arrayOf(MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17)

/**
 * First Room version that is reachable through hand-written migrations.
 * Databases older than this come from builds where Room was a disposable
 * cache (no outbox worth keeping), so they may still be rebuilt from scratch.
 */
internal const val FIRST_MIGRATABLE_VERSION = 12

/**
 * The single place that decides how [AppDatabase] reacts to a version change.
 * Used by the production builder (`DatabaseModule`) and by `MigrationTest`, so
 * the tested configuration is the shipped one.
 *
 * - **Upgrade from [FIRST_MIGRATABLE_VERSION] or later:** runs
 *   [ALL_MIGRATIONS]. A missing step is a developer error and makes Room
 *   throw on open — a loud crash, with the data intact, instead of a silent
 *   wipe of everything the agent has not pushed yet.
 * - **Upgrade from an older version (1–11):** no migrations exist; the
 *   database is dropped and re-hydrated from the server, as it always was.
 * - **Downgrade (the tablet holds a higher version than the build):** Room
 *   throws on open. Deliberately NOT destructive: the previous blanket
 *   `fallbackToDestructiveMigration` also covered downgrades, so a build that
 *   went back to an older schema number would have erased un-pushed calls,
 *   notes and follow-ups on every tablet without any visible error.
 */
fun RoomDatabase.Builder<AppDatabase>.withMigrationPolicy(): RoomDatabase.Builder<AppDatabase> =
    addMigrations(*ALL_MIGRATIONS)
        .fallbackToDestructiveMigrationFrom(
            dropAllTables = true,
            *IntArray(FIRST_MIGRATABLE_VERSION - 1) { it + 1 },
        )
