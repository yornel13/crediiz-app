package com.project.vortex.callsagent.presentation.postcall

import com.project.vortex.callsagent.domain.model.AgentSettings
import com.project.vortex.callsagent.domain.model.BusinessCalendar
import com.project.vortex.callsagent.domain.repository.AgentSettingsRepository
import com.project.vortex.callsagent.domain.repository.AuthRepository
import com.project.vortex.callsagent.domain.repository.OutboundMessageRepository
import com.project.vortex.callsagent.domain.schedule.BusinessHoursPolicy
import com.project.vortex.callsagent.domain.schedule.ScheduleRejection
import com.project.vortex.callsagent.presentation.postcall.whatsapp.WhatsAppMessage
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.FollowUpStatus
import com.project.vortex.callsagent.common.enums.NoteType
import com.project.vortex.callsagent.common.enums.SyncStatus
import com.project.vortex.callsagent.domain.call.CallEndingInsight
import com.project.vortex.callsagent.domain.call.FollowUpCadencePolicy
import com.project.vortex.callsagent.domain.call.OutcomeVisibilityPolicy
import com.project.vortex.callsagent.domain.call.schedulesFollowUp
import com.project.vortex.callsagent.data.sync.SyncScheduler
import com.project.vortex.callsagent.domain.model.Client
import com.project.vortex.callsagent.domain.model.FollowUp
import com.project.vortex.callsagent.domain.model.Interaction
import com.project.vortex.callsagent.domain.model.Note
import com.project.vortex.callsagent.domain.repository.ClientRepository
import com.project.vortex.callsagent.domain.repository.FollowUpRepository
import com.project.vortex.callsagent.domain.repository.InteractionRepository
import com.project.vortex.callsagent.domain.repository.NoteRepository
import com.project.vortex.callsagent.presentation.autocall.AutoCallNavTarget
import com.project.vortex.callsagent.presentation.autocall.AutoCallOrchestrator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject

