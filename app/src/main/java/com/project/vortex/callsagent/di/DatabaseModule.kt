package com.project.vortex.callsagent.di

import android.content.Context
import androidx.room.Room
import com.project.vortex.callsagent.data.local.db.AppDatabase
import com.project.vortex.callsagent.data.local.db.ClientDao
import com.project.vortex.callsagent.data.local.db.FollowUpDao
import com.project.vortex.callsagent.data.local.db.InteractionDao
import com.project.vortex.callsagent.data.local.db.LocalAgentStatusChangeDao
import com.project.vortex.callsagent.data.local.db.MissedCallDao
import com.project.vortex.callsagent.data.local.db.NoteDao
import com.project.vortex.callsagent.data.local.db.OutboundMessageDao
import com.project.vortex.callsagent.data.local.db.AppointmentDao
import com.project.vortex.callsagent.data.local.db.ReminderDao
import com.project.vortex.callsagent.data.local.db.withMigrationPolicy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DATABASE_NAME,
        )
            // Migrations + what happens when no path exists (never a silent
            // wipe of un-pushed rows) — see [withMigrationPolicy].
            .withMigrationPolicy()
            .build()

    @Provides fun provideClientDao(db: AppDatabase): ClientDao = db.clientDao()
    @Provides fun provideInteractionDao(db: AppDatabase): InteractionDao = db.interactionDao()
    @Provides fun provideNoteDao(db: AppDatabase): NoteDao = db.noteDao()
    @Provides fun provideFollowUpDao(db: AppDatabase): FollowUpDao = db.followUpDao()
    @Provides fun provideMissedCallDao(db: AppDatabase): MissedCallDao = db.missedCallDao()
    @Provides fun provideReminderDao(db: AppDatabase): ReminderDao = db.reminderDao()
    @Provides fun provideAppointmentDao(db: AppDatabase): AppointmentDao = db.appointmentDao()
    @Provides
    fun provideOutboundMessageDao(db: AppDatabase): OutboundMessageDao = db.outboundMessageDao()
    @Provides
    fun provideLocalAgentStatusChangeDao(db: AppDatabase): LocalAgentStatusChangeDao =
        db.localAgentStatusChangeDao()
}
