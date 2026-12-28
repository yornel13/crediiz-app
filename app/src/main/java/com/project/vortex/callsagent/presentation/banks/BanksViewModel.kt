package com.project.vortex.callsagent.presentation.banks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.project.vortex.callsagent.domain.model.BankCatalog
import com.project.vortex.callsagent.domain.model.CatalogBank
import com.project.vortex.callsagent.domain.model.hasUnseenPolicies
import com.project.vortex.callsagent.domain.repository.BankCatalogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BanksUiState(
    /** `null` = never downloaded on this device. */
    val catalog: BankCatalog? = null,
    /** `false` until the cache was read once. */
    val loaded: Boolean = false,
    /** Codes of the banks with the "Actualizado" mark. */
    val updatedCodes: Set<String> = emptySet(),
)

@HiltViewModel
class BanksViewModel @Inject constructor(
    private val repository: BankCatalogRepository,
) : ViewModel() {

    val uiState: StateFlow<BanksUiState> = combine(repository.catalog, repository.seenPolicies) { catalog, seen ->
        BanksUiState(
            catalog = catalog,
            loaded = true,
            updatedCodes = catalog?.banks.orEmpty().filter { it.hasUnseenPolicies(seen) }.map { it.code }.toSet(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BanksUiState())

    init {
        // An install that never synced since the update gets the catalog now
        // instead of waiting for the next pull.
        viewModelScope.launch {
            if (repository.catalog.first() == null) repository.refresh()
        }
    }

    /** The agent opened the bank: its current policies count as seen. */
    fun onBankOpened(bank: CatalogBank) {
        val updatedAt = bank.policiesUpdatedAt ?: return
        viewModelScope.launch { repository.markPoliciesSeen(bank.code, updatedAt) }
    }
}
