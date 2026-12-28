package com.project.vortex.callsagent.presentation.banks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.project.vortex.callsagent.R
import kotlinx.coroutines.launch

/** Detail key of the "Beneficios de Crediiz" entry (bank ids are ObjectIds). */
internal const val CREDIIZ_BENEFITS_KEY = "crediiz-benefits"

/**
 * "Bancos" tab: the catalog the admin maintains, read-only and offline.
 * List/detail like Clientes and Agenda; on a narrow screen the scaffold shows
 * one pane at a time and system back returns to the list.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun BanksScreen(viewModel: BanksViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()
    val selectedKey = navigator.currentDestination?.contentKey
    val listHidden = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] != PaneAdaptedValue.Expanded

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        listPane = {
            AnimatedPane {
                BankListPane(
                    state = state,
                    selectedKey = selectedKey,
                    onSelect = { key ->
                        scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, key) }
                    },
                )
            }
        },
        detailPane = {
            AnimatedPane {
                val catalog = state.catalog
                val bank = catalog?.banks?.firstOrNull { it.id == selectedKey }
                when {
                    catalog != null && selectedKey == CREDIIZ_BENEFITS_KEY -> CrediizBenefitsPane(
                        benefits = catalog.crediizBenefits,
                        showBack = listHidden,
                        onBack = { scope.launch { navigator.navigateBack() } },
                    )
                    bank != null -> BankDetailPane(
                        bank = bank,
                        wasUpdated = bank.code in state.updatedCodes,
                        showBack = listHidden,
                        onBack = { scope.launch { navigator.navigateBack() } },
                        onOpened = viewModel::onBankOpened,
                    )
                    else -> SelectHint()
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun SelectHint() {
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.banks_select_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
