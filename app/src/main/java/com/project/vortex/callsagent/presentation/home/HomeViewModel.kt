package com.project.vortex.callsagent.presentation.home

import com.project.vortex.callsagent.presentation.navigation.AlertNavigationRequests
import com.project.vortex.callsagent.presentation.navigation.AlertTarget
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.project.vortex.callsagent.domain.model.hasUnseenPolicies
import com.project.vortex.callsagent.domain.repository.BankCatalogRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.project.vortex.callsagent.data.sync.LoginHydrationState
import com.project.vortex.callsagent.domain.call.CallReadiness
import com.project.vortex.callsagent.domain.call.CallReadinessProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val loginHydrationState: LoginHydrationState,
    private val callReadinessProvider: CallReadinessProvider,
    private val alertNavigationRequests: AlertNavigationRequests,
    bankCatalogRepository: BankCatalogRepository,
) : ViewModel() {

    /** Some bank has policies the agent has not opened yet: dot on the Bancos tab. */
    val banksHaveUpdates: StateFlow<Boolean> = combine(
        bankCatalogRepository.catalog,
        bankCatalogRepository.seenPolicies,
    ) { catalog, seen -> catalog?.banks?.any { it.hasUnseenPolicies(seen) } == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Target of a tapped alert notification, until [consumeAlertTarget]. */
    val alertTarget: StateFlow<AlertTarget?> = alertNavigationRequests.pending

    fun consumeAlertTarget() = alertNavigationRequests.consume()

    val isStaleData: StateFlow<Boolean> = loginHydrationState.isStale

    /**
     * Combined VoIP + SIP readiness — drives the persistent banner
     * above the tabs. Three actionable variants (Unassigned /
     * Disconnected / Connecting) plus Ready (banner hidden) plus
     * Unknown (banner hidden, treated as "still loading").
     */
    val callReadiness: StateFlow<CallReadiness> = callReadinessProvider.readiness

    fun dismissStaleBanner() = loginHydrationState.dismiss()

    /** Tap "Reintentar" on the SIP-disconnected banner. */
    fun retrySipRegistration() = callReadinessProvider.retry()
}
