package com.project.vortex.callsagent.presentation.reminders

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.domain.model.Reminder
import com.project.vortex.callsagent.presentation.common.WindowSize
import java.time.LocalDate

/**
 * Agenda → "Recordatorios". Compact: the list. Wide: list and calendar side
 * by side. Owns the editor sheet and the cancel confirmation.
 */
@Composable
fun RemindersScreen(
    onClientSelected: (String) -> Unit,
    scrollToTopTick: Int,
    modifier: Modifier = Modifier,
    viewModel: RemindersViewModel = hiltViewModel(),
) {
    val sections by viewModel.sections.collectAsState()
    val now by viewModel.now.collectAsState()
    val all by viewModel.all.collectAsState()
    val controller = rememberReminderEditorController(viewModel)
    val actions = controller.actions(onOpenClient = onClientSelected)

    if (WindowSize.isWideWidth) {
        Row(modifier = modifier.fillMaxSize()) {
            RemindersListPane(
                sections = sections,
                now = now,
                actions = actions,
                onCreate = { controller.create(client = null) },
                scrollToTopTick = scrollToTopTick,
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(modifier = Modifier.fillMaxHeight())
            RemindersCalendarPane(
                reminders = all,
                now = now,
                actions = actions,
                onCreateOn = { controller.create(client = null, date = it) },
                modifier = Modifier.weight(1f),
            )
        }
    } else {
        RemindersListPane(
            sections = sections,
            now = now,
            actions = actions,
            onCreate = { controller.create(client = null) },
            scrollToTopTick = scrollToTopTick,
            modifier = modifier,
        )
    }
    controller.Dialogs()
}

/**
 * The editor sheet and cancel dialog state, shared by the Agenda view and
 * the client block so both behave the same.
 */
class ReminderEditorController internal constructor(private val viewModel: RemindersViewModel) {
    private var editorOpen by mutableStateOf(false)
    private var editing by mutableStateOf<Reminder?>(null)
    private var client by mutableStateOf<ReminderClientRef?>(null)
    private var initialDate by mutableStateOf<LocalDate?>(null)
    private var cancelTarget by mutableStateOf<Reminder?>(null)

    fun create(client: ReminderClientRef?, date: LocalDate? = null) {
        this.editing = null
        this.client = client
        this.initialDate = date
        editorOpen = true
    }

    fun edit(reminder: Reminder) {
        editing = reminder
        client = null
        initialDate = null
        editorOpen = true
    }

    fun actions(onOpenClient: ((String) -> Unit)?) = ReminderRowActions(
        onToggleDone = { reminder ->
            if (reminder.status == ReminderStatus.DONE) viewModel.reopen(reminder) else viewModel.markDone(reminder)
        },
        onEdit = ::edit,
        onCancel = { cancelTarget = it },
        onOpenClient = onOpenClient,
    )

    @Composable
    fun Dialogs() {
        if (editorOpen) {
            ReminderEditorSheet(
                editing = editing,
                client = client,
                initialDate = initialDate,
                onDismiss = { editorOpen = false },
                onSave = {
                    viewModel.save(it)
                    editorOpen = false
                },
            )
        }
        cancelTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { cancelTarget = null },
                title = { Text(stringResource(R.string.reminders_cancel_title)) },
                text = { Text(target.note) },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.cancel(target)
                        cancelTarget = null
                    }) { Text(stringResource(R.string.reminders_cancel_confirm)) }
                },
                dismissButton = {
                    TextButton(onClick = { cancelTarget = null }) { Text(stringResource(R.string.reminders_keep)) }
                },
            )
        }
    }
}

@Composable
fun rememberReminderEditorController(viewModel: RemindersViewModel): ReminderEditorController =
    remember(viewModel) { ReminderEditorController(viewModel) }
