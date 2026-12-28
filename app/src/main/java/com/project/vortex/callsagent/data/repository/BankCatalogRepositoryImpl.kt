package com.project.vortex.callsagent.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.project.vortex.callsagent.data.mapper.toDomain
import com.project.vortex.callsagent.data.remote.api.BankCatalogApi
import com.project.vortex.callsagent.data.remote.dto.BankCatalogResponse
import com.project.vortex.callsagent.domain.model.BankCatalog
import com.project.vortex.callsagent.domain.repository.BankCatalogRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "BankCatalogRepo"
private const val HTTP_NOT_MODIFIED = 304

private val Context.bankCatalogDataStore by preferencesDataStore(name = "bank_catalog")
private val KEY_CATALOG_JSON = stringPreferencesKey("catalog_json")
private val KEY_ETAG = stringPreferencesKey("etag")
private val KEY_SEEN_JSON = stringPreferencesKey("seen_policies_json")

/**
 * Caches `GET /banks/catalog` as its raw JSON so the catalog works offline,
 * during a call. Company-wide data: kept across logins. Revalidates with the
 * last `ETag`; a 304 leaves everything as it is.
 *
 * The "Actualizado" mark (decision C3) is local: per bank code, the
 * `policiesUpdatedAt` this device already showed. A bank the device has never
 * recorded — every bank on the first download — is recorded as seen, so the
 * mark only lights up for changes made after the agent had the bank.
 */
@Singleton
class BankCatalogRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: BankCatalogApi,
    moshi: Moshi,
) : BankCatalogRepository {

    private val catalogAdapter = moshi.adapter(BankCatalogResponse::class.java)
    private val seenAdapter = moshi.adapter<Map<String, String>>(
        Types.newParameterizedType(Map::class.java, String::class.java, String::class.java),
    )

    override val catalog: Flow<BankCatalog?> = context.bankCatalogDataStore.data
        .map { prefs -> prefs[KEY_CATALOG_JSON] }
        .distinctUntilChanged()
        .map { json -> json?.let(::parseCatalog)?.toDomain() }
        .flowOn(Dispatchers.Default)

    override val seenPolicies: Flow<Map<String, Instant>> = context.bankCatalogDataStore.data
        .map { prefs -> readSeen(prefs) }
        .distinctUntilChanged()

    override suspend fun refresh(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val current = context.bankCatalogDataStore.data.first()
            val etag = current[KEY_ETAG]?.takeIf { current[KEY_CATALOG_JSON] != null }
            val response = api.get(etag)
            if (response.code() == HTTP_NOT_MODIFIED) return@runCatching
            check(response.isSuccessful) { "GET banks/catalog failed: HTTP ${response.code()}" }
            val body = checkNotNull(response.body()) { "GET banks/catalog: empty body" }.data
            context.bankCatalogDataStore.edit { prefs ->
                prefs[KEY_CATALOG_JSON] = catalogAdapter.toJson(body)
                val newEtag = response.headers()["ETag"]
                if (newEtag != null) prefs[KEY_ETAG] = newEtag else prefs.remove(KEY_ETAG)
                prefs[KEY_SEEN_JSON] = writeSeen(recordNewBanks(readSeen(prefs), body))
            }
            Unit
        }
    }

    override suspend fun markPoliciesSeen(code: String, policiesUpdatedAt: Instant) {
        withContext(Dispatchers.IO) {
            context.bankCatalogDataStore.edit { prefs ->
                val seen = readSeen(prefs)
                if (seen[code]?.isBefore(policiesUpdatedAt) != false) {
                    prefs[KEY_SEEN_JSON] = writeSeen(seen + (code to policiesUpdatedAt))
                }
            }
        }
    }

    private fun parseCatalog(json: String): BankCatalogResponse? =
        runCatching { catalogAdapter.fromJson(json) }
            .onFailure { Log.w(TAG, "Cached catalog unreadable, ignoring it", it) }
            .getOrNull()

    private fun readSeen(prefs: Preferences): Map<String, Instant> =
        prefs[KEY_SEEN_JSON]
            ?.let { json -> runCatching { seenAdapter.fromJson(json) }.getOrNull() }
            ?.mapNotNull { (code, iso) -> runCatching { code to Instant.parse(iso) }.getOrNull() }
            ?.toMap()
            .orEmpty()

    private fun writeSeen(seen: Map<String, Instant>): String =
        seenAdapter.toJson(seen.mapValues { it.value.toString() })
}

/**
 * Pure: [seen] plus every bank of [catalog] not recorded yet, at its current
 * `policiesUpdatedAt` (or the epoch when it has none, so its first policies
 * light the mark).
 */
internal fun recordNewBanks(seen: Map<String, Instant>, catalog: BankCatalogResponse): Map<String, Instant> {
    val added = catalog.banks
        .filter { it.code !in seen }
        .associate { bank ->
            bank.code to (bank.policiesUpdatedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Instant.EPOCH)
        }
    return seen + added
}
