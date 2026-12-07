package com.project.vortex.callsagent.data.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.project.vortex.callsagent.data.sync.InCallGate
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Fires one alert scheduled by [LocalAlertScheduler]. */
@AndroidEntryPoint
class AlertReceiver : BroadcastReceiver() {
    @Inject lateinit var inCallGate: InCallGate

    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(AlertIntents.EXTRA_KEY) ?: return
        val kind = AlertIntents.kindOf(intent) ?: return
        AlertNotifier.post(
            context = context,
            key = key,
            kind = kind,
            clientId = intent.getStringExtra(AlertIntents.EXTRA_CLIENT_ID),
            clientName = intent.getStringExtra(AlertIntents.EXTRA_CLIENT_NAME),
            body = intent.getStringExtra(AlertIntents.EXTRA_BODY).orEmpty(),
            silent = inCallGate.isInCall(),
        )
    }
}

/**
 * Alarms do not survive a reboot, and a clock or zone change shifts them:
 * re-plan from Room in either case.
 */
@AndroidEntryPoint
class AlertRescheduleReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: LocalAlertScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                scheduler.resync()
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
