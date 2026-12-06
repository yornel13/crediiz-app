package com.project.vortex.callsagent.domain.model

import com.project.vortex.callsagent.common.enums.CallOutcome
import com.project.vortex.callsagent.common.enums.ClientStatus
import com.project.vortex.callsagent.common.enums.NoteType
import com.project.vortex.callsagent.common.enums.RemovalReason
import com.project.vortex.callsagent.common.enums.Role
import com.project.vortex.callsagent.common.enums.StatusChangeSource
import java.time.Instant

/**
 * Unified, read-only event in the per-client activity timeline shown
 * on PreCall. Each variant maps onto an existing domain record
 * (Interaction, Note, FollowUp) and exposes only the fields the
 * timeline UI actually renders.
 *
 * Why a sealed interface and not just pass the underlying records?
 *  - The timeline UI does NOT want to know about persistence concerns
 *    (mobileSyncId, syncStatus, disconnectCause, etc.). Keep the
 *    viewmodel-facing surface clean.
 *  - A single sorted `List<ActivityEvent>` is trivial to render in a
 *    LazyColumn; merging heterogeneous lists in the UI layer would
 *    require N parallel `items()` calls and broken ordering.
 *  - New event types (status changes, dismissals, wrong-number
 *    strikes) drop in here as new variants without disturbing the
 *    timeline composable.
 *
 * `occurredAt` is the canonical sort key — descending (most recent
 * first). The mapper in `ActivityRepository` is responsible for
 * choosing the right timestamp from each underlying record
 * (`callStartedAt`, `deviceCreatedAt`, `scheduledAt`, etc.).
 */
sealed interface ActivityEvent {
    val occurredAt: Instant
    val agentId: String?

    /**
     * Stable identity for the LazyColumn `key`. The server-backed
     * [StatusChanged] uses its canonical row id; local-only variants derive
     * a type-prefixed key from their own fields so the timeline keeps item
     * identity stable when it re-emits (e.g. after reloading the history).
     */
    val stableKey: String

    /** A phone-call attempt — derived from [Interaction]. */
    data class Call(
        override val occurredAt: Instant,
        override val agentId: String?,
        val durationSeconds: Int,
        val outcome: CallOutcome,
        /** Display name of whoever made the call. Null on pre-v16 rows. */
        val authorName: String? = null,
        /**
         * True when the call is known to be from an agent other than the one
         * logged in — e.g. history inherited through a client transfer.
         * See [isByOtherAgent].
         */
        val byOtherAgent: Boolean = false,
    ) : ActivityEvent {
        override val stableKey: String get() = "call:${occurredAt.toEpochMilli()}:${outcome.name}"

        /**
         * Author to show in the timeline meta: only for other agents' calls.
         * The agent's own calls render exactly as before (null = no name).
         * Another agent's call without a name (e.g. a deleted agent) shows
         * [unknownAuthorLabel] instead of passing as the agent's own.
         */
        fun authorLabel(unknownAuthorLabel: String): String? =
            if (byOtherAgent) authorName ?: unknownAuthorLabel else null

        companion object {
            /**
             * A call counts as someone else's only when both ids are known
             * and differ. An unknown author (row written before v16 and not
             * backfilled) or an unknown session is treated as own, so
             * nothing is mislabelled.
             */
            fun isByOtherAgent(callAgentId: String?, currentAgentId: String?): Boolean =
                callAgentId != null && currentAgentId != null && callAgentId != currentAgentId
        }
    }

    /** An agent-authored or system-generated note — derived from [Note]. */
    data class NoteEntry(
        override val occurredAt: Instant,
        override val agentId: String?,
        val content: String,
        val type: NoteType,
        /**
         * Display name of whoever wrote the note (author snapshot). With
         * N:M assignment the timeline shows other agents' notes — the
         * agent needs to see WHO left each one. Null on pre-v13 rows.
         */
        val authorName: String? = null,
        /** Raw author role ("AGENT"/"ADMIN") — drives the Admin suffix. */
        val authorRole: String? = null,
    ) : ActivityEvent {
        override val stableKey: String
            get() = "note:${occurredAt.toEpochMilli()}:${content.hashCode()}"
    }

    /**
     * A status transition from the canonical history (any actor). Derived
     * from [com.project.vortex.callsagent.domain.model.ClientStatusChange].
     * Shows who/how the client moved between states over time. [id] is the
     * backend row id, used as the timeline key.
     */
    data class StatusChanged(
        val id: String,
        override val occurredAt: Instant,
        override val agentId: String?,
        val fromStatus: ClientStatus?,
        val toStatus: ClientStatus,
        val removalReason: RemovalReason?,
        val source: StatusChangeSource?,
        val reason: String?,
        val changedByName: String?,
        val changedByRole: Role?,
    ) : ActivityEvent {
        override val stableKey: String get() = "status:$id"
    }

    /**
     * A scheduled follow-up — derived from [FollowUp]. We surface only
     * the FUTURE / today follow-ups here as "agenda promises";
     * fulfilled ones become a [Call] row instead.
     */
    data class FollowUpScheduled(
        override val occurredAt: Instant,
        override val agentId: String?,
        val scheduledFor: Instant,
    ) : ActivityEvent {
        override val stableKey: String
            get() = "fu:${occurredAt.toEpochMilli()}:${scheduledFor.toEpochMilli()}"
    }

    /**
     * Marker that the client was originally imported into the system.
     * Provides a "story-start" anchor so timelines never look empty
     * — even for first-contact clients we show "Imported X days ago".
     */
    data class LeadImported(
        override val occurredAt: Instant,
    ) : ActivityEvent {
        override val agentId: String? = null
        override val stableKey: String get() = "lead:${occurredAt.toEpochMilli()}"
    }

    /**
     * Anchor entry marking when the admin assigned this client to the
     * currently-logged-in agent. Derived from `Client.assignedAt` —
     * not from a separate table. Renders as a minimal centered row in
     * the timeline (no card), similar to [LeadImported], because it's
     * a fact about the agent↔client relationship rather than an
     * agent-authored action.
     *
     * Emitted only when `Client.assignedAt` is non-null (legacy rows
     * without the field stay invisible — better than guessing).
     */
    data class AssignedToAgent(
        override val occurredAt: Instant,
    ) : ActivityEvent {
        override val agentId: String? = null
        override val stableKey: String get() = "assigned:${occurredAt.toEpochMilli()}"
    }
}
