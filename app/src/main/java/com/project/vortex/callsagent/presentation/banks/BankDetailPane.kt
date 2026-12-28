package com.project.vortex.callsagent.presentation.banks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.domain.model.AppointmentMode
import com.project.vortex.callsagent.domain.model.CatalogBank
import com.project.vortex.callsagent.domain.model.CatalogBranch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

@Composable
internal fun BankDetailPane(
    bank: CatalogBank,
    /** The bank had the "Actualizado" mark when opened: kept visible while it stays open. */
    wasUpdated: Boolean,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpened: (CatalogBank) -> Unit,
) {
    val updatedWhenOpened = remember(bank.code) { wasUpdated }
    LaunchedEffect(bank.code, bank.policiesUpdatedAt) { onOpened(bank) }

    DetailColumn(title = bank.name, showBack = showBack, onBack = onBack) {
        Section(stringResource(R.string.banks_section_attention)) {
            Text(appointmentModeLabel(bank.appointmentMode), style = MaterialTheme.typography.bodyLarge)
            if (bank.allowsExternalSigning) {
                Text(stringResource(R.string.banks_external_signing), style = MaterialTheme.typography.bodyMedium)
            }
            bank.attentionNote?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }

        Section(stringResource(R.string.banks_section_branches)) {
            if (bank.branches.isEmpty()) {
                Muted(stringResource(R.string.banks_no_branches))
            } else {
                bank.branches.groupBy { it.city }.forEach { (city, branches) ->
                    Text(city, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    branches.forEach { BranchCard(it) }
                }
            }
        }

        Section(
            title = stringResource(R.string.banks_section_policies),
            trailing = if (updatedWhenOpened) {
                { UpdatedChip() }
            } else {
                null
            },
        ) {
            bank.policiesUpdatedAt?.let { at ->
                Muted(stringResource(R.string.banks_policies_updated_on, at.atZone(BusinessConfig.BUSINESS_TIMEZONE).format(DATE)))
            }
            if (bank.policies.isEmpty()) Muted(stringResource(R.string.banks_no_policies)) else Bullets(bank.policies)
        }

        if (bank.benefits.isNotEmpty()) {
            Section(stringResource(R.string.banks_section_benefits)) { Bullets(bank.benefits) }
        }
    }
}

@Composable
internal fun CrediizBenefitsPane(benefits: List<String>, showBack: Boolean, onBack: () -> Unit) {
    DetailColumn(title = stringResource(R.string.banks_crediiz_benefits), showBack = showBack, onBack = onBack) {
        Muted(stringResource(R.string.banks_crediiz_benefits_hint))
        Bullets(benefits)
    }
}

@Composable
private fun BranchCard(branch: CatalogBranch) {
    val locale = LocalConfiguration.current.locales[0]
    val today = remember { LocalDate.now(BusinessConfig.BUSINESS_TIMEZONE).dayOfWeek }
    val rows = remember(branch.weeklyHours, locale) { hoursRows(branch.weeklyHours, today, locale) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(branch.name, style = MaterialTheme.typography.titleMedium)
            Text(branch.address, style = MaterialTheme.typography.bodyMedium)
            if (rows.isEmpty()) Muted(stringResource(R.string.banks_hours_pending))
            rows.forEach { row ->
                val weight = if (row.isToday) FontWeight.Bold else FontWeight.Normal
                Row {
                    Text(
                        text = if (row.isToday) "${row.label} (${stringResource(R.string.banks_today)})" else row.label,
                        fontWeight = weight,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.width(160.dp),
                    )
                    Text(
                        text = row.hours ?: stringResource(R.string.banks_hours_closed),
                        fontWeight = weight,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (row.hours == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            branch.note?.let { Muted(it) }
        }
    }
}

@Composable
private fun DetailColumn(title: String, showBack: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.banks_back))
                }
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 8.dp))
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            content()
        }
    }
}

@Composable
private fun Section(title: String, trailing: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    HorizontalDivider()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Bullets(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            Row {
                Text("•", modifier = Modifier.width(16.dp), style = MaterialTheme.typography.bodyMedium)
                Text(item, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun appointmentModeLabel(mode: AppointmentMode): String = stringResource(
    when (mode) {
        AppointmentMode.SCHEDULED -> R.string.banks_mode_scheduled
        AppointmentMode.WALK_IN -> R.string.banks_mode_walk_in
        AppointmentMode.BANK_COORDINATES -> R.string.banks_mode_bank_coordinates
    },
)
