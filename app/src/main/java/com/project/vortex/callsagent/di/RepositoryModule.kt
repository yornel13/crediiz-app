package com.project.vortex.callsagent.di

import com.project.vortex.callsagent.data.repository.AgentSettingsRepositoryImpl
import com.project.vortex.callsagent.data.repository.AppointmentRepositoryImpl
import com.project.vortex.callsagent.data.repository.BankCatalogRepositoryImpl
import com.project.vortex.callsagent.data.repository.AuthRepositoryImpl
import com.project.vortex.callsagent.data.repository.ClientActivityRepositoryImpl
import com.project.vortex.callsagent.data.repository.ClientRepositoryImpl
import com.project.vortex.callsagent.data.repository.FollowUpRepositoryImpl
import com.project.vortex.callsagent.data.repository.InteractionRepositoryImpl
import com.project.vortex.callsagent.data.repository.MissedCallRepositoryImpl
import com.project.vortex.callsagent.data.repository.NoteRepositoryImpl
import com.project.vortex.callsagent.data.repository.OutboundMessageRepositoryImpl
import com.project.vortex.callsagent.data.repository.ReminderRepositoryImpl
import com.project.vortex.callsagent.domain.repository.AgentSettingsRepository
import com.project.vortex.callsagent.domain.repository.AppointmentRepository
import com.project.vortex.callsagent.domain.repository.BankCatalogRepository
import com.project.vortex.callsagent.domain.repository.AuthRepository
import com.project.vortex.callsagent.domain.repository.ClientActivityRepository
import com.project.vortex.callsagent.domain.repository.ClientRepository
import com.project.vortex.callsagent.domain.repository.FollowUpRepository
import com.project.vortex.callsagent.domain.repository.InteractionRepository
import com.project.vortex.callsagent.domain.repository.MissedCallRepository
import com.project.vortex.callsagent.domain.repository.NoteRepository
import com.project.vortex.callsagent.domain.repository.OutboundMessageRepository
import com.project.vortex.callsagent.domain.repository.ReminderRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindClientRepository(impl: ClientRepositoryImpl): ClientRepository

    @Binds
    @Singleton
    abstract fun bindInteractionRepository(impl: InteractionRepositoryImpl): InteractionRepository

    @Binds
    @Singleton
    abstract fun bindNoteRepository(impl: NoteRepositoryImpl): NoteRepository

    @Binds
    @Singleton
    abstract fun bindFollowUpRepository(impl: FollowUpRepositoryImpl): FollowUpRepository

    @Binds
    @Singleton
    abstract fun bindMissedCallRepository(impl: MissedCallRepositoryImpl): MissedCallRepository

    @Binds
    @Singleton
    abstract fun bindReminderRepository(impl: ReminderRepositoryImpl): ReminderRepository

    @Binds
    @Singleton
    abstract fun bindOutboundMessageRepository(
        impl: OutboundMessageRepositoryImpl,
    ): OutboundMessageRepository

    @Binds
    @Singleton
    abstract fun bindAgentSettingsRepository(
        impl: AgentSettingsRepositoryImpl,
    ): AgentSettingsRepository

    @Binds
    @Singleton
    abstract fun bindAppointmentRepository(
        impl: AppointmentRepositoryImpl,
    ): AppointmentRepository

    @Binds
    @Singleton
    abstract fun bindBankCatalogRepository(
        impl: BankCatalogRepositoryImpl,
    ): BankCatalogRepository

    @Binds
    @Singleton
    abstract fun bindClientActivityRepository(
        impl: ClientActivityRepositoryImpl,
    ): ClientActivityRepository
}
