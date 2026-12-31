package com.project.vortex.callsagent.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.project.vortex.callsagent.data.local.entity.AppointmentEntity
import com.project.vortex.callsagent.data.local.entity.ClientEntity
import com.project.vortex.callsagent.data.local.entity.FollowUpEntity
import com.project.vortex.callsagent.data.local.entity.InteractionEntity
import com.project.vortex.callsagent.data.local.entity.LocalAgentStatusChangeEntity
import com.project.vortex.callsagent.data.local.entity.MissedCallEntity
import com.project.vortex.callsagent.data.local.entity.NoteEntity
import com.project.vortex.callsagent.data.local.entity.OutboundMessageEntity
import com.project.vortex.callsagent.data.local.entity.ReminderEntity

@Database(
    entities = [
        ClientEntity::class,
        InteractionEntity::class,
        NoteEntity::class,
        FollowUpEntity::class,
        MissedCallEntity::class,
        LocalAgentStatusChangeEntity::class,
        ReminderEntity::class,
        OutboundMessageEntity::class,
        AppointmentEntity::class,
    ],
    // v12: ClientEntity.agentCallAttempts (per-agent attempt count from the
    // server, drives the "Sin llamar" vs "Para reintentar" split).
    // v13: NoteEntity author snapshot (authorId/Name/Role) — first MANUAL
    // migration (Migrations.kt). Since the identity-keyed-wipe model, Room
    // is NOT a disposable cache anymore: it holds un-synced PENDING rows
    // that survive logout, so destructive migration would destroy field
    // data. Every schema change from here on needs a hand-written step.
    // v14: ClientEntity.cycleStartedAt (work-cycle boundary set by the admin
    // reassignment) — MIGRATION_13_14.
    // v15: `reminders` (RF-02) and `outbound_messages` (WhatsApp opened) —
    // MIGRATION_14_15.
    // v16: InteractionEntity author (agentId/agentName) — calls inherited
    // through a client transfer show who made them. MIGRATION_15_16.
    // v17: `appointments` — the client's current appointment (Fase 2,
    // punto 3). MIGRATION_16_17.
    //
    // RULE: no later build may declare a version below 17 (a downgrade
    // crashes on open instead of wiping — see Migrations.kt). The schema of
    // every version is exported to app/schemas and must be committed.
    version = 17,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun clientDao(): ClientDao
    abstract fun interactionDao(): InteractionDao
    abstract fun noteDao(): NoteDao
    abstract fun followUpDao(): FollowUpDao
    abstract fun missedCallDao(): MissedCallDao
    abstract fun localAgentStatusChangeDao(): LocalAgentStatusChangeDao
    abstract fun reminderDao(): ReminderDao
    abstract fun outboundMessageDao(): OutboundMessageDao
    abstract fun appointmentDao(): AppointmentDao

    companion object {
        const val DATABASE_NAME = "calls_agent.db"
    }
}
