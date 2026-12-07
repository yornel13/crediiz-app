package com.project.vortex.callsagent.data.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.project.vortex.callsagent.MainActivity
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.domain.alerts.AlertKind
import com.project.vortex.callsagent.presentation.navigation.AlertNavigationRequests

/** Builds and posts the alert notification (design §5.3). */
internal object AlertNotifier {
    const val CHANNEL_ID = "reminders_alerts"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.alerts_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = context.getString(R.string.alerts_channel_description) },
        )
    }

    /**
     * @param silent true during a call (decision B5): the notification is
     * posted without sound or heads-up so it never covers the call.
     */
    fun post(
        context: Context,
        key: String,
        kind: AlertKind,
        clientId: String?,
        clientName: String?,
        body: String,
        silent: Boolean,
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val title = when {
            kind == AlertKind.FOLLOW_UP -> context.getString(
                R.string.alerts_follow_up_title,
                clientName ?: context.getString(R.string.agenda_client_fallback),
            )
            clientName != null -> context.getString(R.string.alerts_reminder_client_title, clientName)
            else -> context.getString(R.string.alerts_reminder_title)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSilent(silent)
            .setAutoCancel(true)
            .setContentIntent(openIntent(context, key, clientId))
            .build()
        NotificationManagerCompat.from(context).notify(key.hashCode(), notification)
    }

    /** Removes every alert notification still in the tray. */
    fun cancelShown(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications
            .filter { it.notification.channelId == CHANNEL_ID }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    /** Client-tied alerts open the client; free reminders open the list. */
    private fun openIntent(context: Context, key: String, clientId: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            data = Uri.parse("callsagent://open/$key")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (clientId != null) {
                putExtra(AlertNavigationRequests.EXTRA_TARGET, AlertNavigationRequests.TARGET_CLIENT)
                putExtra(AlertNavigationRequests.EXTRA_CLIENT_ID, clientId)
            } else {
                putExtra(AlertNavigationRequests.EXTRA_TARGET, AlertNavigationRequests.TARGET_REMINDERS)
            }
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
