package com.project.vortex.callsagent.data.alerts

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import com.project.vortex.callsagent.domain.alerts.AlertPlanner
import com.project.vortex.callsagent.domain.alerts.PlannedAlert
import com.project.vortex.callsagent.domain.repository.FollowUpRepository
import com.project.vortex.callsagent.domain.repository.ReminderRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps one AlarmManager alarm per pending follow-up and reminder (design
 * §5). Room is the source of truth: every change re-plans the whole set,
 * schedules what is wanted and cancels what no longer is. The scheduled
 * keys are persisted so stale alarms can be cancelled after a restart.
 */
@Singleton
class LocalAlertScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val followUpRepository: FollowUpRepository,
    private val reminderRepository: ReminderRepository,
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val mutex = Mutex()

    /** Follows Room for the app's lifetime. Called once from the Application. */
    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(followUpRepository.observeAgenda(), reminderRepository.observePending()) { f, r ->
                AlertPlanner.plan(f, r, Instant.now())
            }.collect { apply(it) }
        }
    }

    /** One-shot re-plan (boot, clock or time-zone change). */
    suspend fun resync() {
        val plan = AlertPlanner.plan(
            followUpRepository.observeAgenda().first(),
            reminderRepository.observePending().first(),
            Instant.now(),
        )
        apply(plan)
    }

    /** Cancels everything; used when another agent takes the device. */
    suspend fun cancelAll() = mutex.withLock {
        scheduledKeys().forEach(::cancel)
        prefs.edit { remove(KEY_SCHEDULED) }
        // Notifications already shown carry the previous agent's clients.
        AlertNotifier.cancelShown(context)
    }

    private suspend fun apply(fullPlan: List<PlannedAlert>) = mutex.withLock {
        // Android caps an app at 500 live alarms and throws past it. The
        // nearest ones are scheduled; later ones get their turn as these fire
        // and Room re-emits. A failure must never take the app scope down.
        val plan = fullPlan.take(MAX_ALARMS)
        runCatching {
            AlertPlanner.stale(scheduledKeys(), plan).forEach(::cancel)
            plan.forEach(::schedule)
            prefs.edit { putStringSet(KEY_SCHEDULED, plan.mapTo(mutableSetOf()) { it.key }) }
        }.onFailure { Log.e(TAG, "Could not apply the alert plan", it) }
    }

    private fun schedule(alert: PlannedAlert) {
        val operation = AlertIntents.broadcast(context, alert)
        val at = alert.triggerAt.toEpochMilli()
        // Exact when allowed; otherwise the OS may delay it a few minutes,
        // which is still better than no alert at all.
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (exact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm refused, falling back to inexact", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    private fun cancel(key: String) {
        AlertIntents.existing(context, key)?.let { pending ->
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    private fun scheduledKeys(): Set<String> =
        prefs.getStringSet(KEY_SCHEDULED, emptySet()).orEmpty().toSet()

    private companion object {
        const val TAG = "LocalAlertScheduler"
        const val PREFS = "local_alerts"
        const val KEY_SCHEDULED = "scheduled_keys"
        const val MAX_ALARMS = 400
    }
}
