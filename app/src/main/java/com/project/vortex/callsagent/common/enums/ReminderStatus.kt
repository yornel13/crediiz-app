package com.project.vortex.callsagent.common.enums

/**
 * Lifecycle of a reminder (RF-02). "Vencido" is NOT a status: it is a
 * PENDING reminder whose time already passed, derived on screen.
 */
enum class ReminderStatus {
    PENDING,
    DONE,
    CANCELLED,
}
