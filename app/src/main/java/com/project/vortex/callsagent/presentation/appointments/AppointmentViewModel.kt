package com.project.vortex.callsagent.presentation.appointments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.project.vortex.callsagent.common.enums.ClientStatus
import com.project.vortex.callsagent.data.sync.ConnectivityObserver
import com.project.vortex.callsagent.domain.error.AppointmentError
import com.project.vortex.callsagent.domain.model.AgentSettings
import com.project.vortex.callsagent.domain.model.Appointment
import com.project.vortex.callsagent.domain.model.AppointmentRequest
import com.project.vortex.callsagent.domain.model.BusinessCalendar
import com.project.vortex.callsagent.domain.model.CatalogBank
import com.project.vortex.callsagent.domain.model.Client
import com.project.vortex.callsagent.domain.repository.AgentSettingsRepository
import com.project.vortex.callsagent.domain.repository.AppointmentRepository
import com.project.vortex.callsagent.domain.repository.BankCatalogRepository
import com.project.vortex.callsagent.domain.repository.ClientRepository
import com.project.vortex.callsagent.domain.repository.OutboundMessageRepository
import com.project.vortex.callsagent.domain.result.OperationResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which WhatsApp text the agent sends. */
enum class AppointmentMessageKind(val templateKey: String) {
    CONFIRMATION(AgentSettings.TEMPLATE_APPOINTMENT_CONFIRMATION),
    REMINDER(AgentSettings.TEMPLATE_APPOINTMENT_REMINDER),
    REPORT(AgentSettings.TEMPLATE_APPOINTMENT_REPORT),
}

/** A prepared WhatsApp chat for the screen to open (it owns the Context). */
data class WhatsAppDraft(val phone: String, val text: String, val kind: AppointmentMessageKind)

/** Dialogs and sheets of the appointment block; one at a time. */
enum class AppointmentDialog { SCHEDULE, LOCATION, CANCEL, SIGNED }

/** What the appointment block of one client shows. */
data class AppointmentUiState(
    val client: Client? = null,
    val appointment: Appointment? = null,
    val banks: List<CatalogBank> = emptyList(),
    val calendar: BusinessCalendar = BusinessCalendar.UNRESTRICTED,
    val reportWhatsApp: String? = null,
    val isOnline: Boolean = true,
) {
    /** The block shows for clients that can have an appointment (Interesado or Citado). */
    val applies: Boolean
        get() = client?.status == ClientStatus.INTERESTED || client?.status == ClientStatus.CITED

    /** Citado from a 1.2.0 tablet, or from a call outcome, without an appointment yet (D6). */
    val citedWithoutAppointment: Boolean
        get() = client?.status == ClientStatus.CITED && appointment?.status?.isActive != true
}

/** Transient state of an action in flight or just finished. */
data class AppointmentActionState(
    val dialog: AppointmentDialog? = null,
    val busy: Boolean = false,
    val error: AppointmentError? = null,
    /** Set right after scheduling: offers the report to the admin. */
    val justScheduled: Boolean = false,
)

/**
 * The appointment block of a client (Fase 2, punto 3): reads the current
 * appointment from Room and runs every action online (D1). Times are Panama.
 */