data class PostCallUiState(
    val isLoading: Boolean = true,
    val client: Client? = null,
    val interaction: Interaction? = null,
    val selectedOutcome: CallOutcome? = null,
    val noteText: String = "",
    val followUpDate: LocalDate? = null,
    val followUpTime: LocalTime? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    /**
     * True when the screen was opened via Phase 7.5 recovery (the
     * call ended more than ~5 min ago without the agent saving). UI
     * shows a "Recuperando llamada anterior" banner so the agent
     * understands why they landed here on app open.
     */
    val isRecovering: Boolean = false,

    /**
     * Subset of [CallOutcome] values the screen will render as
     * buttons. When empty, all five outcomes are shown — that's the
     * fallback for orphan recovery where we don't know what happened
     * during the call. Populated by the SIP engine via the navigation
     * route (see `EndedCall.allowedOutcomes`).
     */
    val allowedOutcomes: List<CallOutcome> = emptyList(),

    /**
     * Optional Spanish phrase shown under the "Call outcome" header
     * explaining why options were filtered (e.g. "Línea ocupada.").
     * Null on the orphan path or when the call answered.
     */
    val reasonLabel: String? = null,

    /**
     * The client's next FUTURE pending follow-up at screen-open time, when
     * one exists. Pre-fills the follow-up form so a re-confirmation
     * ("Continúa interesado" / "Continúa citado") defaults to keeping the
     * schedule that is already in place — the agent only touches the picker
     * to reschedule. Also feeds [FollowUpCadencePolicy] at save time to
     * decide keep-vs-supersede.
     */
    val existingFollowUp: FollowUp? = null,

    /** Working hours set by the admin; bound the follow-up picker. */
    val businessCalendar: BusinessCalendar = BusinessCalendar.UNRESTRICTED,

    /**
     * Follow-up this call was answering (EXPIRED or due today), read on
     * open. Non-null makes it a "follow-up call": the WhatsApp offer
     * applies (decision B3).
     */
    val dueFollowUpMobileSyncId: String? = null,

    /** WhatsApp text with the client and agent already filled in. */
    val whatsAppDraft: String = "",
) {
    /** Follow-up call that went unanswered: offer the preset WhatsApp. */
    val canOfferWhatsApp: Boolean
        get() = dueFollowUpMobileSyncId != null &&
            (selectedOutcome == CallOutcome.NO_ANSWER || selectedOutcome == CallOutcome.BUSY)

    /**
     * Why the chosen moment is outside the business calendar. Keeping the
     * pre-filled schedule untouched is never rejected: it was valid when it
     * was set and the agent is only re-confirming it.
     */
    val followUpRejection: ScheduleRejection?
        get() {
            if (selectedOutcome?.schedulesFollowUp != true) return null
            val date = followUpDate ?: return null
            if (isKeepingExistingSchedule()) return null
            return BusinessHoursPolicy.rejection(businessCalendar, date, followUpTime)
        }

    private fun isKeepingExistingSchedule(): Boolean {
        val existing = existingFollowUp?.scheduledAt?.atZone(BusinessConfig.BUSINESS_TIMEZONE) ?: return false
        return existing.toLocalDate() == followUpDate && existing.toLocalTime() == followUpTime
    }

    val showFollowUpForm: Boolean
        get() = selectedOutcome?.schedulesFollowUp == true

    /**
     * Outcomes actually rendered as chips: the SIP-derived [allowedOutcomes]
     * (or the full set as a fallback), further narrowed by the client's
     * current funnel position via [OutcomeVisibilityPolicy]. Both outcome
     * selectors read THIS — never [allowedOutcomes] directly — so the
     * contextual filter can't drift between them.
     */
    val visibleOutcomes: List<CallOutcome>
        get() = OutcomeVisibilityPolicy.contextualAllowedOutcomes(
            allowed = allowedOutcomes.takeIf { it.isNotEmpty() }
                ?: CallOutcome.values().filterNot { it == CallOutcome.NO_SELECTED },
            status = client?.status,
        )

    val canSave: Boolean
        get() {
            if (isSaving || isLoading) return false
            // NO_SELECTED is the placeholder for an unclassified answered
            // call — it must never count as a real choice, so saving stays
            // disabled until the agent picks an actual outcome.
            if (selectedOutcome == null || selectedOutcome == CallOutcome.NO_SELECTED) return false
            return if (selectedOutcome.schedulesFollowUp) {
                followUpDate != null &&
                    followUpTime != null &&
                    isFollowUpInFuture() &&
                    followUpRejection == null
            } else true
        }

    val followUpDateTimeError: String?
        get() = if (selectedOutcome?.schedulesFollowUp == true &&
            followUpDate != null &&
            followUpTime != null &&
            !isFollowUpInFuture()
        ) {
            "Follow-up must be in the future."
        } else null

    private fun isFollowUpInFuture(): Boolean {
        val date = followUpDate ?: return false
        val time = followUpTime ?: return false
        // Business clock — see BusinessConfig. The picker captures a
        // wall-clock moment ("2 pm tomorrow"); we MUST interpret that
        // against Panama time, not the agent's device, so the future
        // check matches what the backend will store.
        val instant = date.atTime(time).atZone(BusinessConfig.BUSINESS_TIMEZONE).toInstant()
        return instant.isAfter(Instant.now())
    }
}

sealed interface PostCallEvent {
    /** Default save (no auto-call session) — caller pops back to Home. */
    data object Saved : PostCallEvent

    /** Auto-call session active and queue still has more clients. */
    data class SavedNextInSession(val clientId: String) : PostCallEvent

    /** Auto-call session active and queue exhausted. */
    data object SavedSessionComplete : PostCallEvent
}

