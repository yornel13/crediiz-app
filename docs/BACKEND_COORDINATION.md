# BACKEND_COORDINATION — `calls-agends` ↔ `calls-core`

Single source of truth for the contract between the Android app
(`calls-agends`) and the NestJS backend (`calls-core`). When something
changes on either side that the other consumes, document it here.

Last updated: **2026-11-13** — added § 2.4 (work cycle `cycleStartedAt`,
per-agent semantics of `GET /clients/assigned`, app-version headers) for
app 1.1.0 (`versionCode 12`).
Previous updates: 2026-04-26 — § 2.2 (client dismissal feature) and § 2.3
(admin reactivate / reassign-after-dismissal endpoints); 2026-04-25 (`direction` field synced; mobile v1.0
contract locked).

---

## 1. Endpoints the mobile app consumes

| Method | Path | Purpose | Mobile call site |
|---|---|---|---|
| `POST` | `/auth/login` | Agent login → JWT | `AuthApi.login` |
| `GET`  | `/clients/assigned` | Agent's full assigned set, any status (see § 2.4 for field semantics) | `ClientsApi.getAssigned(null)` via `ClientRepository.refreshAssigned`, called from `LoginViewModel.hydrate()` and every sync |
| `GET`  | `/follow-ups/agenda` | Agent's follow-ups | `FollowUpsApi.getAgenda` |
| `POST` | `/sync/interactions` | Push pending interactions / notes / follow-ups / completed-followups / **dismissals** (see § 2.2) | `SyncApi.sync` (orchestrated by `SyncManager`) |

All routes require the `AGENT` role (JWT bearer in `Authorization`
header — handled by `AuthInterceptor` on the mobile side). Since app 1.1.0
every request also carries the app-version headers (§ 2.4.3).

---

## 2. Locked v1.0 schema items

### 2.1 `InteractionEntity.direction` (Phase 3.5 Option B)

**Status:** ✅ end-to-end (2026-04-25).

| Layer | Form |
|---|---|
| Mongo schema (`calls-core`) | `direction: { type: String, enum: CallDirection, default: 'OUTBOUND' }` |
| `SyncInteractionDto` (NestJS) | `@IsOptional @IsEnum(CallDirection) direction?: CallDirection` |
| `sync.service.processInteractions` | `direction: item.direction ?? CallDirection.OUTBOUND` |
| `SyncInteractionDto` (Kotlin/Moshi) | `val direction: String` (always sent) |
| `Interaction.toSyncDto()` (mobile) | `direction = direction.name` |

**Backwards compatibility:** the field is optional on the DTO and
defaulted on the schema. Older mobile builds (pre Phase 3.5) keep
working — every interaction they push is treated as `OUTBOUND`.

**Index for queries:** `(agentId, direction, callStartedAt desc)` —
ready for a future admin dashboard breakdown by direction.

### 2.2 Agent-initiated client dismissal (Phase D1)

**Status:** 📐 Design approved, pending implementation. See full
spec in [`CLIENT_DISMISSAL.md`](./CLIENT_DISMISSAL.md).

**Mobile sends a new array in the existing sync envelope:**

```ts
// Added to SyncRequestDto
@IsOptional @IsArray @ValidateNested({ each: true })
@Type(() => SyncDismissalDto)
dismissals?: SyncDismissalDto[];

class SyncDismissalDto {
  @IsString mobileSyncId!: string;          // UUID, idempotency key
  @IsString clientId!: string;
  @IsEnum(ClientStatus) previousStatus!: ClientStatus;
  @IsOptional @IsString @MaxLength(200) reason?: string;
  @IsOptional @IsString reasonCode?: string;
  @IsDateString dismissedAt!: string;
  @IsBoolean undone!: boolean;
  @IsOptional @IsDateString undoneAt?: string;
  @IsDateString deviceCreatedAt!: string;
}
```

**New `ClientStatus` value:** `DISMISSED` (added to enum, between
`DO_NOT_CALL` and any future values).

