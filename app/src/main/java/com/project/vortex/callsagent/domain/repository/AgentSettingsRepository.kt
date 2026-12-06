package com.project.vortex.callsagent.domain.repository

import com.project.vortex.callsagent.domain.model.AgentSettings
import kotlinx.coroutines.flow.Flow

/** Admin settings cached on the device; refreshed with every pull. */
interface AgentSettingsRepository {

    /** Last settings received; [AgentSettings.DEFAULT] until the first pull. */
    val settings: Flow<AgentSettings>

    suspend fun refresh(): Result<Unit>
}
