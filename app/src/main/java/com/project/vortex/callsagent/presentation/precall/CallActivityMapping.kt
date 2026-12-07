package com.project.vortex.callsagent.presentation.precall

import com.project.vortex.callsagent.domain.model.ActivityEvent
import com.project.vortex.callsagent.domain.model.Interaction

/**
 * Timeline event for a stored call, as seen by [currentAgentId]: carries the
 * author and whether it belongs to another agent (history inherited through
 * a client transfer), which decides the author label.
 */
internal fun Interaction.toCallEvent(currentAgentId: String?): ActivityEvent.Call = ActivityEvent.Call(
    occurredAt = callStartedAt,
    agentId = agentId,
    durationSeconds = durationSeconds,
    outcome = outcome,
    authorName = agentName,
    byOtherAgent = ActivityEvent.Call.isByOtherAgent(agentId, currentAgentId),
)
