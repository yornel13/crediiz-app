package com.project.vortex.callsagent.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * The client's current appointment, one row per client (Room v17). Mirrors
 * `currentAppointment` of `GET /clients/assigned`; replaced on every pull and
 * after every online appointment action. Enums and Panama date/time are kept
 * as the server's strings so a value this build does not know never breaks
 * the read (the mapper skips it).
 */
@Entity(tableName = "appointments")
data class AppointmentEntity(
    @PrimaryKey val clientId: String,
    val id: String,
    val bankId: String,
    val bankCode: String,
    val bankName: String,
    val appointmentMode: String,
    val place: String,
    val branchId: String?,
    val branchName: String?,
    val branchCity: String?,
    val branchAddress: String?,
    val externalAddress: String?,
    val locationNote: String?,
    /** `YYYY-MM-DD`, Panama. */
    val date: String?,
    /** `HH:mm`, Panama. */
    val time: String?,
    val startsAt: Instant?,
    val status: String,
    val declineReason: String?,
    val signingStatus: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)
