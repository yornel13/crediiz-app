package com.project.vortex.callsagent.presentation.postcall

import com.project.vortex.callsagent.presentation.postcall.whatsapp.WhatsAppMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppMessageTest {
    @Test
    fun `fills both placeholders`() {
        val text = WhatsAppMessage.fill("Hola {cliente}, soy {agente}. {cliente}", "María", "Ana")
        assertEquals("Hola María, soy Ana. María", text)
    }

    @Test
    fun `link uses the normalized number and encodes spaces as %20`() {
        val link = WhatsAppMessage.link("6123-4567", "Hola María ¿qué tal?")
        assertTrue(link.startsWith("https://wa.me/50761234567?text="))
        assertFalse(link.contains("+"))
        assertTrue(link.contains("Hola%20Mar%C3%ADa"))
    }

    @Test
    fun `agent e-mail prefix reads like a name`() {
        assertEquals("Ana Perez", WhatsAppMessage.displayAgentName("ana.perez"))
        assertEquals("", WhatsAppMessage.displayAgentName(null))
    }
}
