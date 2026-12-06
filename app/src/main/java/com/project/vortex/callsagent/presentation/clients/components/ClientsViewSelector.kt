package com.project.vortex.callsagent.presentation.clients.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.project.vortex.callsagent.presentation.clients.ClientsViewKind
import com.project.vortex.callsagent.ui.components.ViewPillOption
import com.project.vortex.callsagent.ui.components.ViewPillSelector

/** Pill selector for the Clients sub-views (Pendientes | Recientes). */
@Composable
fun ClientsViewSelector(
    selected: ClientsViewKind,
    pendingCount: Int,
    recentCount: Int,
    onSelected: (ClientsViewKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    ViewPillSelector(
        options = ClientsViewKind.entries.map { kind ->
            ViewPillOption(
                value = kind,
                label = stringResource(kind.labelRes),
                count = when (kind) {
                    ClientsViewKind.PENDIENTES -> pendingCount
                    ClientsViewKind.RECIENTES -> recentCount
                },
            )
        },
        selected = selected,
        onSelected = onSelected,
        modifier = modifier,
    )
}
