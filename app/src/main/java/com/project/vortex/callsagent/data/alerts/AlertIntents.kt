package com.project.vortex.callsagent.data.alerts

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.project.vortex.callsagent.domain.alerts.AlertKind
import com.project.vortex.callsagent.domain.alerts.PlannedAlert

/**
 * The broadcast that carries one alert to [AlertReceiver]. The data URI makes
 * each key a distinct PendingIntent (extras do not count for identity), so
 * the same key always updates/cancels the same alarm.
 */
internal object AlertIntents {
    const val EXTRA_KEY = "alert_key"
    const val EXTRA_KIND = "alert_kind"
    const val EXTRA_CLIENT_ID = "alert_client_id"
    const val EXTRA_CLIENT_NAME = "alert_client_name"
    const val EXTRA_BODY = "alert_body"

    fun uri(key: String): Uri = Uri.parse("callsagent://alert/$key")

    fun broadcast(context: Context, alert: PlannedAlert): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AlertReceiver::class.java).apply {
                data = uri(alert.key)
                putExtra(EXTRA_KEY, alert.key)
                putExtra(EXTRA_KIND, alert.kind.name)
                putExtra(EXTRA_CLIENT_ID, alert.clientId)
                putExtra(EXTRA_CLIENT_NAME, alert.clientName)
                putExtra(EXTRA_BODY, alert.body)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Existing PendingIntent for [key], or null when none is scheduled. */
    fun existing(context: Context, key: String): PendingIntent? =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AlertReceiver::class.java).apply { data = uri(key) },
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )

    fun kindOf(intent: Intent): AlertKind? =
        intent.getStringExtra(EXTRA_KIND)?.let { runCatching { AlertKind.valueOf(it) }.getOrNull() }
}
