package com.project.vortex.callsagent.data.local.db

/**
 * Frozen schema of Room **version 13** — the database of app 1.0.10, the last
 * build before schemas were exported to `app/schemas`.
 *
 * These are, verbatim, the statements Room generated for that version
 * (`AppDatabase_Impl.createAllTables` of the 1.0.10 build) plus its identity
 * hash. They are the starting point of `MigrationTest` for 13 → 14.
 *
 * NEVER edit this file: it describes databases that already exist on the
 * tablets. Versions 14 and later are described by the exported JSON files.
 */
internal val ROOM_V13_CREATE_STATEMENTS: List<String> = listOf(
    "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `cedula` TEXT, `ssNumber` TEXT, `salary` REAL, `status` TEXT NOT NULL, `removalReason` TEXT, `assignedTo` TEXT, `assignedAt` INTEGER, `callAttempts` INTEGER NOT NULL, `agentCallAttempts` INTEGER NOT NULL DEFAULT 0, `lastCalledAt` INTEGER, `lastOutcome` TEXT, `lastNote` TEXT, `queueOrder` INTEGER NOT NULL, `extraData` TEXT, `quotationValidation` TEXT, `quotationBank` TEXT, `quotationQuotedAmount` REAL, `quotationBiweeklyPayment` REAL, `quotationNotes` TEXT, `quotationUpdatedBy` TEXT, `quotationUpdatedAt` INTEGER, `uploadBatchId` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `interactions` (`mobileSyncId` TEXT NOT NULL, `clientId` TEXT NOT NULL, `direction` TEXT NOT NULL DEFAULT 'OUTBOUND', `callStartedAt` INTEGER NOT NULL, `callEndedAt` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL, `outcome` TEXT NOT NULL, `disconnectCause` TEXT, `deviceCreatedAt` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `confirmedByAgent` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`mobileSyncId`))",
    "CREATE TABLE IF NOT EXISTS `notes` (`mobileSyncId` TEXT NOT NULL, `clientId` TEXT NOT NULL, `interactionMobileSyncId` TEXT, `content` TEXT NOT NULL, `type` TEXT NOT NULL, `deviceCreatedAt` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `authorId` TEXT, `authorName` TEXT, `authorRole` TEXT, PRIMARY KEY(`mobileSyncId`))",
    "CREATE TABLE IF NOT EXISTS `follow_ups` (`mobileSyncId` TEXT NOT NULL, `clientId` TEXT NOT NULL, `interactionMobileSyncId` TEXT, `scheduledAt` INTEGER NOT NULL, `reason` TEXT NOT NULL, `status` TEXT NOT NULL, `completedAt` INTEGER, `cancelledAt` INTEGER, `cancelReason` TEXT, `deviceCreatedAt` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `completionSyncStatus` TEXT NOT NULL, `clientName` TEXT, `clientPhone` TEXT, PRIMARY KEY(`mobileSyncId`))",
    "CREATE TABLE IF NOT EXISTS `missed_calls` (`id` TEXT NOT NULL, `phoneNumber` TEXT NOT NULL, `matchedClientId` TEXT, `reason` TEXT NOT NULL, `occurredAt` INTEGER NOT NULL, `acknowledged` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `local_agent_status_changes` (`id` TEXT NOT NULL, `clientId` TEXT NOT NULL, `fromStatus` TEXT NOT NULL, `toStatus` TEXT NOT NULL, `removalReason` TEXT, `reason` TEXT, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
    "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '525062c8bad96c28d81e27ebf94099b7')",
)
