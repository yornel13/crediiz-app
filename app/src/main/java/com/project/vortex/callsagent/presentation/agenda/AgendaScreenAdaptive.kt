package com.project.vortex.callsagent.presentation.agenda

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.presentation.reminders.RemindersScreen
import com.project.vortex.callsagent.presentation.reminders.RemindersViewModel
import com.project.vortex.callsagent.ui.components.ViewPillOption
import com.project.vortex.callsagent.ui.components.ViewPillSelector
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.project.vortex.callsagent.presentation.common.ClientDetailPane
import com.project.vortex.callsagent.presentation.common.WindowSize
import kotlinx.coroutines.launch

/**
 * Public Agenda-tab entry point. Mirrors
 * [com.project.vortex.callsagent.presentation.clients.ClientsScreen]:
 * - **Compact**: plain list pane.
 * - **Wide**: list/detail with free-drag divider (anchors only at
 *   extremes). Tapping a follow-up while the divider sits at
 *   list-full flips to detail-full, matching the Gmail behavior.
 */
@Composable
fun AgendaScreen(
    onFollowUpSelected: (String) -> Unit,
    scrollToTopTick: Int = 0,
    /** Bumped by a reminder notification tap: switches to "Recordatorios". */
    showRemindersTick: Int = 0,
    viewModel: AgendaViewModel = hiltViewModel(),
    remindersViewModel: RemindersViewModel = hiltViewModel(),
    citedViewModel: CitedAgendaViewModel = hiltViewModel(),
) {
    var view by rememberSaveable { mutableStateOf(AgendaViewKind.FOLLOW_UPS) }
    // Each tick switches once: re-entering the tab or rotating must keep the
    // view the agent picked afterwards.
    var handledRemindersTick by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(showRemindersTick) {
        if (showRemindersTick > handledRemindersTick) {
            handledRemindersTick = showRemindersTick
            view = AgendaViewKind.REMINDERS
        }
    }
    val agenda by viewModel.agenda.collectAsState()
    val pendingReminders by remindersViewModel.pendingCount.collectAsState()
    val cited by citedViewModel.cited.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        ViewPillSelector(
            options = listOf(
                ViewPillOption(
                    AgendaViewKind.FOLLOW_UPS,
                    stringResource(R.string.agenda_view_follow_ups),
                    agenda.values.sumOf { it.size },
                ),
                ViewPillOption(
                    AgendaViewKind.CITED,
                    stringResource(R.string.agenda_view_cited),
                    cited.size,
                ),
                ViewPillOption(
                    AgendaViewKind.REMINDERS,
                    stringResource(R.string.agenda_view_reminders),
                    pendingReminders,
                ),
            ),
            selected = view,
            onSelected = { view = it },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        when (view) {
            AgendaViewKind.FOLLOW_UPS -> AgendaListDetail(onFollowUpSelected) { onSelect ->
                AgendaListPane(onFollowUpSelected = onSelect, scrollToTopTick = scrollToTopTick, viewModel = viewModel)
            }
            AgendaViewKind.CITED -> AgendaListDetail(onFollowUpSelected) { onSelect ->
                CitedAgendaPane(onClientSelected = onSelect, scrollToTopTick = scrollToTopTick, viewModel = citedViewModel)
            }
            AgendaViewKind.REMINDERS -> RemindersScreen(
                onClientSelected = onFollowUpSelected,
                scrollToTopTick = scrollToTopTick,
                viewModel = remindersViewModel,
            )
        }
    }
}

/** Sub-views of the Agenda tab. */
enum class AgendaViewKind { FOLLOW_UPS, CITED, REMINDERS }

/**
 * A client list of the Agenda tab with the client detail beside it on wide
 * screens. [list] gets the selection callback: full-screen navigation on
 * compact screens, the detail pane on wide ones.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun AgendaListDetail(
    onClientSelected: (String) -> Unit,
    list: @Composable (onSelect: (String) -> Unit) -> Unit,
) {
    if (!WindowSize.isWideWidth) {
        list(onClientSelected)
        return
    }

    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()

    // Three-zone anchor layout: snap-magnetic edges (0%–20% and
    // 80%–100%) plus free-drag center (20%–80% in 5% steps). See
    // ClientsScreenAdaptive for the full rationale.
    val anchors = remember {
        buildList {
            add(PaneExpansionAnchor.Proportion(0f))
            // Free-drag zone: 30%..70% in 5% increments — see
            // ClientsScreenAdaptive for the full rationale.
            for (step in 6..14) {
                add(PaneExpansionAnchor.Proportion(step / 20f))
            }
            add(PaneExpansionAnchor.Proportion(1f))
        }
    }
    val detailFullAnchor = anchors.first()
    val listFullAnchor = anchors.last()
    val paneExpansionState = rememberPaneExpansionState(
        keyProvider = navigator.scaffoldValue,
        anchors = anchors,
    )

    val selectedClientId = navigator.currentDestination?.contentKey

    // Back-arrow visibility — true when divider is at detail-full OR
    // when the scaffold is in single-pane mode (list hidden by
    // adaptive sizing despite passing `isWideWidth`). See
    // ClientsScreenAdaptive for full rationale.
    val isDetailFull = paneExpansionState.currentAnchor == detailFullAnchor
    val listHidden = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] !=
        PaneAdaptedValue.Expanded
    val showBack = isDetailFull || listHidden

    BackHandler(enabled = showBack) {
        scope.launch {
            if (listHidden) {
                navigator.navigateBack()
            } else {
                paneExpansionState.animateTo(listFullAnchor)
            }
        }
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        listPane = {
            AnimatedPane {
                list { clientId ->
                    scope.launch {
                        if (paneExpansionState.currentAnchor == listFullAnchor) {
                            paneExpansionState.animateTo(detailFullAnchor)
                        }
                        navigator.navigateTo(
                            pane = ListDetailPaneScaffoldRole.Detail,
                            contentKey = clientId,
                        )
                    }
                }
            }
        },
        detailPane = {
            AnimatedPane {
                // See ClientsScreenAdaptive for the rationale on each
                // callback's remapping to pane-state actions.
                ClientDetailPane(
                    clientId = selectedClientId,
                    showBackArrow = showBack,
                    onBack = {
                        scope.launch {
                            if (listHidden) {
                                navigator.navigateBack()
                            } else {
                                paneExpansionState.animateTo(listFullAnchor)
                            }
                        }
                    },
                    onSkipToNext = { nextClientId ->
                        scope.launch {
                            navigator.navigateTo(
                                pane = ListDetailPaneScaffoldRole.Detail,
                                contentKey = nextClientId,
                            )
                        }
                    },
                    onSkipToSummary = { /* no-op in pane mode */ },
                    onExitAutoCall = {
                        scope.launch {
                            paneExpansionState.animateTo(listFullAnchor)
                        }
                    },
                )
            }
        },
        paneExpansionState = paneExpansionState,
        paneExpansionDragHandle = { state ->
            val interactionSource = remember { MutableInteractionSource() }
            VerticalDragHandle(
                modifier = Modifier.paneExpansionDraggable(
                    state = state,
                    minTouchTargetSize = 48.dp,
                    interactionSource = interactionSource,
                ),
            )
        },
        modifier = Modifier.fillMaxSize(),
    )
}
