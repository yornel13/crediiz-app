package com.project.vortex.callsagent.presentation.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.domain.model.Reminder
import java.time.Instant

/**
 * "Recordatorios" list of the Agenda: pending reminders grouped as overdue,
 * today and upcoming. Done/cancelled ones live in the calendar day view.
 */
@Composable
fun RemindersListPane(
    sections: Map<ReminderSection, List<Reminder>>,
    now: Instant,
    actions: ReminderRowActions,
    onCreate: () -> Unit,
    scrollToTopTick: Int,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > 0) listState.animateScrollToItem(0)
    }
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            FilledTonalButton(onClick = onCreate) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text(stringResource(R.string.reminders_new))
            }
        }
        if (sections.isEmpty()) {
            RemindersEmpty(text = stringResource(R.string.reminders_empty))
            return@Column
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            sections.forEach { (section, reminders) ->
                // Headers keep the default (index) key on purpose: LazyColumn
                // anchors the first visible item by key, so a stable header
                // key would leave a section that appears above it (a new
                // "Today"/"Overdue") scrolled out of view while the user is at
                // the top. Reminder rows keep stable keys.
                item {
                    Text(
                        text = "${stringResource(section.titleRes())} · ${reminders.size}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (section == ReminderSection.OVERDUE) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(reminders, key = { it.mobileSyncId }) { reminder ->
                    ReminderRow(
                        reminder = reminder,
                        actions = actions,
                        showDate = section != ReminderSection.TODAY,
                        now = now,
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                }
            }
            item("bottom_spacer") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
internal fun RemindersEmpty(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.NotificationsNone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

private fun ReminderSection.titleRes(): Int = when (this) {
    ReminderSection.OVERDUE -> R.string.reminders_section_overdue
    ReminderSection.TODAY -> R.string.reminders_section_today
    ReminderSection.UPCOMING -> R.string.reminders_section_upcoming
}
