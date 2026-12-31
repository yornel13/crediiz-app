package com.project.vortex.callsagent.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/** `GET /banks/catalog`. Dates are ISO-8601 strings. */
@JsonClass(generateAdapter = true)
data class BankCatalogResponse(
    val banks: List<CatalogBankDto>,
    val crediizBenefits: List<String>,
    val updatedAt: String?,
)

@JsonClass(generateAdapter = true)
data class CatalogBankDto(
    @Json(name = "_id") val id: String,
    val code: String,
    val name: String,
    val attentionNote: String?,
    val appointmentMode: String,
    val allowsExternalSigning: Boolean,
    val branches: List<CatalogBranchDto>,
    val policies: List<String>,
    val policiesUpdatedAt: String?,
    val benefits: List<String>,
)

@JsonClass(generateAdapter = true)
data class CatalogBranchDto(
    @Json(name = "_id") val id: String,
    val name: String,
    val city: String,
    val address: String,
    val weeklyHours: List<WeeklyHoursDto>,
    val note: String?,
)
