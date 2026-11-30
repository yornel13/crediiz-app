# KNOWN_ISSUES — Pending review

Defects and architectural concerns identified during code review that have
**not yet been fixed**. Each entry lists the symptom, the offending code
location, the reproduction path, and the proposed direction (without
committing to it).

This file is the parking lot for "we found it, we'll deal with it later."
Do not start work on these until they are explicitly prioritized into
[`DEVELOPMENT_PLAN.md`](./DEVELOPMENT_PLAN.md).

Last updated: **2026-11-13** (app 1.1.0, Room v14 — KI-04 closed; KI-06 and KI-07 fixed; KI-08 opened; KI-03 scope clarified)
Previous update: 2026-04-25 (KI-05 verified and closed; KI-04 reclassified)

---

## Index

| # | Severity | Title | Status |
|---|---|---|---|
| [KI-01](#ki-01--replaceall-is-destructive-and-overwrites-pending-local-changes) | 🔴 High | `replaceAll` is destructive and overwrites pending local changes | Pending review |
| [KI-02](#ki-02--race-between-two-consecutive-refreshassigned-calls-empties-clients-tab) | ✅ Closed | Race between two consecutive `refreshAssigned` calls empties Clients tab | Fixed 2026-04-26 — replaceAllByStatus is status-scoped now |
| [KI-03](#ki-03--no-in-call-guard-for-data-refresh) | ✅ Closed | No "in-call" guard for data refresh | Fixed — `InCallGate` gates the pull half of every **sync**. Two UI-triggered pulls do not go through it (documented, no data loss) |
| [KI-04](#ki-04--unassigned-client-leaves-orphan-local-records-with-no-reconciliation) | ✅ Closed | Unassigned client leaves orphan local records with no reconciliation | Fixed in app 1.1.0 (2026-11-13) — a set-based sweep on every pull removes already-pushed history of departed clients and of previous work cycles; un-pushed rows are kept, pushed, then swept |
| [KI-05](#ki-05--unverified-cascade-behavior-on-client-fk) | ✅ Closed | CASCADE behavior on Client FK — verified: no FK declared | Closed 2026-04-25 |
| [KI-06](#ki-06--a-room-downgrade-silently-wiped-the-device-database) | ✅ Closed | A Room downgrade silently wiped the device database | Fixed in app 1.1.0 — downgrade now crashes on open, data intact. **Rule: no build may go below Room version 14** |
| [KI-07](#ki-07--interaction-marked-synced-with-an-outcome-the-server-never-received) | ✅ Closed | Interaction marked `SYNCED` with an outcome the server never received | Fixed in app 1.1.0 — the ack only applies if the row is still the one that was pushed |
| [KI-08](#ki-08--agenda-pull-can-overwrite-a-follow-up-completion-that-was-not-pushed-yet) | 🟠 Medium | Agenda pull can overwrite a follow-up completion that was not pushed yet | Pending review (found 2026-11-13, pre-existing, not changed) |

---

## KI-01 — `replaceAll` is destructive and overwrites pending local changes

**Severity:** 🔴 High — silent data loss.

**Where:** [`data/local/db/ClientDao.kt:37-43`](../app/src/main/java/com/project/vortex/callsagent/data/local/db/ClientDao.kt#L37)

```kotlin
@Transaction
suspend fun replaceAll(clients: List<ClientEntity>) {
    deleteAll()         // wipes the whole `clients` table
    upsert(clients)     // re-inserts only what the server returned
}
```

**Symptom:** After the agent applies a local-only change (e.g. via
`ClientRepositoryImpl.applyInteractionLocally(...)` flipping a client to
`INTERESTED`, or `updateLastNoteLocally(...)`), any subsequent call to
`refreshAssigned(...)` blows that change away because `deleteAll() +
upsert(serverList)` replaces the whole row with the server's older copy.

**Reproduction:**

1. Agent on Pre-Call → calls a client → marks INTERESTED.
2. `applyInteractionLocally` updates the local row to `status = INTERESTED`.
3. Before `SyncManager.syncAll()` finishes pushing the new interaction
   to the server, `ClientsViewModel` is reopened (or WorkManager fires
   the periodic sync).
4. `refreshAssigned(PENDING)` runs → `deleteAll()` wipes the row →
   `upsert(serverList)` reinserts it with the **old** server status.
5. The agent's local optimistic update is lost.

**Proposed direction (not committed):** switch `replaceAll` to a
**diff-based reconciliation** (insert new, update changed, delete only
ids no longer returned), and have the merge logic preserve local fields
that have not yet been pushed (track via a `localDirty` flag or via the
existing `syncStatus` column on the related entities).

**Blocked by:** decision on optimistic-update strategy. Coordinate with
`calls-core` on whether the server response includes a `lastModified`
timestamp we can compare against.

---

## KI-02 — Race between two consecutive `refreshAssigned` calls empties Clients tab ✅ FIXED

**Resolution (2026-04-26):** `ClientDao` got a new `replaceAllByStatus`
that scopes the delete to a single status. `ClientRepositoryImpl.refreshAssigned`
now calls it instead of the destructive `replaceAll`. Calling
`refreshAssigned(PENDING)` then `refreshAssigned(INTERESTED)` no longer
clobbers the PENDING set. Confirmed against the production sync log
that triggered the report: agent had 113 PENDING + 0 INTERESTED →
without the fix the table ended at 0; with the fix it stays at 113.

The original report follows for historical context.

---

**Severity (original):** 🔴 High — manifest UX bug after the first post-call sync.

**Where:** [`data/sync/SyncManager.kt:131-138`](../app/src/main/java/com/project/vortex/callsagent/data/sync/SyncManager.kt#L131)

```kotlin
private suspend fun refreshServerState() {
    runCatching { clientRepo.refreshAssigned(ClientStatus.PENDING) }
    runCatching { clientRepo.refreshAssigned(ClientStatus.INTERESTED) }
    runCatching { followUpRepo.refreshAgenda() }
}
```

**Symptom:** Each `refreshAssigned(...)` call performs `deleteAll()` over
the whole `clients` table (see KI-01). Calling them sequentially means:

1. After step 1, table holds only PENDING clients.
2. Step 2 deletes everything **including the PENDING set just inserted**,
   then inserts only INTERESTED.
3. Final state: table holds only INTERESTED clients.

The Clients tab observes `status = PENDING` → emits an empty list → the
agent sees "No clients assigned yet" right after every sync.

**Reproduction:**

1. Login, navigate to Clients → list populates.
2. Trigger a sync (post-call, force-sync, periodic, or reconnect).
3. Watch the Clients tab go empty for a few hundred ms / permanently
   until something triggers `refreshAssigned(PENDING)` again.

**Proposed direction (not committed):** either (a) make a single
`refreshAll(...)` API method that returns the full assigned set in one
call and uses a single diff-based merge, or (b) scope `replaceAll` to
the status it just fetched (only delete rows of that status before
inserting). Option (a) is cleaner and reduces RTTs.

**Blocked by:** API shape decision — coordinate with `calls-core` on
whether `GET /clients/assigned` can return both PENDING + INTERESTED in
one envelope.

---

## KI-03 — No "in-call" guard for data refresh ✅ CLOSED

**Resolution:** New `InCallGate` (`data/sync/InCallGate.kt`) reads
the live `CallManager.callState` and reports whether the agent is
mid-call (Dialing, Ringing, or Active).

**Where the gate is enforced:**
- `SyncManager.refreshServerState()` checks the gate on entry. If
  the agent is in a call, the **pull half** (refreshAssigned PENDING
  + INTERESTED + refreshAgenda) is **skipped entirely**.

**What still runs during a call:**
- The **push half** (`POST /sync/interactions`). Sending the agent's
  locally-committed data to the server doesn't touch the UI; it
  just keeps the server up-to-date.
- `markSynced` writes against the local DB but only touch
  `syncStatus` columns the agent doesn't see.

**Recovery after the call ends:**
- `PostCallViewModel.save()` triggers an immediate sync via
  `syncScheduler.triggerImmediateSync()`, which re-runs
  `refreshServerState()` with the gate now open.
- Worst case (agent ends the call without going through Post-Call,
  e.g. network drop during dial): the deferred refresh waits up to
  20 min for the next periodic tick. Acceptable — no data loss,
  just brief staleness.

**Why the original spec changed:** the original "block during
Pre-Call too" was overkill. Pre-Call has no live audio so a
silent refresh during it is harmless. Gating only on
`Dialing/Ringing/Active` avoids unnecessary deferrals while still
protecting the moments where the agent is actively talking and
shouldn't see the row shift under their fingers.

**Pulls that do NOT go through the gate (verified 2026-11-13):**

- `ClientsViewModel.refresh()` — the Clients screen's init refresh and
  pull-to-refresh call `ClientRepository.refreshAssigned()` directly.
- `LoginViewModel.hydrate()` — `refreshAssigned()` + `refreshAgenda()` right
  after login (no call can be in progress at that point).

So "the pull is skipped during a call" is true for `SyncManager` only. A pull
from the Clients screen can run mid-call and, since app 1.1.0, it also runs
the history sweep (KI-04). **Nothing is lost:** the interaction of the call in
progress does not exist until hang-up and is born `PENDING` and unconfirmed,
and the sweep never deletes un-pushed or unconfirmed rows. The only effect is
the original KI-03 one — lists (and, after a reassignment, the client's
timeline) can change under the agent while talking.

Not gated on purpose in 1.1.0: gating inside `ClientRepositoryImpl` would
create a dependency cycle (`ClientRepository → InCallGate → CallController →
ClientRepository`), and gating in `ClientsViewModel` changes what
pull-to-refresh does on screen — a UI decision, out of scope of the block.
If it is ever wanted, the place is `ClientsViewModel.refresh()`.

**Files:**
- New: `data/sync/InCallGate.kt`
- Modified: `data/sync/SyncManager.kt`
  (`refreshServerState` short-circuits when gate is closed).

---

## KI-04.b — Agenda follow-up for client missing from local cache ✅ CLOSED

**Severity:** ✅ Closed 2026-04-26 — root cause fixed on backend
(BE-04). Mobile-side JOIN filter remains as belt-and-suspenders.

**Symptom (before mitigation):** the agent saw a follow-up in
Agenda → tapped it → "Client not found" error on Pre-Call.

**Why it happened:**

1. Agent marked client X as INTERESTED with follow-up.
2. Later, X's status moved off INTERESTED (agent marked
   NOT_INTERESTED later, admin changed it on the panel, etc.).
3. `refreshAssigned(INTERESTED)` no longer included X →
   `replaceAllByStatus(INTERESTED, ...)` deleted X from local DB.
4. `refreshAgenda()` still returned X's follow-up (server didn't
   cancel it automatically) → `replaceAgenda` re-inserted it.
5. Tap on the orphan follow-up → `clientRepository.findById` returns
   null → Pre-Call shows the error state.

**Mitigation in place:** `FollowUpDao.observePending` now does an
INNER JOIN against `clients` so orphan follow-ups are filtered out
of the agenda before they reach the UI. The bug stops surfacing.

**What's still imperfect:** the agent loses visibility of those
follow-ups entirely. A legitimate scenario where they should still
see them: admin reassigns X to another agent's INTERESTED queue
without cancelling the prior agent's follow-up — that follow-up
should probably go away anyway, but tooling isn't perfect.

**Root cause fix (BE-04, deployed 2026-04-26):**

`ClientsService.updateClientOnInteraction` now cancels any pending
follow-ups for the client+agent **whenever the new status leaves
INTERESTED** (via `NOT_INTERESTED → REJECTED`,
`INVALID_NUMBER → INVALID_NUMBER`, etc.). The cancel is sourced
from inside the sync flow — same agent that took the call, same
client. So:

- Agent calls Maria today (a follow-up call). Marks NOT_INTERESTED.
- Server: `client.status = REJECTED` AND tomorrow's pending
  follow-up gets `status = CANCELLED, cancelReason = "Client status
  changed to REJECTED via NOT_INTERESTED"`.
- Mobile next refresh: agenda no longer surfaces the orphan.

**Defense in depth that stays:** the mobile-side INNER JOIN filter
in `FollowUpDao.observePending` still hides any agenda row whose
client isn't in the local cache. Belt-and-suspenders against an
admin-side status mutation that bypasses sync.

**Still deferred (lower priority):** a `GET /clients/:id` agent
endpoint that lets mobile fetch the client on demand if the local
cache is missing them. Not needed for the bug above; would be nice
for power-user diagnostics.

---

## KI-04 — Unassigned client leaves orphan local records with no reconciliation ✅ CLOSED

**Resolution (2026-11-13, app 1.1.0 / Room v14 — Fase 2, bloque 1, paquetes D2–D3):**
the assigned-set mirror (`ClientDao.replaceAllAssigned`) now ends with a
**set-based history sweep**, in the same transaction that mirrors `clients`.
The sweep runs on **every** pull — it is not tied to the moment a client
leaves or changes cycle.

A history row (interaction, note, follow-up, `local_agent_status_changes`) is
deleted when it is **already pushed** and either its client is no longer in
`clients`, or it is dated before its client's `cycleStartedAt`.

| Case | What happens |
|---|---|
| Client left the assigned set (unassigned / hard-deleted) | Its `clients` row is deleted (as before) and its already-pushed history goes with it |
| Orphans that already existed on the device (left behind by builds ≤ 1.0.10) | Swept on the first pull of 1.1.0 |
| Client is in a work cycle (`cycleStartedAt` set — admin "volver a llamar") | Its already-pushed history dated **before** the cycle start is deleted on every pull: interactions by `callStartedAt`, notes and follow-ups by `deviceCreatedAt`, status-change audit by `timestamp`. A row dated exactly at the cycle start belongs to the new cycle |
| Row still waiting to be pushed (`syncStatus = PENDING`, follow-up with `completionSyncStatus = PENDING`) | **Never deleted.** It is pushed normally and swept by a later pull once `SYNCED` |
| Interaction not yet confirmed in Post-Call (`confirmedByAgent = 0`) | **Never deleted**, even if `SYNCED` — Post-Call / orphan-call recovery still re-saves it. Swept by a later pull once confirmed (or auto-confirmed after 24 h) |
| Pre-cycle history re-inserted by a late hydration (`GET /clients/:id/activity` answered before the reassignment) | Swept by the next pull |

**Per-agent attempts (`agentCallAttempts`).** The server value is stored
as-is, except for a client that has a call on the device still waiting to be
pushed: only then `max(server, local)` is kept (a pull racing ahead of the
push must not bounce the client back to "Sin llamar"). A new cycle, or a
client new on the device, always takes the server value. This gives a locally
inflated count a way out — once nothing is un-pushed, the server wins.
`ClientRepositoryImpl.refreshAssigned` holds a mutex across "fetch + apply",
so concurrent pulls (sync, Clients screen, login) cannot be applied out of
order. Cycles are compared at millisecond precision.

**Why the original "stuck in PENDING forever" symptom is gone:** it had two
halves. (1) The server side — `POST /sync/interactions` no longer rejects an
event because the agent lost the assignment or the event predates the cycle;
it always stores it for audit and simply does not let it affect the client
(`calls-core`, design doc §2.3). Any other permanent per-item error is dropped
from the outbox by `SyncItemPolicy`. (2) The device side — once pushed, the
row has no client to hang from, so it is swept here.

**Where the rules live:**

- `data/local/db/ClientReconciliationPolicy.kt` — pure: which attempt count
  and which cycle are stored, which clients departed.
  (`ClientReconciliationPolicyTest`, plain JVM.)
- `data/local/db/LocalHistoryPurgeQueries.kt` — the sweep: one `DELETE` per
  table. The "already pushed" predicate of each table is a single constant
  embedded in its statement.
- `ClientDao.replaceAllAssigned` — one transaction: upsert → delete departed
  clients → sweep.

**Cost.** Four statements per pull, each one scan of a history table with a
primary-key probe into `clients` — independent of how many clients were
reassigned, nothing loaded into memory. No index on `clientId` was added: the
probe goes from the history row to `clients.id`, so such an index would not
be used by the sweep.

**Tests.** `ClientDaoReplaceAllAssignedTest` and `InteractionSyncMarkTest` run
the **real** Room-generated SQL against SQLite on the JVM (Robolectric,
test-only dependency) — including every "must not be deleted" case and a
3 000-client reassignment.

**Interaction with other surfaces (checked, no behaviour change):**

- *Agenda.* `GET /follow-ups/agenda` may still return a follow-up whose client
  is not on the device (KI-04.b), or one created before the client's current
  cycle. `replaceAgenda` re-inserts it after the client pull; the first kind
  stays hidden by the `INNER JOIN clients` in
  `FollowUpDao.observeActiveAgenda`, and both are swept again by the next
  client pull. With the reassignment flow the server cancels those
  follow-ups, so they stop coming back.
- *Recientes.* Built from `clients.lastCalledAt` plus
  `local_agent_status_changes` joined to a local client. Audit rows of a
  departed client were already skipped by the list (no client to render);
  sweeping them also stops them from inflating the pill count.
- *Missed calls.* `missed_calls` is not touched.
- *Call in progress.* The sync pull is skipped while the agent is in a call
  (KI-03 / `InCallGate`), but a pull from the Clients screen is not — see
  KI-03. No data can be lost either way: the interaction of the call in
  progress does not exist until hang-up, and then it is `PENDING` and
  unconfirmed. In the Post-Call window the interaction is protected by
  `confirmedByAgent = 0`; notes and follow-ups saved there are `PENDING`.

**Known residuals (accepted):**

- *Device clock.* The frontier compares a device timestamp
  (`callStartedAt`, `deviceCreatedAt`, `timestamp`) with the server's
  `cycleStartedAt`. On a tablet whose clock runs behind, an event made right
  after a reassignment can be dated "before the cycle" and disappear from the
  device once pushed (the server applies the same frontier to the same
  dates, so both sides agree; nothing is lost server-side). Tablets use
  network time; the window is the clock error.
- *Attempts, short stale window.* The mutex orders pulls among themselves,
  not against the push. A pull whose request was answered before the server
  processed a push, but applied after that push was acknowledged, stores the
  older count until the next pull (the sync's own pull follows immediately).
- *New cycle + a call made before the device learned about it.* The new-cycle
  rule stores the server count even if a call is still un-pushed; the count
  catches up on the pull after the push.

**Verified off-device, not on a tablet.** `MigrationTest` builds a v13
database file from the statements Room generated for 1.0.10
(`RoomV13Schema.kt`), opens it with the shipped builder configuration and
checks that un-pushed rows survive and that the migrated schema (every
column: name, type, nullability, default, key position; every index) is
identical to a database Room creates fresh at v14 — besides Room's own
validation on open. From v14 on, schemas are exported to `app/schemas`. Still
pending: an upgrade 1.0.10 → 1.1.0 on a real tablet with un-pushed events, and
the sweep's duration on a tablet with a large history.

The original report follows for historical context.

---

**Severity:** 🟠 Medium-High — no silent local data loss (verified by
KI-05), but permanent unsyncable records and a UI dead-end.

**Where:** Architectural. No single file owns the gap.

**Symptom:** When the admin reassigns or unassigns a client in the web
panel:

1. The next `GET /clients/assigned` no longer includes that client.
2. `replaceAll(...)` deletes the local `ClientEntity` row.
3. Any `InteractionEntity`, `NoteEntity`, or `FollowUpEntity` the agent
   created locally for that client **survives** in their own tables
   (no FK CASCADE — see KI-05 closure). They become **logical orphans**:
   - `clientId` points to a row that no longer exists locally.
   - Any UI that joins or looks up the client will render empty / break.
   - When those records try to sync, the server may reject them (403/404)
     because the agent no longer has the assignment → records stuck in
     `PENDING` forever, never visible to the user, never retryable.

There is no UI surface for "we couldn't sync these N records — what now?"

**Reproduction:**

1. Admin assigns client X to agent A.
2. Agent A places a call to X, marks INTERESTED, schedules follow-up.
3. **Before** the device syncs, admin reassigns X to agent B.
4. Agent A's device runs `syncAll()` → push step rejected (or accepted
   silently with weird state, depending on backend behavior).
5. Local records remain `PENDING` forever, no error surfaced.

**Proposed direction (not committed):**

- On refresh, **diff** the incoming list vs local; if a client is gone
  locally but has unsynced child records, **keep the client row** with
  a new flag `localStatus = ORPHANED` and surface a "Reconcile" UI in
  Settings so the agent (or a support flow) can either force-push or
  discard.
- Alternatively (simpler), have the backend accept pushes for
  previously-assigned clients and route them to the new owner — moves
  the complexity off the device. Requires `calls-core` decision.

**Blocked by:** product + backend decision. Both options need
`calls-core` alignment.

---

## KI-05 — CASCADE behavior on Client FK ✅ CLOSED

**Resolution:** Verified on 2026-04-25 — **no `@ForeignKey` declared
in any of the four entities**. `InteractionEntity`, `NoteEntity`, and
`FollowUpEntity` reference `clientId` as a plain `String` column, with
no Room-level FK enforcement.

**Implication for adjacent issues:**

- **KI-01 stays 🔴 High** but for the original reason only: it
  overwrites optimistic local changes on the `ClientEntity` row. It
  does NOT destroy `Interaction`/`Note`/`FollowUp` rows (those live in
  independent tables).
- **KI-04 downgraded to 🟠 Medium-High** — no silent local data loss,
  but logical orphans + permanent unsyncable records remain a real
  problem.
- The "third option" (no FK) was the actual reality. Orphans accumulate.

**Files inspected:**

- [`ClientEntity.kt`](../app/src/main/java/com/project/vortex/callsagent/data/local/entity/ClientEntity.kt)
- [`InteractionEntity.kt`](../app/src/main/java/com/project/vortex/callsagent/data/local/entity/InteractionEntity.kt)
- [`NoteEntity.kt`](../app/src/main/java/com/project/vortex/callsagent/data/local/entity/NoteEntity.kt)
- [`FollowUpEntity.kt`](../app/src/main/java/com/project/vortex/callsagent/data/local/entity/FollowUpEntity.kt)

No code change. Status changed from "Pending review" to "Closed".

---

## KI-06 — A Room downgrade silently wiped the device database ✅ CLOSED

**Severity when open:** 🟠 Medium — needed a specific release mistake, but the
effect was total and silent.

**What it was.** `DatabaseModule` registered
`fallbackToDestructiveMigration(dropAllTables = true)`. That fallback covers
every missing migration path, **downgrades included**. Since 1.0.7 Room is not
a cache: it holds calls, notes and follow-ups that have not been pushed. A
later build declaring a lower Room version than the one on the tablet (for
example, rolling a feature back by re-publishing the old schema number) would
have dropped every table on first open — no error, no trace.

**Resolution (app 1.1.0).** The policy lives in one function,
`withMigrationPolicy()` (`data/local/db/Migrations.kt`), used by the
production builder and by `MigrationTest`:

| Situation | Before | Now |
|---|---|---|
| Upgrade from Room ≥ 12 | Migrations; wipe if one was missing | Migrations; **crash on open** if one is missing (developer error, data intact) |
| Upgrade from Room ≤ 11 (builds older than the first hand-written migration) | Wipe + re-hydrate | Same |
| Downgrade | **Wipe** | **Crash on open**, file untouched |

Why a crash is the safer failure: it is loud (Crashlytics, the app does not
start), it shows up on the first test device, and it is fully recoverable by
shipping a corrected build — the un-pushed data is still in the file. A wipe
is silent and unrecoverable. A "downgrade migration that throws" was
considered and discarded: it would need one entry per version pair, while
removing the blanket fallback gives the same result for every pair.

**Rule that follows — applies to every future release:**

> **No build may declare a Room version below 14.** To undo a schema change,
> ship a new, higher version with a forward migration. Never re-publish an
> older schema number.

Android already refuses to install an APK with a lower `versionCode` over a
higher one, so this can only happen through a build that raises `versionCode`
while lowering the Room version — which is exactly the mistake the rule
forbids.

**Tests:** `MigrationTest` — downgrade throws and leaves the file (version
and un-pushed row) intact; a pre-12 database is rebuilt.

---

## KI-07 — Interaction marked `SYNCED` with an outcome the server never received ✅ CLOSED

**Severity when open:** 🔴 High — silent loss of the agent's final outcome;
pre-existing, made worse by the history sweep (which deletes `SYNCED` rows).

**What it was.** `SyncManager` reads the `PENDING` interactions into memory,
pushes them, and marked them `SYNCED` by id when the response arrived —
unconditionally. The first push of a call goes out right at hang-up with the
placeholder outcome. If the agent saved Post-Call while that request was in
flight (`PostCallViewModel.save()` → the row becomes `PENDING` again with the
final outcome and `confirmedByAgent = 1`), the late acknowledgement flipped it
to `SYNCED`: the final outcome was never pushed, and from 1.1.0 the sweep
could delete the row.

**Resolution (app 1.1.0).** `InteractionDao.markSyncedIfUnchanged` only marks
the row if it is still `PENDING` **and** `outcome`, `durationSeconds`,
`disconnectCause` and `confirmedByAgent` equal what was pushed. A row that
changed stays `PENDING` and its final version goes out in the next sync (the
server upserts by `mobileSyncId`). No schema change.

**Checked and not affected:**

- *Notes* — append-only: every save uses a new `mobileSyncId`; no code path
  rewrites a note after it was read for a push.
- *Follow-up creations* — the pushed fields (`scheduledAt`, `reason`, …) are
  never edited after creation; later writes only touch `status`,
  `completedAt` and `completionSyncStatus`.
- *Follow-up completions* — a completed row is not completed again (both
  completion paths require `PENDING`/`EXPIRED`), so the pushed `completedAt`
  cannot change under the request. See KI-08 for a different, older problem
  on this table.

**Tests:** `InteractionSyncMarkTest` (real SQL): Post-Call saved mid-push
stays `PENDING` with the final outcome and survives the sweep.

---

## KI-08 — Agenda pull can overwrite a follow-up completion that was not pushed yet

**Severity:** 🟠 Medium — pre-existing, found while reviewing KI-07. Not
changed in 1.1.0.

**What happens.** `FollowUpDao.replaceAgenda` upserts the server's agenda with
`REPLACE`. If the device holds a follow-up it completed locally
(`status = COMPLETED`, `completionSyncStatus = PENDING`) and the server —
which has not received that completion — still returns it as active, the
local row is replaced by the server copy (`PENDING`, both sync columns
`SYNCED`). The completion is then never pushed and the follow-up reappears in
the agenda.

**When it can happen.** `SyncManager` always pushes before it pulls, so a
normal sync is safe. The exposed callers are the ones that pull the agenda
without pushing first: `AgendaViewModel` refresh and `LoginViewModel.hydrate()`
(un-pushed rows survive logout).

**Suggested direction.** Make `replaceAgenda` skip rows whose local
`completionSyncStatus` (or `syncStatus`) is `PENDING` — the same "never
clobber local un-pushed state" rule hydration already follows with
`insertIfAbsent`.

---

## How this file is maintained

- New issues found during code review or testing → add a `KI-NN` entry
  here with full repro + suggested direction.
- When prioritized into a phase → move the work item into
  `DEVELOPMENT_PLAN.md` and update the entry's **Status** to
  `Scheduled in Phase X`.
- When fixed → update **Status** to `Fixed in commit <sha>` and leave
  the entry as a historical record. Do not delete entries — they
  document past failure modes for future review.
