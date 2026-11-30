package com.project.vortex.callsagent.data.mapper

import com.project.vortex.callsagent.data.remote.dto.ClientResponse
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/**
 * `cycleStartedAt` contract (`GET /clients/assigned` → Room): the field is
 * optional on the wire. A backend that predates it — or an endpoint that does
 * not include it — must parse and map to `null`, never fail.
 *
 * Parsed from JSON (not built by hand) so the generated Moshi adapter's
 * handling of the absent key is part of what is verified.
 */
class ClientMapperTest {

    private val adapter = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
        .adapter(ClientResponse::class.java)

    private fun clientJson(extraFields: String = ""): String = """
        {
          "_id": "665f1c2e9b3a4d0012345678",
          "name": "Maria Perez",
          "phone": "66801776",
          "cedula": null,
          "ssNumber": null,
          "salary": 1200.5,
          "status": "PENDING",
          "removalReason": null,
          "assignedTo": "agent-1",
          "assignedAt": "2026-11-01T10:00:00.000Z",
          "callAttempts": 2,
          "agentCallAttempts": 2,
          "lastCalledAt": "2026-11-05T14:00:00.000Z",
          "lastOutcome": "NO_ANSWER",
          "lastNote": "no contesta",
          "queueOrder": 7,
          "extraData": null,
          "quotation": null,
          "uploadBatchId": null,
          "createdAt": "2026-10-01T00:00:00.000Z",
          "updatedAt": "2026-11-05T14:00:00.000Z"
          $extraFields
        }
    """.trimIndent()

    private fun parse(json: String): ClientResponse = requireNotNull(adapter.fromJson(json))

    @Test
    fun `cycleStartedAt present is parsed and mapped to an Instant`() {
        val dto = parse(clientJson(""", "cycleStartedAt": "2026-11-10T12:00:00.000Z""""))

        assertEquals("2026-11-10T12:00:00.000Z", dto.cycleStartedAt)
        assertEquals(Instant.parse("2026-11-10T12:00:00Z"), dto.toEntity().cycleStartedAt)
    }

    @Test
    fun `cycleStartedAt absent - older backend - maps to null`() {
        val dto = parse(clientJson())

        assertNull(dto.cycleStartedAt)
        assertNull(dto.toEntity().cycleStartedAt)
    }

    @Test
    fun `cycleStartedAt explicit null maps to null`() {
        val dto = parse(clientJson(""", "cycleStartedAt": null"""))

        assertNull(dto.cycleStartedAt)
        assertNull(dto.toEntity().cycleStartedAt)
    }

    @Test
    fun `unparseable cycleStartedAt degrades to null instead of throwing`() {
        val dto = parse(clientJson(""", "cycleStartedAt": "not-a-date""""))

        assertNull(dto.toEntity().cycleStartedAt)
    }

    @Test
    fun `the rest of the row is mapped unchanged when the cycle is present`() {
        val entity = parse(clientJson(""", "cycleStartedAt": "2026-11-10T12:00:00.000Z"""")).toEntity()

        assertEquals("665f1c2e9b3a4d0012345678", entity.id)
        assertEquals(2, entity.agentCallAttempts)
        assertEquals(Instant.parse("2026-11-05T14:00:00Z"), entity.lastCalledAt)
        assertEquals(7, entity.queueOrder)
    }
}
