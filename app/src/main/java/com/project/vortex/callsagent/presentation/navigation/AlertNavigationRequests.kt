package com.project.vortex.callsagent.presentation.navigation

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Where a tapped alert notification should land. */
sealed interface AlertTarget {
    data class Client(val clientId: String) : AlertTarget
    data object Reminders : AlertTarget
}

/**
 * Hands the target of a tapped alert from [com.project.vortex.callsagent.MainActivity]
 * to the Home screen. Held until consumed, so a tap that first bounces
 * through login or onboarding still lands afterwards.
 */
@Singleton
class AlertNavigationRequests @Inject constructor() {
    private val _pending = MutableStateFlow<AlertTarget?>(null)
    val pending: StateFlow<AlertTarget?> = _pending.asStateFlow()

    fun handle(intent: Intent?) {
        val target = parse(intent) ?: return
        _pending.value = target
    }

    fun consume() {
        _pending.value = null
    }

    companion object {
        const val EXTRA_TARGET = "alert_target"
        const val EXTRA_CLIENT_ID = "alert_target_client_id"
        const val TARGET_CLIENT = "client"
        const val TARGET_REMINDERS = "reminders"

        fun parse(intent: Intent?): AlertTarget? = when (intent?.getStringExtra(EXTRA_TARGET)) {
            TARGET_CLIENT -> intent.getStringExtra(EXTRA_CLIENT_ID)?.let { AlertTarget.Client(it) }
            TARGET_REMINDERS -> AlertTarget.Reminders
            else -> null
        }
    }
}
