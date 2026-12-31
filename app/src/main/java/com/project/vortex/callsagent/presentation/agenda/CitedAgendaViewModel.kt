package com.project.vortex.callsagent.presentation.agenda

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.project.vortex.callsagent.common.enums.ClientStatus
import com.project.vortex.callsagent.domain.model.Appointment
import com.project.vortex.callsagent.domain.model.AppointmentStatus
import com.project.vortex.callsagent.domain.model.Client
import com.project.vortex.callsagent.domain.model.SigningStatus
import com.project.vortex.callsagent.domain.repository.AppointmentRepository
import com.project.vortex.callsagent.domain.repository.ClientRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** One Citado of the agenda, with its current appointment when it has one. */
data class CitedEntry(val client: Client, val appointment: Appointment?)

/** "Citados" view of the Agenda tab (design §3.2). */
@HiltViewModel
class CitedAgendaViewModel @Inject constructor(
    clientRepository: ClientRepository,
    appointmentRepository: AppointmentRepository,
) : ViewModel() {

    val cited: StateFlow<List<CitedEntry>> = combine(
        clientRepository.observeAssigned(ClientStatus.CITED),
        appointmentRepository.observeAll(),
    ) { clients, appointments -> buildCitedAgenda(clients, appointments) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

/**
 * Citados in agenda order: dated appointments by day and time, then the ones
 * the bank still coordinates, then declined ones and Citados without an
 * appointment (to complete). A client marked as signed leaves the agenda
 * (RF-09 rule 2). Pure, for tests.
 */
fun buildCitedAgenda(clients: List<Client>, appointments: Map<String, Appointment>): List<CitedEntry> =
    clients
        .map { CitedEntry(it, appointments[it.id]) }
        .filter { it.appointment?.signingStatus?.let { s -> s == SigningStatus.NOT_SIGNED } ?: true }
        .sortedWith(
            compareBy<CitedEntry> { entry ->
                val a = entry.appointment
                when {
                    a == null || a.status == AppointmentStatus.DECLINED -> 2
                    a.date == null -> 1
                    else -> 0
                }
            }
                // A declined day is not a pending visit: that group goes by name.
                .thenBy { it.appointment?.takeIf { a -> a.status != AppointmentStatus.DECLINED }?.date }
                .thenBy { it.appointment?.takeIf { a -> a.status != AppointmentStatus.DECLINED }?.time }
                .thenBy { it.client.name },
        )
