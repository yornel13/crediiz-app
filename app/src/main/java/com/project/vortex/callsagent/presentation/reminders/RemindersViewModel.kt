package com.project.vortex.callsagent.presentation.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.data.sync.SyncScheduler
import com.project.vortex.callsagent.domain.model.Reminder
import com.project.vortex.callsagent.domain.repository.ReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** What the reminder editor sheet returns. `editing` = null creates a new one. */
data class ReminderDraft(
    val editing: Reminder?,
    val clientId: String?,
    val clientName: String?,
    val clientPhone: String?,
    val note: String,
    val scheduledAt: Instant,
)

/**
 * Reminders of the agent (RF-02): the Agenda's "Recordatorios" view and the
 * block in the client detail. Every change is local first and queued for
 * the next sync; the alerts follow from Room on their own
 * (`LocalAlertScheduler`).
 */
@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val repository: ReminderRepository,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {

    /** Every reminder on the device (any status), by time. */
    val all: StateFlow<List<Reminder>> = repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** PENDING count for the view pill. */
    val pendingCount: StateFlow<Int> = repository.observeAll()
        .map { list -> list.count { it.status == ReminderStatus.PENDING } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /**
     * Wall clock refreshed every minute. The single "now" of the reminder
     * UI: sections, each row's overdue state and the calendar's "today"
     * all read it, so they never disagree.
     */
    val now: StateFlow<Instant> = minuteTicks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Instant.now())

    /** Re-buckets on every tick too, so "Hoy" moves to "Vencidos" on time. */
    val sections: StateFlow<Map<ReminderSection, List<Reminder>>> = combine(
        repository.observeAll(),
        now,
    ) { list, now -> buildReminderSections(list, now, BusinessConfig.BUSINESS_TIMEZONE) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun forClient(clientId: String): Flow<List<Reminder>> = repository.observeForClient(clientId)

    fun save(draft: ReminderDraft) = launchAndSync {
        val editing = draft.editing
        if (editing == null) {
            repository.create(draft.clientId, draft.clientName, draft.clientPhone, draft.note, draft.scheduledAt)
        } else {
            repository.edit(editing.mobileSyncId, draft.note, draft.scheduledAt)
        }
    }

    fun markDone(reminder: Reminder) = launchAndSync { repository.markDone(reminder.mobileSyncId) }

    fun reopen(reminder: Reminder) = launchAndSync { repository.reopen(reminder.mobileSyncId) }

    fun cancel(reminder: Reminder) = launchAndSync { repository.cancel(reminder.mobileSyncId) }

    private fun minuteTicks(): Flow<Instant> = flow {
        while (true) {
            emit(Instant.now())
            delay(TICK_MILLIS)
        }
    }

    private fun launchAndSync(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            syncScheduler.triggerImmediateSync()
        }
    }

    private companion object {
        const val TICK_MILLIS = 60_000L
    }
}
