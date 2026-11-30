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
 * 1. **Never go below Room version 14 again.** A build that declares a lower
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

/** All migrations, in order — registered through [withMigrationPolicy]. */
val ALL_MIGRATIONS = arrayOf(MIGRATION_12_13, MIGRATION_13_14)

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