**New Mongo collection:** `clientDismissals`. Schema in
[`CLIENT_DISMISSAL.md` § 4.2](./CLIENT_DISMISSAL.md#42-new-clientdismissal-entity).
Indexes: `(agentId, dismissedAt desc)` and `(clientId)`.

**Server processing rules** (critical — locked contract):

1. `dismissalsService.upsert({ mobileSyncId, ... })` — idempotent by
   `mobileSyncId` unique index.
2. `clientsService.setStatus(...)` is called **outside** the
   duplicate-key catch (lesson from KI-06). If `undone === true`,
   restore `previousStatus`; otherwise set to `DISMISSED`.
3. If dismissed: `followUpsService.cancelPendingForClient(clientId,
   agentId, 'Client dismissed by agent')`.
4. If undone: `followUpsService.reactivatePendingForClient(clientId,
   agentId)` — only reactivates follow-ups whose `scheduledAt > now`.

**Idempotency tested cases:**

- Same dismissal pushed twice → second hit returns `'duplicate'`,
  status mutation is a no-op (already DISMISSED).
- Dismissal then undone offline, both pushed in same batch → mobile
  collapses to a single dismissal with `undone = true`.
- Dismissal arrives after admin reactivation already happened →
  dismissal recorded in audit, status NOT mutated (last-write-wins
  by `updatedAt` on the client document).

### 2.3 Admin reactivate / reassign endpoints (Phase D4)

**For the admin web panel only** — the mobile app does not consume
these endpoints. Documented here so both sides stay aligned.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/clients/:id/reactivate` | Restore a `DISMISSED` client to `PENDING` (default) or `INTERESTED`, keeping the same `assignedTo`. Records audit event. |
| `PATCH` | `/clients/admin/assign` (existing) | Already supports reassigning. When called on a `DISMISSED` client, server resets status to `PENDING` automatically as part of the reassignment. |

The admin's authority is **unconditional** — these endpoints work
regardless of the 24-hour mobile undo window. After admin acts,
mobile picks up the change on the next `refreshAssigned(...)`.

**Admin queries the dismissal audit** via the existing client detail
endpoint, which is extended to embed the dismissal history array on
the client document response (or via a dedicated
`GET /clients/:id/dismissals` if we prefer to keep the main payload
small — implementation choice on the backend side).

### 2.4 Work cycle, per-agent queue fields and app version (Fase 2, bloque 1)

**Status:** ✅ mobile side shipped in app **1.1.0** (`versionCode 12`,
Room v14). Backend side: `calls-core` Fase 2 bloque 1, phases B–C. Shared
design: `calls-core/docs/crediiz-fase-2-bloque-1-diseno-tecnico.md`.

Rule of the block: **what the agent must not see, the server does not
send.** The app does not filter other agents' data; it only handles the one
case the server cannot — an agent who gets back a client they already worked.

#### 2.4.1 `cycleStartedAt`

| Layer | Form |
|---|---|
| Mongo schema (`calls-core`) | `Client.cycleStartedAt: Date \| null` (default `null` = "since forever"). Set to `now` by `POST /clients/reassign`; never cleared |
| `GET /clients/assigned` | `cycleStartedAt`: ISO-8601 string or `null` |
| `ClientResponse` (Kotlin/Moshi) | `val cycleStartedAt: String? = null` — optional, so a backend without the field still parses |
| `ClientEntity` (Room v14) | `cycleStartedAt: Instant?` → column `cycleStartedAt INTEGER` (nullable, no default), added by `MIGRATION_13_14` |
| Domain model `Client` | Not mapped — persistence-only, never shown in the UI |

**How the app uses it.** Two independent uses, both inside
`ClientDao.replaceAllAssigned` (one transaction per pull):

*1. Which `agentCallAttempts` is stored* (`ClientReconciliationPolicy`):

| Stored on device | Incoming | Meaning | `agentCallAttempts` stored |
|---|---|---|---|
| (client not on device) | `null` or date | New on the device | Server value |
| `null` / date | same value | Same cycle | Server value — except when the device holds a call for that client that is **not pushed yet**: then `max(server, local)` |
| `null` | date | Cycle changed | Server value (even with an un-pushed call) |
| date | different date | Cycle changed | Server value |
| date | `null` | Field not sent (older backend / rollback) | **Not** a change: stored date kept; rule of "same cycle" |

"Same value" is compared at **millisecond** precision (what the local column
stores): extra digits in the ISO string are ignored.

*2. History sweep* (`LocalHistoryPurgeQueries`) — on **every** pull, not only
when the cycle changes: for each client with a stored `cycleStartedAt`, the
app deletes from the device its **already-pushed** interactions
(`callStartedAt`), notes (`deviceCreatedAt`), follow-ups (`deviceCreatedAt`)
and local status-change audit rows (`timestamp`) dated strictly before it.
The same pass deletes the already-pushed history of clients that are no
longer assigned. Rows still waiting to be pushed — and interactions the agent
has not confirmed in Post-Call — are never deleted; they are pushed first and
swept by a later pull (see `KNOWN_ISSUES.md` KI-04).

**Single-client endpoints.** `POST /clients/:id/agent-status-change` and
`PUT /clients/:id/quotation` return, for the AGENT role, the client in the
**same per-agent projection** as `GET /clients/assigned` (design doc §2.8),
and the app writes it over the local row. That write
(`ClientDao.upsertServerSnapshot`) always keeps the **stored**
`cycleStartedAt` and `agentCallAttempts`, whatever the response carries: the
cycle transition is owned by the `GET /clients/assigned` pull, and the stored
attempts may include a call that is still un-pushed. The only case where the
response's `agentCallAttempts` is used is a client that is not on the device.
The backend may include or omit `cycleStartedAt` in those two responses — the
app ignores it there.

**Outbox acknowledgement.** An interaction is marked as synced only if the
row on the device still equals what was pushed (`outcome`,
`durationSeconds`, `disconnectCause`, and the local Post-Call confirmation).
If the agent saved Post-Call while the request was in flight, the same
`mobileSyncId` is pushed again with the final outcome — the backend must keep
answering `updated` / `duplicate` for a repeated `mobileSyncId` (it does:
upsert by `mobileSyncId`).

**Backend requirements the app relies on:**

- `cycleStartedAt` only moves forward and is never set back to `null`.
- The same cycle must always serialize to the same instant at millisecond
  precision (the app truncates to milliseconds before comparing).
- Event dates used for the frontier match the app's: interaction
  `callStartedAt`, note `deviceCreatedAt ?? createdAt`.

#### 2.4.2 Per-agent semantics of `GET /clients/assigned`

Same shape and field names as before; the **content** is now scoped to the
requesting agent within the client's current cycle. The app reads the same
fields it always read — no UI change.

| Field | Value sent by the backend |
|---|---|
| `agentCallAttempts` | Requesting agent's interactions with the client inside the cycle. Drives "Sin llamar" (0) vs "Para reintentar" (>0) |
| `callAttempts` | Same value as `agentCallAttempts` (was team-wide). Shown in the "intentos" chip |
| `lastCalledAt`, `lastOutcome` | From the requesting agent's last interaction inside the cycle; `null` if none |
| `lastNote` | Last note written by the requesting agent inside the cycle (type `STATUS_CHANGE` excluded); `null` if none |
| `quotation` | `null` when `quotation.updatedAt < cycleStartedAt` |
| `cycleStartedAt` | New — § 2.4.1 |
| `noContactCount`, `notInterestedCount` | Omitted (the app never read them) |

Related agent endpoints, also filtered server-side (no app change):
`GET /clients/:id/activity` returns the agent's own interactions and the
agent's + admin's notes inside the cycle; `GET /clients/:id/status-history`
returns the agent's + admin's changes inside the cycle, excluding
`ADMIN_REASSIGN`. Hydration is insert-if-absent; if a response fetched before
a reassignment re-adds pre-cycle rows, the next pull sweeps them again.

`POST /sync/interactions` never returns an error for an event that predates
the cycle or comes from an agent without the assignment: it is stored for
audit and has no effect on the client. The app treats the usual `created` /
`duplicate` / `updated` statuses as synced.

#### 2.4.3 App-version headers

Sent on **every** request (login included) by `AppVersionInterceptor`
(`data/remote/interceptor/`), values from `BuildConfig`:

| Header | Value | Example |
|---|---|---|
| `X-App-Version-Code` | `BuildConfig.VERSION_CODE` (integer as string) | `12` |
| `X-App-Version-Name` | `BuildConfig.VERSION_NAME` | `1.1.0` |

The backend reads them on `GET /clients/assigned` and stores
`Agent.lastAppVersionCode / lastAppVersionName / lastSeenAt`. Builds ≤ 1.0.10
send neither header (the agent shows as "never reported").
`REASSIGN_MIN_APP_VERSION_CODE` (default `12`) is the first build with the
cycle reconciliation: the backend skips a reassignment
(`TARGET_AGENT_OUTDATED_APP`) when the target agent already worked the client
and runs an older build.

#### 2.4.4 Compatibility matrix

| App | Backend | Result |
|---|---|---|
| ≤ 1.0.10 | without bloque 1 | As before |
| ≤ 1.0.10 | with bloque 1 | Works: unknown field ignored, sees only its own data. Keeps local attempts/history if it gets a client back — prevented server-side by `TARGET_AGENT_OUTDATED_APP` |
| 1.1.0 | without bloque 1 | Works: `cycleStartedAt` absent → `null` → no dated sweep; attempts = server value, or `max` while a call is un-pushed. Headers ignored. The departed-client sweep (KI-04) is active regardless |
| 1.1.0 | with bloque 1 | Full behaviour |

---

## 3. Items NOT in scope for v1.0 backend

The mobile app does **not** require any of the following for v1.0.
They are listed for future coordination only:

- `MissedCallEntity` — device-only ledger of incoming calls the agent
  didn't answer. Never synced to backend by design (see
  `TELECOM_ARCHITECTURE.md` § 6.2).
- `GET /reports/agent/me?from=&to=` — for the personal-activity view
  on mobile (UX-1 in v1.1). Not part of v1.0 — deferred. **GATE-C.**
- Cross-agent dashboards / reports — admin panel concern, already
  spec'd in `calls-core/docs/MVP_OVERVIEW.md`.

---

## 4. Run / deploy / use checklist

### 4.1 Local backend (development)

```bash
cd /Users/yornel/projects/vortex/calls-core
npm install                 # if first run
npm run start:dev           # watches src/ and reloads
```

Default port (per Nest): 3000. Verify with
`curl http://localhost:3000/health` (the health endpoint exists at
`src/health/`).

