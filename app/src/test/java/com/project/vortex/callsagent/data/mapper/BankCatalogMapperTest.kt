package com.project.vortex.callsagent.data.mapper

import com.project.vortex.callsagent.data.remote.dto.BankCatalogResponse
import com.project.vortex.callsagent.data.repository.recordNewBanks
import com.project.vortex.callsagent.domain.model.AppointmentMode
import com.project.vortex.callsagent.domain.model.hasUnseenPolicies
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant

/**
 * `GET /banks/catalog` → domain, parsed from JSON as the backend sends it,
 * and the local "Actualizado" mark (decision C3).
 */
class BankCatalogMapperTest {

    private val adapter = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
        .adapter(BankCatalogResponse::class.java)

    private fun catalog(policiesUpdatedAt: String?, mode: String = "WALK_IN") = adapter.fromJson(
        """
        {
          "banks": [{
            "_id": "b1", "code": "BAC", "name": "BAC", "attentionNote": "  ",
            "appointmentMode": "$mode", "allowsExternalSigning": false,
            "branches": [{
              "_id": "s1", "name": "Av. Perú", "city": "Panamá", "address": "X", "note": null,
              "weeklyHours": [
                { "weekday": 1, "open": "08:00", "close": "15:00" },
                { "weekday": 9, "open": "08:00", "close": "15:00" }
              ]
            }],
            "policies": ["Edad máxima: 75 años."],
            "policiesUpdatedAt": ${policiesUpdatedAt?.let { "\"$it\"" } ?: "null"},
            "benefits": []
          }],
          "crediizBenefits": ["Préstamo asegurado."],
          "updatedAt": "2026-12-28T15:00:00.000Z"
        }
        """.trimIndent(),
    )!!

    @Test
    fun `maps the catalog and skips a malformed weekday`() {
        val domain = catalog("2026-12-28T15:00:00.000Z").toDomain()
        val bank = domain.banks.single()
        assertEquals("b1", bank.id)
        assertEquals(AppointmentMode.WALK_IN, bank.appointmentMode)
        assertNull(bank.attentionNote)
        assertEquals(setOf(DayOfWeek.MONDAY), bank.branches.single().weeklyHours.keys)
        assertEquals(Instant.parse("2026-12-28T15:00:00Z"), bank.policiesUpdatedAt)
        assertEquals(listOf("Préstamo asegurado."), domain.crediizBenefits)
    }

    @Test
    fun `an unknown appointment mode degrades to SCHEDULED`() {
        val bank = catalog(null, mode = "SOMETHING_NEW").toDomain().banks.single()
        assertEquals(AppointmentMode.SCHEDULED, bank.appointmentMode)
    }

    @Test
    fun `the first download records every bank as seen`() {
        val response = catalog("2026-12-28T15:00:00.000Z")
        val seen = recordNewBanks(emptyMap(), response)
        assertFalse(response.toDomain().banks.single().hasUnseenPolicies(seen))
    }

    @Test
    fun `a later policy change lights the mark until it is seen`() {
        val seen = recordNewBanks(emptyMap(), catalog("2026-12-28T15:00:00.000Z"))
        val changed = catalog("2026-12-30T10:00:00.000Z")
        val bank = changed.toDomain().banks.single()
        assertEquals(seen, recordNewBanks(seen, changed))
        assertTrue(bank.hasUnseenPolicies(seen))
        assertFalse(bank.hasUnseenPolicies(seen + ("BAC" to Instant.parse("2026-12-30T10:00:00Z"))))
    }

    @Test
    fun `a bank first downloaded without policies is marked when they arrive`() {
        val seen = recordNewBanks(emptyMap(), catalog(null))
        assertTrue(catalog("2026-12-30T10:00:00.000Z").toDomain().banks.single().hasUnseenPolicies(seen))
    }
}
