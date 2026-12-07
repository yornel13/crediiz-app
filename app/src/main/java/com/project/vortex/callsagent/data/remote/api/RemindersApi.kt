package com.project.vortex.callsagent.data.remote.api

import com.project.vortex.callsagent.data.remote.dto.AgentSettingsResponse
import com.project.vortex.callsagent.data.remote.dto.ApiEnvelope
import com.project.vortex.callsagent.data.remote.dto.ReminderResponse
import retrofit2.http.GET

interface RemindersApi {

    /** The agent's PENDING reminders plus the DONE/CANCELLED of the last 30 days. */
    @GET("reminders/mine")
    suspend fun getMine(): ApiEnvelope<List<ReminderResponse>>
}

interface AgentSettingsApi {

    @GET("settings/agent")
    suspend fun get(): ApiEnvelope<AgentSettingsResponse>
}