### 4.2 Re-seed the dev DB

```bash
cd /Users/yornel/projects/vortex/calls-core
npm run seed
```

Creates:

- `admin@test.com / test1234`
- `agent1@test.com / test1234` (≈33% of the seeded clients)
- `agent2@test.com / test1234` (≈33% of the seeded clients)
- A pool of unassigned clients (≈34%)

Use `agent1@test.com / test1234` to log into the mobile app.

### 4.3 Production deploy (Railway)

`railway.json` triggers `npm run build` then `npm run start:prod` on
push to the deployed branch. The mobile app's manifest points to:

```
https://crediiz-core-production.up.railway.app/api/
```

After deploying the backend changes from this batch:

- ✅ No data migration needed — `direction` defaults to `OUTBOUND` for
  legacy records on read; writes get the field on save.
- ✅ Existing mobile installs keep working (DTO field is optional).
- ⚠️ If you want clean test data with the new schema, run `npm run seed`
  against the production DB carefully — **this drops collections**.

### 4.4 Mobile install (Tab A9+)

After the backend is live with these changes:

1. Bump the Android app — already up to date with the contract.
2. Build & install:
   ```bash
   cd /Users/yornel/projects/vortex/calls-agends
   ./gradlew :app:installDebug
   ```
   (or generate an APK via `./gradlew :app:assembleDebug` and sideload).
3. First launch flow:
   - Splash → Login (`agent1@test.com / test1234`).
   - Onboarding gate → grant 6 permissions + dialer role.
   - Clients tab → see assigned queue.
4. Local Room schema is at `version = 14` and upgrades through
   hand-written migrations (`data/local/db/Migrations.kt`). Room holds
   un-pushed rows, so **install over the existing app** (do not uninstall):
   a re-install wipes the device DB, including anything not yet synced.
   A build with a **lower** Room version than the one on the tablet does not
   open the database (it crashes instead of wiping it) — never ship one
   (`KNOWN_ISSUES.md` KI-06).

---

## 5. Process for changing the contract

When you need to add / change a field shared between mobile and backend:

1. **Document the desired change here** as a new sub-section under § 2.
2. **Backend first**: schema → DTO (optional + default) → service mapping → spec test → `npm run build` + `npx jest`.
3. **Mobile side**: domain model → DTO → mapper → repository if needed → `./gradlew :app:compileDebugKotlin`.
4. **Verify both sides build clean** before deploy.
5. **Deploy backend first**, then ship the mobile build. Backwards
   compatibility means old mobile clients still work during the rollout
   window.

The `direction` change in § 2.1 is the worked example — same pattern
applies to any future field.
