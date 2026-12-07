package com.project.vortex.callsagent.presentation.postcall.whatsapp

import com.project.vortex.callsagent.common.util.PhoneNormalizer
import java.net.URLEncoder

/**
 * Pure helpers to prefill the "client didn't answer" WhatsApp (decision B3).
 * The agent always reviews and can edit the text before opening WhatsApp.
 */
object WhatsAppMessage {

    /** Same default as calls-core `DEFAULT_MESSAGE_TEMPLATES`: used until the first settings pull. */
    const val DEFAULT_FOLLOW_UP_NO_ANSWER =
        "Hola {cliente}, le saluda {agente} de Crediiz. Intentamos comunicarnos con usted " +
            "para dar seguimiento a su solicitud. ¿A qué hora le podemos llamar?"

    private const val CLIENT_PLACEHOLDER = "{cliente}"
    private const val AGENT_PLACEHOLDER = "{agente}"
    private const val UTF_8 = "UTF-8"

    fun fill(template: String, clientName: String, agentName: String): String =
        template.replace(CLIENT_PLACEHOLDER, clientName).replace(AGENT_PLACEHOLDER, agentName)

    /**
     * `https://wa.me/<international number>?text=<message>`. Handled by
     * WhatsApp and WhatsApp Business alike. `+` must not stay as a space.
     * Uses the `String` charset overload on purpose: the `Charset` one is
     * API 33 and minSdk is 30 (it crashed on Android 11-12 tablets).
     */
    fun link(phone: String, message: String): String {
        val text = URLEncoder.encode(message, UTF_8).replace("+", "%20")
        return "https://wa.me/${PhoneNormalizer.normalize(phone)}?text=$text"
    }

    /**
     * The stored agent name is still the e-mail prefix (no `/agents/me` yet):
     * `ana.perez` → `Ana Perez`, so the greeting reads like a name.
     */
    fun displayAgentName(stored: String?): String =
        stored.orEmpty()
            .split('.', '_', '-', ' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.lowercase().replaceFirstChar(Char::titlecase) }
}
