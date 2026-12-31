package com.project.vortex.callsagent.domain.model

/** What the admin configures for the tablets, cached on the device. */
data class AgentSettings(
    val businessCalendar: BusinessCalendar,
    /** Preset messages by key (e.g. `FOLLOW_UP_NO_ANSWER`). */
    val messageTemplates: Map<String, String>,
    /** Digits with country code where agents send appointment reports; `null` = no button. */
    val appointmentReportWhatsApp: String? = null,
) {
    companion object {
        const val TEMPLATE_FOLLOW_UP_NO_ANSWER = "FOLLOW_UP_NO_ANSWER"
        const val TEMPLATE_APPOINTMENT_CONFIRMATION = "APPOINTMENT_CONFIRMATION"
        const val TEMPLATE_APPOINTMENT_REMINDER = "APPOINTMENT_REMINDER"
        const val TEMPLATE_APPOINTMENT_REPORT = "APPOINTMENT_REPORT"

        val DEFAULT = AgentSettings(BusinessCalendar.UNRESTRICTED, emptyMap())
    }
}
