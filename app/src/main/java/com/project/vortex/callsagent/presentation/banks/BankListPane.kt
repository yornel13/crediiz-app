package com.project.vortex.callsagent.presentation.banks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.domain.model.CatalogBank

@Composable
internal fun BankListPane(
    state: BanksUiState,
    selectedKey: String?,
    onSelect: (String) -> Unit,
) {
    val catalog = state.catalog
    when {
        !state.loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        catalog == null -> EmptyCatalog()
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            item(key = CREDIIZ_BENEFITS_KEY) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.banks_crediiz_benefits)) },
                    supportingContent = { Text(stringResource(R.string.banks_crediiz_benefits_hint)) },
                    leadingContent = { Icon(Icons.Filled.CardGiftcard, contentDescription = null) },
                    colors = rowColors(selectedKey == CREDIIZ_BENEFITS_KEY),
                    modifier = Modifier.clickable { onSelect(CREDIIZ_BENEFITS_KEY) },
                )
                HorizontalDivider()
            }
            items(catalog.banks, key = { it.id }) { bank ->
                BankRow(
                    bank = bank,
                    updated = bank.code in state.updatedCodes,
                    selected = bank.id == selectedKey,
                    onClick = { onSelect(bank.id) },
                )
            }
        }
    }
}

@Composable
private fun BankRow(bank: CatalogBank, updated: Boolean, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(bank.name) },
        supportingContent = {
            Text("${appointmentModeLabel(bank.appointmentMode)} · ${pluralStringResource(R.plurals.banks_branch_count, bank.branches.size, bank.branches.size)}")
        },
        leadingContent = { Icon(Icons.Filled.AccountBalance, contentDescription = null) },
        trailingContent = if (updated) {
            { UpdatedChip() }
        } else {
            null
        },
        colors = rowColors(selected),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
internal fun UpdatedChip() {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = stringResource(R.string.banks_updated_badge),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun rowColors(selected: Boolean) = ListItemDefaults.colors(
    containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
)

@Composable
private fun EmptyCatalog() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.banks_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.banks_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
