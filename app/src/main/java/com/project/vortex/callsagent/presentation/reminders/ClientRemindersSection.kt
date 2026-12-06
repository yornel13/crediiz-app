package com.project.vortex.callsagent.presentation.reminders

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.common.enums.ReminderStatus

/**
 * Reminders of one client inside the client detail (PreCall): the pending
 * ones plus a "new" button. Closed ones stay out to keep the block short.
 */
@Composable
fun ClientRemindersSection(
    client: ReminderClientRef,
    /**
     * Owned by the screen, outside any lazy list, and rendered there with
     * [ReminderEditorController.Dialogs]: an open sheet must survive this
     * block scrolling out of composition.
     */
    controller: ReminderEditorController,
    viewModel: RemindersViewModel,
    modifier: Modifier = Modifier,
) {
    val flow = remember(client.id) { viewModel.forClient(client.id) }
    val reminders by flow.collectAsState(initial = emptyList())
    val now by viewModel.now.collectAsState()
    val pending = reminders.filter { it.status == ReminderStatus.PENDING }
    val actions = controller.actions(onOpenClient = null)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.reminders_client_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { controller.create(client) }) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                Text(stringResource(R.string.reminders_new_short))
            }
        }
        if (pending.isEmpty()) {
            Text(
                text = stringResource(R.string.reminders_client_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            pending.forEach { reminder ->
                ReminderRow(reminder = reminder, actions = actions, showDate = true, now = now)
            }
        }
    }
}
