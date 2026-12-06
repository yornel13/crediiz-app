package com.project.vortex.callsagent.data.remote.dto

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** `agentName` is additive: payloads from older backends still parse. */
class ActivityInteractionDtoJsonTest {

    private val adapter = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
        .adapter(ActivityInteractionDto::class.java)

    private fun json(extra: String = "") = """
        {"id":"1","mobileSyncId":"m","clientId":"c","agentId":"agent-a",$extra
         "direction":"OUTBOUND","callStartedAt":"2026-07-01T09:00:00Z",
         "callEndedAt":"2026-07-01T09:01:00Z","durationSeconds":60,"outcome":"NO_ANSWER",
         "disconnectCause":null,"deviceCreatedAt":"2026-07-01T09:01:00Z",
         "createdAt":"2026-07-01T09:01:01Z"}
    """.trimIndent()

    @Test
    fun `agentName is read when present`() {
        assertEquals("Ana", adapter.fromJson(json("\"agentName\":\"Ana\","))!!.agentName)
    }

    @Test
    fun `a payload without agentName still parses`() {
        val dto = adapter.fromJson(json())!!

        assertNull(dto.agentName)
        assertEquals("agent-a", dto.agentId)
    }
}
