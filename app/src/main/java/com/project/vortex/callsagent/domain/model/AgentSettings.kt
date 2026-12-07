package com.project.vortex.callsagent.domain.model

/** What the admin configures for the tablets, cached on the device. */
data class AgentSettings(
    val businessCalendar: BusinessCalendar,
    /** Preset messages by key (e.g. `FOLLOW_UP_NO_ANSWER`). */
    val messageTemplates: Map<String, String>,
) {
    companion object {
        const val TEMPLATE_FOLLOW_UP_NO_ANSWER = "FOLLOW_UP_NO_ANSWER"

        val DEFAULT = AgentSettings(BusinessCalendar.UNRESTRICTED, emptyMap())
    }
}
