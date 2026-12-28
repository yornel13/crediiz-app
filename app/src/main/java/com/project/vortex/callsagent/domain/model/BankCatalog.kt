package com.project.vortex.callsagent.domain.model

import java.time.DayOfWeek
import java.time.Instant

/**
 * Bank catalog the admin maintains (`GET /banks/catalog`): what the agent
 * consults during a call. Only active banks and branches reach the device.
 */
data class BankCatalog(
    val banks: List<CatalogBank>,
    /** Crediiz's own benefits, the same with every bank. */
    val crediizBenefits: List<String>,
) {
    companion object {
        val EMPTY = BankCatalog(emptyList(), emptyList())
    }
}

enum class AppointmentMode {
    /** Branch, day and hour within the branch hours. */
    SCHEDULED,

    /** Branch and day; the client is served in order of arrival. */
    WALK_IN,

    /** The bank sets place, day and hour with the client. */
    BANK_COORDINATES,
}

data class CatalogBank(
    val id: String,
    val code: String,
    val name: String,
    val attentionNote: String?,
    val appointmentMode: AppointmentMode,
    val allowsExternalSigning: Boolean,
    /** By city, then name. */
    val branches: List<CatalogBranch>,
    val policies: List<String>,
    /** Last time the policies changed; `null` = never loaded. */
    val policiesUpdatedAt: Instant?,
    val benefits: List<String>,
)

data class CatalogBranch(
    val id: String,
    val name: String,
    val city: String,
    val address: String,
    /** A missing weekday is closed; empty = hours not loaded yet. */
    val weeklyHours: Map<DayOfWeek, BusinessCalendar.OpeningHours>,
    val note: String?,
)

/**
 * "Actualizado" mark (decision C3): the policies changed after the last time
 * this device showed them. A bank never recorded is not marked.
 */
fun CatalogBank.hasUnseenPolicies(seen: Map<String, Instant>): Boolean {
    val updatedAt = policiesUpdatedAt ?: return false
    val seenAt = seen[code] ?: return false
    return updatedAt.isAfter(seenAt)
}
