package com.project.vortex.callsagent.domain.repository

import com.project.vortex.callsagent.domain.model.BankCatalog
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Bank catalog cached on the device; refreshed with every pull. */
interface BankCatalogRepository {

    /** Last catalog received; `null` until the first successful download. */
    val catalog: Flow<BankCatalog?>

    /** Per bank code, the `policiesUpdatedAt` this device already showed. */
    val seenPolicies: Flow<Map<String, Instant>>

    suspend fun refresh(): Result<Unit>

    /** Records the bank's current policies as seen (clears its "Actualizado" mark). */
    suspend fun markPoliciesSeen(code: String, policiesUpdatedAt: Instant)
}