@HiltViewModel
class PostCallViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val clientRepository: ClientRepository,
    private val interactionRepository: InteractionRepository,
    private val noteRepository: NoteRepository,
    private val followUpRepository: FollowUpRepository,
    private val syncScheduler: SyncScheduler,
    private val autoCallOrchestrator: AutoCallOrchestrator,
    private val agentSettingsRepository: AgentSettingsRepository,
    private val outboundMessageRepository: OutboundMessageRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    val autoCallSession = autoCallOrchestrator.session

    private val clientId: String = checkNotNull(savedStateHandle["clientId"])
    private val interactionId: String = checkNotNull(savedStateHandle["interactionId"])

    private val prefilledOutcome: CallOutcome? =
        savedStateHandle.get<String>("prefilledOutcome")?.let {
            runCatching { CallOutcome.valueOf(it) }.getOrNull()
        }

    /**
     * Comma-separated list of CallOutcome names from the nav route
     * (e.g. "NO_ANSWER,BUSY"). Empty / null → fallback to all seven.
     */
    private val allowedOutcomes: List<CallOutcome> =
        savedStateHandle.get<String>("allowedOutcomes")
            ?.split(',')
            ?.mapNotNull { runCatching { CallOutcome.valueOf(it.trim()) }.getOrNull() }
            ?: emptyList()

    private val reasonLabel: String? =
        savedStateHandle.get<String>("reasonLabel")?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow(
        PostCallUiState(
            allowedOutcomes = allowedOutcomes,
            reasonLabel = reasonLabel,
        ),
    )
    val uiState: StateFlow<PostCallUiState> = _uiState.asStateFlow()

    private val _events = Channel<PostCallEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        load()
    }

    fun selectOutcome(outcome: CallOutcome) {
        // Guard: NO_SELECTED is a placeholder, not a pickable disposition.
        if (outcome == CallOutcome.NO_SELECTED) return
        _uiState.update { it.copy(selectedOutcome = outcome) }
    }

    fun onNoteChange(text: String) = _uiState.update { it.copy(noteText = text) }

    fun onFollowUpDateChange(date: LocalDate) =
        _uiState.update { it.copy(followUpDate = date) }

    fun onFollowUpTimeChange(time: LocalTime) =
        _uiState.update { it.copy(followUpTime = time) }

    fun onWhatsAppDraftChange(text: String) = _uiState.update { it.copy(whatsAppDraft = text) }

    /** The agent opened WhatsApp: record it for the admin (decision B2). */
    fun onWhatsAppOpened() {
        val state = _uiState.value
        viewModelScope.launch {
            runCatching {
                outboundMessageRepository.recordWhatsAppOpened(
                    clientId = clientId,
                    templateKey = AgentSettings.TEMPLATE_FOLLOW_UP_NO_ANSWER,
                    followUpMobileSyncId = state.dueFollowUpMobileSyncId,
                )
            }
        }
    }

    fun save() {
        val state = _uiState.value
        if (!state.canSave) return
        val outcome = state.selectedOutcome ?: return
        val interaction = state.interaction ?: return
        // Business clock everywhere — agent in Caracas picking "2 pm"
        // means "2 pm Panama" (the client's wall-clock). See BusinessConfig.
        val zone = BusinessConfig.BUSINESS_TIMEZONE

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }

            runCatching {
                // 1. Update the interaction with the final outcome.
                interactionRepository.save(
                    interaction.copy(
                        outcome = outcome,
                        syncStatus = SyncStatus.PENDING,
                    ),
                )
                // Mark this interaction as confirmed by the agent — the
                // orphan-recovery flow on next app start will skip it.
                interactionRepository.markConfirmed(interaction.mobileSyncId)

                // 2. Refine the local client row with the FINAL outcome
                //    the agent confirmed. The first optimistic write
                //    (callAttempts++, lastCalledAt, placeholder status)
                //    already happened in CallController.persistInteraction
                //    at call-end. This step only updates `lastOutcome`
                //    and `status` to reflect the agent's confirmed
                //    decision — `callAttempts` and `lastCalledAt` are
                //    intentionally NOT touched (one call = one attempt).
                clientRepository.refineInteractionOutcome(
                    clientId = clientId,
                    outcome = outcome,
                )

                // 3. Persist a POST_CALL note if the agent typed anything.
                if (state.noteText.isNotBlank()) {
                    val note = Note(
                        mobileSyncId = UUID.randomUUID().toString(),
                        clientId = clientId,
                        interactionMobileSyncId = interaction.mobileSyncId,
                        content = state.noteText.trim(),
                        type = NoteType.POST_CALL,
                        deviceCreatedAt = Instant.now(),
                        syncStatus = SyncStatus.PENDING,
                    )
                    noteRepository.save(note)
                    clientRepository.updateLastNoteLocally(clientId, state.noteText.trim())
                }

                // 4. Auto-close any past-due follow-ups for this client.
                //    Policy (see FollowUpRepository.markPendingForClientCompleted):
                //    a call that just happened satisfies the "llamar a este
                //    cliente" obligation of every PENDING follow-up whose
                //    scheduledAt is already past. Future-dated follow-ups
                //    are preserved (they refer to a different intent).
                //
                //    Runs INSIDE the runCatching block so a DB failure here
                //    aborts the save and the user can retry — leaving an
                //    "Interaction saved but follow-up still PENDING" half-
                //    state would silently re-surface this client on tomorrow's
                //    agenda, exactly the bug we're closing.
                //
                //    The closed rows get completionSyncStatus = PENDING via
                //    the DAO update, so the next sync push propagates the
                //    closure to the backend automatically.
                //
                //    MUST run BEFORE step 5: past-due rows have to earn their
                //    COMPLETED (+ completion push) before the reschedule sweep
                //    below cancels whatever is still active.
                followUpRepository.markPendingForClientCompleted(
                    clientId = clientId,
                    asOf = Instant.now(),
                )

                // 5. Follow-up cadence for INTERESTED / SCHEDULED — first
                //    time AND re-confirmations ("Continúa interesado" /
                //    "Continúa citado"). FollowUpCadencePolicy decides:
                //    - KEEP: pure re-confirmation with the pre-filled
                //      schedule untouched → the existing PENDING row already
                //      IS the next contact; nothing to write or push.
                //    - SUPERSEDE: everything else → cancel the surviving
                //      future row locally (mirror of the backend's "latest
                //      schedule wins" in FollowUpsService.create — no cancel
                //      push exists) and insert the fresh follow-up.
                if (outcome.schedulesFollowUp) {
                    val date = state.followUpDate ?: error("date required")
                    val time = state.followUpTime ?: error("time required")
                    val scheduledAt = date.atTime(time).atZone(zone).toInstant()
                    val keepExisting = FollowUpCadencePolicy.shouldKeepExistingFollowUp(
                        outcome = outcome,
                        clientStatus = state.client?.status,
                        existingScheduledAt = state.existingFollowUp?.scheduledAt,
                        newScheduledAt = scheduledAt,
                    )
                    if (!keepExisting) {
                        followUpRepository.cancelActiveForClientLocally(clientId)
                        // The optional Note above already covers the "agent
                        // wants to write context" case — follow-up reason was
                        // redundant. We send an empty string so the existing
                        // backend contract (reason: string, non-optional)
                        // keeps working without a deploy.
                        val followUp = FollowUp(
                            mobileSyncId = UUID.randomUUID().toString(),
                            clientId = clientId,
                            clientName = state.client?.name,
                            clientPhone = state.client?.phone,
                            interactionMobileSyncId = interaction.mobileSyncId,
                            scheduledAt = scheduledAt,
                            reason = "",
                            status = FollowUpStatus.PENDING,
                            completedAt = null,
                            deviceCreatedAt = Instant.now(),
                            syncStatus = SyncStatus.PENDING,
                            completionSyncStatus = SyncStatus.SYNCED,
                        )
                        followUpRepository.save(followUp)
                    }
                }
            }
                .onSuccess {
                    syncScheduler.triggerImmediateSync()
                    // Hand off to the orchestrator if a session is active —
                    // it advances the cursor and tells us where to go next.
                    // Pass `clientId` so the orchestrator advances from
                    // THIS client's actual position in the queue, not
                    // from the stale `currentIndex` cursor (which would
                    // be wrong if the agent had deviated to a different
                    // queue position before calling).
                    val target = autoCallOrchestrator.onPostCallSaved(
                        completedClientId = clientId,
                        outcome = outcome,
                    )
                    val event = when (target) {
                        is AutoCallNavTarget.NextClient ->
                            PostCallEvent.SavedNextInSession(target.clientId)
                        AutoCallNavTarget.SessionSummary ->
                            PostCallEvent.SavedSessionComplete
                        null -> PostCallEvent.Saved
                    }
                    _events.send(event)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = err.message ?: "Could not save",
                        )
                    }
                }
        }
    }

    fun exitAutoCall() {
        autoCallOrchestrator.exit()
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            // Capture results separately so failures expose WHICH lookup
            // broke. Previously we collapsed both into a single nullable,
            // which produced an opaque "Couldn't load call details"
            // message — useless for diagnosis. With separate captures we
            // can surface "interaction not found" vs "client not found"
            // vs a thrown exception with its message.
            val interactionResult = runCatching {
                interactionRepository.findById(interactionId)
            }
            val clientResult = runCatching {
                clientRepository.findById(clientId)
            }

            val interaction = interactionResult.getOrNull()
            val client = clientResult.getOrNull()

            if (interaction == null || client == null) {
                val cause = when {
                    interactionResult.isFailure ->
                        "Interaction lookup failed: " +
                            (interactionResult.exceptionOrNull()?.message ?: "unknown")
                    clientResult.isFailure ->
                        "Client lookup failed: " +
                            (clientResult.exceptionOrNull()?.message ?: "unknown")
                    interaction == null && client == null ->
                        "Neither interaction nor client found for this call. " +
                            "Probable cause: the interaction wasn't persisted " +
                            "(check CallController logs around `persistInteraction`)."
                    interaction == null ->
                        "Interaction $interactionId not found in local DB. " +
                            "The call ended but the row never got saved — " +
                            "see CallController.persistInteraction error logs."
                    else ->
                        "Client $clientId not found in local DB. " +
                            "The client may have been removed from the queue " +
                            "after the call started."
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Couldn't load call details — $cause",
                    )
                }
                return@launch
            }

            // If the call ended more than 5 minutes ago and we're
            // landing on Post-Call, treat it as a recovery flow.
            val ageMinutes = java.time.Duration
                .between(interaction.callEndedAt, Instant.now())
                .toMinutes()
            val isRecovering = ageMinutes >= RECOVERY_AGE_MINUTES

            // On the orphan-recovery path the navigation route does not
            // carry the SIP-engine insight. Reconstruct it from the
            // `disconnectCause` we persisted on the row so the screen
            // filters outcomes the same way as the fresh-call path.
            val recoveredInsight = if (allowedOutcomes.isEmpty() && reasonLabel == null) {
                CallEndingInsight.fromPersistedCause(interaction.disconnectCause)
            } else null

            // Client's next FUTURE pending follow-up (the one the auto-close
            // in save() deliberately preserves). Pre-fills the follow-up form
            // so a re-confirmation defaults to keeping the schedule already
            // in place; FollowUpCadencePolicy compares against it at save
            // time. Past-due rows never pre-fill — they are satisfied by
            // this very call and auto-closed on save.
            val existingFollowUp = runCatching {
                followUpRepository
                    .observeNextPendingForClient(clientId, Instant.now())
                    .first()
            }.getOrNull()
            val prefill = existingFollowUp
                ?.scheduledAt
                ?.atZone(BusinessConfig.BUSINESS_TIMEZONE)

            // Settings and the due follow-up are best-effort: without them the
            // screen still saves, only without hours/WhatsApp help.
            val settings = runCatching { agentSettingsRepository.settings.first() }
                .getOrDefault(AgentSettings.DEFAULT)
            val endOfToday = LocalDate.now(BusinessConfig.BUSINESS_TIMEZONE).plusDays(1)
                .atStartOfDay(BusinessConfig.BUSINESS_TIMEZONE).toInstant()
            val dueFollowUp = runCatching { followUpRepository.findDueForClient(clientId, endOfToday) }
                .getOrNull()
            val agentName = runCatching { authRepository.agentNameFlow().first() }.getOrNull()
            val template = settings.messageTemplates[AgentSettings.TEMPLATE_FOLLOW_UP_NO_ANSWER]
                ?: WhatsAppMessage.DEFAULT_FOLLOW_UP_NO_ANSWER

            _uiState.update {
                it.copy(
                    isLoading = false,
                    client = client,
                    interaction = interaction,
                    existingFollowUp = existingFollowUp,
                    businessCalendar = settings.businessCalendar,
                    dueFollowUpMobileSyncId = dueFollowUp?.mobileSyncId,
                    whatsAppDraft = WhatsAppMessage.fill(
                        template = template,
                        clientName = client.name,
                        agentName = WhatsAppMessage.displayAgentName(agentName),
                    ),
                    followUpDate = prefill?.toLocalDate(),
                    followUpTime = prefill?.toLocalTime(),
                    // Prefilled outcome wins over the placeholder stored in the
                    // interaction itself, which in turn wins over a recovered
                    // insight. NO_SELECTED is stripped so an unclassified
                    // answered call lands with NO button pre-selected — the
                    // agent is forced to choose a real outcome.
                    selectedOutcome = (prefilledOutcome
                        ?: recoveredInsight?.suggestedOutcome
                        ?: interaction.outcome)
                        ?.takeIf { it != CallOutcome.NO_SELECTED },
                    isRecovering = isRecovering,
                    allowedOutcomes = it.allowedOutcomes
                        .takeIf { existing -> existing.isNotEmpty() }
                        ?: recoveredInsight?.allowedOutcomes.orEmpty(),
                    reasonLabel = it.reasonLabel ?: recoveredInsight?.reasonLabel,
                )
            }

            // Drop a pre-selected outcome the contextual filter now hides
            // (e.g. recovery suggested INTERESTED but the client already
            // advanced to CITED). Avoids a phantom selection with no chip.
            _uiState.update { s ->
                s.copy(selectedOutcome = s.selectedOutcome?.takeIf { it in s.visibleOutcomes })
            }
        }
    }

    private companion object {
        const val RECOVERY_AGE_MINUTES = 5L
    }
}
