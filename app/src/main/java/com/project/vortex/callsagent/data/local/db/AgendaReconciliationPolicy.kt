package com.project.vortex.callsagent.data.local.db

import com.project.vortex.callsagent.data.local.entity.FollowUpEntity

/**
 * Pure decision logic for mirroring `GET /follow-ups/agenda` into the local
 * `follow_ups` table ([FollowUpDao.replaceAgenda]). No Room, no I/O.
 *
 * The server snapshot is the truth EXCEPT where the device holds a write the
 * server has not received yet — a pull can run before the push (Agenda init,
 * offline → online, login), and taking the snapshot as-is there would undo
 * what the agent just did:
 *
 *  - **Un-pushed completion.** A follow-up the agent closed with a call
 *    (`completionSyncStatus = PENDING`) still comes back from the server as
 *    PENDING / EXPIRED. Upserting it would revert the row AND mark its
 *    completion as synced, dropping it from the outbox for good — the vencido
 *    would then stay in the agenda forever. The incoming row is skipped; the
 *    local COMPLETED row stays until the push lands.
 *  - **Un-pushed schedule.** The client has a new follow-up still waiting to
 *    be pushed (`syncStatus = PENDING`). On the server, creating it closes
 *    every open follow-up of the pair ("the latest schedule wins"), so the
 *    open rows the snapshot still carries for that client are stale. They are
 *    skipped, so a vencido the agent just rescheduled does not reappear.
 *
 * Everything else is taken as the server sends it. Once the push lands, the
 * next pull no longer carries the closed rows and both rules stop applying.
 */
object AgendaReconciliationPolicy {

    fun filterIncoming(
        incoming: List<FollowUpEntity>,
        idsWithUnsentCompletion: Set<String>,
        clientIdsWithUnsentSchedule: Set<String>,
    ): List<FollowUpEntity> = incoming.filterNot { row ->
        row.mobileSyncId in idsWithUnsentCompletion || row.clientId in clientIdsWithUnsentSchedule
    }
}
