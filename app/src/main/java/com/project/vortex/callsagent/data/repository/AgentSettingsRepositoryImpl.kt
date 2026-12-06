package com.project.vortex.callsagent.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.project.vortex.callsagent.data.mapper.toDomain
import com.project.vortex.callsagent.data.remote.api.AgentSettingsApi
import com.project.vortex.callsagent.data.remote.dto.AgentSettingsResponse
import com.project.vortex.callsagent.domain.model.AgentSettings
import com.project.vortex.callsagent.domain.repository.AgentSettingsRepository
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AgentSettingsRepo"

private val Context.agentSettingsDataStore by preferencesDataStore(name = "agent_settings")
private val KEY_SETTINGS_JSON = stringPreferencesKey("settings_json")

/**
 * Caches `GET /settings/agent` as its raw JSON so the pickers and the
 * WhatsApp sheet work offline. Company-wide data: kept across logins.
 */
@Singleton
class AgentSettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AgentSettingsApi,
    moshi: Moshi,
) : AgentSettingsRepository {

    private val adapter = moshi.adapter(AgentSettingsResponse::class.java)

    override val settings: Flow<AgentSettings> = context.agentSettingsDataStore.data
        .map { prefs -> prefs[KEY_SETTINGS_JSON]?.let(::parse) ?: AgentSettings.DEFAULT }
        .distinctUntilChanged()

    override suspend fun refresh(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = adapter.toJson(api.get().data)
            context.agentSettingsDataStore.edit { it[KEY_SETTINGS_JSON] = json }
            Unit
        }
    }

    private fun parse(json: String): AgentSettings? =
        runCatching { adapter.fromJson(json)?.toDomain() }
            .onFailure { Log.w(TAG, "Cached settings unreadable, using defaults", it) }
            .getOrNull()
}
