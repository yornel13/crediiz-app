package com.project.vortex.callsagent.data.mapper

import com.project.vortex.callsagent.data.remote.dto.BankCatalogResponse
import com.project.vortex.callsagent.data.remote.dto.CatalogBankDto
import com.project.vortex.callsagent.data.remote.dto.CatalogBranchDto
import com.project.vortex.callsagent.domain.model.AppointmentMode
import com.project.vortex.callsagent.domain.model.BankCatalog
import com.project.vortex.callsagent.domain.model.BusinessCalendar
import com.project.vortex.callsagent.domain.model.CatalogBank
import com.project.vortex.callsagent.domain.model.CatalogBranch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime

/**
 * Server catalog → domain. Like the settings mapper, a malformed entry is
 * skipped (or defaulted) instead of failing the whole catalog.
 */
fun BankCatalogResponse.toDomain(): BankCatalog = BankCatalog(
    banks = banks.map { it.toDomain() },
    crediizBenefits = crediizBenefits,
)

private fun CatalogBankDto.toDomain(): CatalogBank = CatalogBank(
    id = id,
    code = code,
    name = name,
    attentionNote = attentionNote?.takeIf { it.isNotBlank() },
    // An unknown mode (a newer backend) degrades to the most common one.
    appointmentMode = runCatching { AppointmentMode.valueOf(appointmentMode) }
        .getOrDefault(AppointmentMode.SCHEDULED),
    allowsExternalSigning = allowsExternalSigning,
    branches = branches.map { it.toDomain() },
    policies = policies,
    policiesUpdatedAt = policiesUpdatedAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
    benefits = benefits,
)

private fun CatalogBranchDto.toDomain(): CatalogBranch = CatalogBranch(
    id = id,
    name = name,
    city = city,
    address = address,
    weeklyHours = weeklyHours.mapNotNull { entry ->
        runCatching {
            DayOfWeek.of(entry.weekday) to
                BusinessCalendar.OpeningHours(LocalTime.parse(entry.open), LocalTime.parse(entry.close))
        }.getOrNull()
    }.toMap(),
    note = note?.takeIf { it.isNotBlank() },
)
