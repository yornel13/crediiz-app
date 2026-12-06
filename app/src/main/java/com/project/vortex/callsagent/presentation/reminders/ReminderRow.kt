package com.project.vortex.callsagent.presentation.reminders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.project.vortex.callsagent.R
import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.common.enums.ReminderStatus
import com.project.vortex.callsagent.domain.model.Reminder
import com.project.vortex.callsagent.ui.theme.PillShape
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What a row can ask for. Null actions are not offered. */
data class ReminderRowActions(
    val onToggleDone: (Reminder) -> Unit,
    val onEdit: (Reminder) -> Unit,
    val onCancel: (Reminder) -> Unit,
    /** Opens the client of a client-tied reminder; null hides the link. */
    val onOpenClient: ((String) -> Unit)? = null,
)

/**
 * One reminder: a done toggle, its time, the note and (when tied to a
 * client the agent still holds) the client. Done and cancelled rows stay
 * readable but muted.
 */
@Composable
fun ReminderRow(
    reminder: Reminder,
    actions: ReminderRowActions,
    showDate: Boolean,
    /** The screen's minute clock, so overdue styling ticks with the sections. */
    now: Instant,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val overdue = reminder.isOverdue(now)
    val closed = reminder.status != ReminderStatus.PENDING
    val clientId = reminder.clientId
    val openClient = actions.onOpenClient?.takeIf { clientId != null && reminder.clientName != null }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .let { if (openClient != null) it.clickable { openClient(clientId!!) } else it }
            .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { actions.onToggleDone(reminder) },
            enabled = reminder.status != ReminderStatus.CANCELLED,
        ) {
            Icon(
                imageVector = if (reminder.status == ReminderStatus.DONE) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                contentDescription = stringResource(
                    if (reminder.status == ReminderStatus.DONE) R.string.reminders_reopen else R.string.reminders_mark_done,
                ),
                tint = if (reminder.status == ReminderStatus.DONE) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = reminder.note,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                textDecoration = if (closed) TextDecoration.LineThrough else null,
                color = if (closed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatWhen(reminder.scheduledAt, showDate),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                reminder.clientName?.let { name ->
                    Text(
                        text = " · $name",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            statusLabel(reminder, overdue)?.let { label ->
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (reminder.status == ReminderStatus.PENDING) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.reminders_more_actions))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.reminders_edit)) },
                        onClick = {
                            menuOpen = false
                            actions.onEdit(reminder)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.reminders_cancel)) },
                        onClick = {
                            menuOpen = false
                            actions.onCancel(reminder)
                        },
                    )
                }
            }
        } else {
            Spacer(Modifier.width(48.dp).widthIn(min = 48.dp))
        }
    }
}

@Composable
private fun statusLabel(reminder: Reminder, overdue: Boolean): String? = when {
    reminder.cancelledByTransfer -> stringResource(R.string.reminders_status_cancelled_transferred)
    reminder.cancelledByRemoval -> stringResource(R.string.reminders_status_cancelled_removed)
    reminder.cancelledByServer -> stringResource(R.string.reminders_status_cancelled_reassigned)
    reminder.status == ReminderStatus.CANCELLED -> stringResource(R.string.reminders_status_cancelled)
    reminder.status == ReminderStatus.DONE -> stringResource(R.string.reminders_status_done)
    overdue -> stringResource(R.string.reminders_status_overdue)
    else -> null
}

private fun formatWhen(at: Instant, showDate: Boolean): String {
    val pattern = if (showDate) "EEE d MMM · h:mm a" else "h:mm a"
    return DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
        .format(at.atZone(BusinessConfig.BUSINESS_TIMEZONE))
}