@HiltViewModel(assistedFactory = AppointmentViewModel.Factory::class)
class AppointmentViewModel @AssistedInject constructor(
    @Assisted private val clientId: String,
    private val appointments: AppointmentRepository,
    clients: ClientRepository,
    private val bankCatalog: BankCatalogRepository,
    agentSettings: AgentSettingsRepository,
    connectivity: ConnectivityObserver,
    private val outboundMessages: OutboundMessageRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(clientId: String): AppointmentViewModel
    }

    val state: StateFlow<AppointmentUiState> = combine(
        clients.observeClient(clientId),
        appointments.observeForClient(clientId),
        bankCatalog.catalog,
        agentSettings.settings,
        connectivity.isOnline,
    ) { client, appointment, catalog, settings, online ->
        AppointmentUiState(
            client = client,
            appointment = appointment,
            banks = catalog?.banks.orEmpty(),
            calendar = settings.businessCalendar,
            reportWhatsApp = settings.appointmentReportWhatsApp,
            isOnline = online,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppointmentUiState())

    private val _action = MutableStateFlow(AppointmentActionState())
    val action: StateFlow<AppointmentActionState> = _action

    private val _whatsApp = Channel<WhatsAppDraft>(Channel.BUFFERED)
    val whatsApp: Flow<WhatsAppDraft> = _whatsApp.receiveAsFlow()

    /** Ignored while an action runs: its result belongs to the dialog that started it. */
    fun open(dialog: AppointmentDialog) = _action.update { if (it.busy) it else AppointmentActionState(dialog = dialog) }

    /** Ignored while an action runs, so it cannot be started twice. */
    fun dismiss() = _action.update { if (it.busy) it else AppointmentActionState() }

    fun schedule(request: AppointmentRequest) = run {
        when (val result = appointments.schedule(clientId, request)) {
            is OperationResult.Success -> {
                _action.value = AppointmentActionState(justScheduled = true)
                null
            }
            is OperationResult.Failure -> result.error.also { error ->
                if (error.meansCatalogIsStale()) bankCatalog.refresh()
            }
        }
    }

    fun updateLocationNote(note: String) = run { appointment ->
        appointment ?: return@run AppointmentError.NotFound
        appointments.updateLocationNote(appointment, note).errorOrClose()
    }

    fun cancel() = run { appointment ->
        appointment ?: return@run AppointmentError.NotFound
        appointments.cancel(appointment).errorOrClose()
    }

    fun markSigned() = run { appointment ->
        appointment ?: return@run AppointmentError.NotFound
        appointments.markSigned(appointment).errorOrClose()
    }

    /** Builds the text on the server and hands the chat to the screen. */
    fun send(kind: AppointmentMessageKind) = run { appointment ->
        appointment ?: return@run AppointmentError.NotFound
        when (val result = appointments.messages(appointment.id)) {
            is OperationResult.Failure -> result.error
            is OperationResult.Success -> {
                val messages = result.value
                val phone = when (kind) {
                    AppointmentMessageKind.REPORT -> messages.reportWhatsApp ?: state.value.reportWhatsApp
                    else -> state.value.client?.phone
                }?.takeIf { it.isNotBlank() } ?: return@run AppointmentError.NoPhone
                val text = when (kind) {
                    AppointmentMessageKind.CONFIRMATION -> messages.confirmation
                    AppointmentMessageKind.REMINDER -> messages.reminder
                    AppointmentMessageKind.REPORT -> messages.report
                }
                _whatsApp.send(WhatsAppDraft(phone, text, kind))
                _action.update { it.copy(justScheduled = false) }
                null
            }
        }
    }

    /** The agent opened WhatsApp: recorded like every other opening (decision B2). */
    fun onWhatsAppOpened(kind: AppointmentMessageKind) {
        viewModelScope.launch {
            runCatching { outboundMessages.recordWhatsAppOpened(clientId, kind.templateKey, null) }
        }
    }

    private fun OperationResult<*, AppointmentError>.errorOrClose(): AppointmentError? = when (this) {
        is OperationResult.Success -> {
            _action.value = AppointmentActionState()
            null
        }
        is OperationResult.Failure -> error
    }

    /**
     * One action at a time; offline is refused before any request (D1). The
     * block returns its error, or `null` after setting its own success state.
     */
    private fun run(block: suspend (Appointment?) -> AppointmentError?) {
        if (_action.value.busy) return
        if (!state.value.isOnline) {
            // Same rule as a failure: a dialog closes so the block shows the
            // error; the schedule sheet stays open with the agent's input.
            _action.update { current ->
                val keepDialog = current.dialog == AppointmentDialog.SCHEDULE
                current.copy(error = AppointmentError.Network, dialog = current.dialog.takeIf { keepDialog })
            }
            return
        }
        viewModelScope.launch {
            _action.update { it.copy(busy = true, error = null) }
            val error = block(state.value.appointment)
            // A failed dialog action closes its dialog so the block shows the
            // error; the schedule sheet stays open with the agent's input.
            _action.update { current ->
                val keepDialog = error == null || current.dialog == AppointmentDialog.SCHEDULE
                current.copy(busy = false, error = error, dialog = current.dialog.takeIf { keepDialog })
            }
        }
    }
}

/** The cached bank catalog offered a bank, branch or place the server no longer allows. */
private fun AppointmentError.meansCatalogIsStale(): Boolean =
    this == AppointmentError.BankUnavailable ||
        (this is AppointmentError.Rejected && reason in CATALOG_REASONS)

private val CATALOG_REASONS = setOf("BANK_INACTIVE", "BRANCH_INACTIVE", "PLACE_NOT_ALLOWED")
