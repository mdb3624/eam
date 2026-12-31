# US-004: Ingest and Retain Raw Source Event

**Epic:** EPIC-02 Integration & Events
**Actor:** Sam Whitfield, System Administrator (owns the integration); benefits Maria Alvarez downstream
**Status:** REVIEW_PASSED
**Size:** M — 5 ACs
**Risk:** HIGH — accepts data from outside and feeds safety alarms
**Scope:** FULL_STACK

## User Story
As a **system administrator**, I want the **integration adapter to receive an event from the pilot source system and retain the original payload unmodified**, so that **every downstream decision can be traced back to exactly what the source system sent**.

## Acceptance Criteria (Gherkin)
```gherkin
Scenario: Raw payload is retained immutably
  Given the pilot source system sends an event
  When the Integration Gateway receives it
  Then the original payload is stored unmodified
  And a receipt timestamp and source message ID are recorded

Scenario: Duplicate delivery does not create a duplicate raw event
  Given an event with source message ID "MSG-1001" was already received
  When the same message is delivered again (retry)
  Then no duplicate raw event record is created

Scenario: Administrator can view raw event retention
  Given raw events have been received
  When the administrator opens the integration adapter screen
  Then the count and most recent receipt time are visible

Scenario: Delivery without a valid source key is rejected
  Given the source delivers events by HTTP POST with its own key
  When an event arrives with a missing or wrong key
  Then it is rejected and no raw event is stored

Scenario: Same message ID with different content
  Given an event with source message ID "MSG-1001" was already received
  When a different payload arrives with the same ID
  Then the first payload is kept unchanged
  And the conflicting copy is recorded as a conflict
```

## Edge Cases
- Malformed/unparseable payload — must still be retained (for forensic traceability) and flagged as invalid rather than silently dropped.

## INVEST Self-Check
- [x] Independent
- [x] Negotiable
- [x] Valuable — this is the platform's core differentiator per BRD §2 ("retains original inbound events... creates a traceable operational history").
- [x] Estimable
- [x] Small — scoped to one adapter, one source system per MVP boundary.
- [x] Testable

## Field Contract Table
**Scope:** FULL_STACK

| UI Field | API Param | DB Column | Type | Required |
|---|---|---|---|---|
| Integration adapter status (admin screen) | `sourceId` | `integration_sources.source_id` | String(50) | Yes |
| Raw event count | `eventCount` | derived: `count(raw_events)` | integer | Yes (0 when none) |
| Last receipt time | `lastReceivedAt` | derived: `max(raw_events.received_at)` | ISO-8601 timestamp | No (null when none) |
| N/A (backend only: source auth) | header `X-Source-Key` | `integration_sources.key_hash` | String, secret | Yes |
| N/A (backend only: retention, AC 1) | request body | `raw_events.payload` | bytes | Yes |
| N/A (backend only: AC 1, 2) | body `messageId` | `raw_events.message_id` | String(200) | No (absent only when invalid) |
| N/A (backend only: edge case) | response `status` | `raw_events.parse_status` | enum: RECEIVED, INVALID | Yes |
| N/A (backend only: AC 5) | response `status` = CONFLICT | `raw_event_conflicts.payload` | bytes | Yes |

**BA sign-off:** [x] Mike Barnes — ACs approved 2026-12-28
**ARCH sign-off:** [x] ARCHITECT, 2026-12-28
**HFD sign-off:** [x] HFD, 2026-12-28 (docs/design/US-004/)

## Decision Log
- Which single source system provides the pilot feed is an open decision per `MVP_Scope_Definition.md` §11 — not yet resolved. This story is written source-agnostic; the adapter's specific protocol is an ARCH/CODER concern once the source system is confirmed.
- 2026-12-28 (owner, Slice 01): Source is SCADA-PILOT (decided 2026-11-12), delivered by HTTP POST with a per-source key.
- 2026-12-28 (owner, Slice 01): Same message ID with different content: keep the first, record the conflict.

## Architect Design (ARCHITECT, 2026-12-28)

Status: SIGNED (ARCHITECT, 2026-12-28). Both Tier A questions decided by the owner.

### Schema (`V20261228_0900__Create_ingestion.sql`)

| Table | Columns |
|---|---|
| `integration_sources` | `id` UUID PK; `tenant_id` UUID NOT NULL FK tenants; `source_id` VARCHAR(50) NOT NULL; `key_hash` VARCHAR(64) NOT NULL UNIQUE (SHA-256 hex); `created_at`, `updated_at`, `deleted_at` TIMESTAMPTZ. Unique `(tenant_id, source_id)` WHERE `deleted_at IS NULL`; unique `(tenant_id, id)` |
| `raw_events` | `id` UUID PK; `tenant_id` UUID NOT NULL; `source_fk` UUID NOT NULL, FK `(tenant_id, source_fk)`; `message_id` VARCHAR(200); `payload` BYTEA NOT NULL; `payload_sha256` VARCHAR(64) NOT NULL; `parse_status` VARCHAR(10) NOT NULL CHECK (RECEIVED, INVALID); `received_at` TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(); `deleted_at`. Unique `(tenant_id, source_fk, message_id)` WHERE `message_id IS NOT NULL`; unique `(tenant_id, source_fk, payload_sha256)` WHERE `message_id IS NULL`; unique `(tenant_id, id)` |
| `raw_event_conflicts` | `id` UUID PK; `tenant_id` UUID NOT NULL; `raw_event_id` UUID NOT NULL, FK `(tenant_id, raw_event_id)`; `payload` BYTEA NOT NULL; `payload_sha256` VARCHAR(64) NOT NULL; `received_at`; `deleted_at`. Unique `(tenant_id, raw_event_id, payload_sha256)` |

```mermaid
erDiagram
  tenants ||--o{ integration_sources : owns
  integration_sources ||--o{ raw_events : receives
  raw_events ||--o{ raw_event_conflicts : "conflicting copies"
```

**RLS and grants**
- All three tables: RLS enabled, fail-closed tenant policy for `eam_runtime`, index on `(tenant_id, deleted_at)`.
- `integration_sources`: `eam_runtime` gets SELECT, INSERT, UPDATE.
- `raw_events`, `raw_event_conflicts`: SELECT, INSERT only. No UPDATE, which departs from the migration default on purpose (AC 1 immutability). A trigger also rejects UPDATE and DELETE for every role.
- `eam_login_lookup`: column-level SELECT on `integration_sources(id, tenant_id, key_hash, deleted_at)` plus a SELECT-only policy. ARCHITECT sign-off for this widening is part of this design.

### Ingest flow

`POST /api/v1/ingest/events`, one event per request, header `X-Source-Key`, any content type, body read as bytes. `permitAll` in Spring Security; the ingest service authenticates the key.

```mermaid
flowchart TD
  A[POST] --> S{body over 64 KB?}
  S -- yes --> T[413, not stored]
  S -- no --> K{hash of key matches an active source?}
  K -- no --> U[401, nothing stored]
  K -- yes --> B[bind tenant, start transaction]
  B --> P[parse: JSON object with string messageId of 1 to 200 chars]
  P --> I[insert ON CONFLICT DO NOTHING]
  I -- inserted --> C[201 RECEIVED or INVALID]
  I -- exists, same hash --> D[200 DUPLICATE]
  I -- exists, different hash --> E[store conflict, 200 CONFLICT]
  E --> F[finally: clear tenant]
```

- Response: `{ "rawEventId": uuid, "status": "RECEIVED|INVALID|DUPLICATE|CONFLICT" }`. Error bodies use `ApiError`.
- A retried conflicting copy adds no second conflict row.
- INVALID means US-004 cannot read an envelope. Bad field values in a readable envelope (for example a bad `ts`) are flagged by US-005.
- The key, its hash and payloads are never logged.

### Source provisioning
`eam.ingest.source.source-id`, `.tenant-id`, `.key` (env `EAM_SCADA_SOURCE_ID`, `EAM_SCADA_TENANT_ID`, `EAM_SCADA_KEY`). On startup, if all are set, the source is inserted or its hash updated (rotation). Key shorter than 32 characters fails startup. Unknown tenant logs a warning and changes nothing. A source id over 50 characters fails startup. Provisioning is one transaction, one instance at a time, and logs each key it disables. Unset means no source, so every delivery is 401: at startup every key other than the configured one is disabled, and the source and its events stay. A revoked (soft-deleted) source is never revived; its key needs replacing. (Disable and never-revive rules approved by the owner, 2026-12-28.)

### Status API
`GET /api/v1/integration/status`, `@PreAuthorize` SYSTEM_ADMIN. Returns `[{ "sourceId", "eventCount", "lastReceivedAt" }]` for the caller's tenant.

### Domain model (`com.eam.ingest`)
`IngestController`, `IngestService` (auth and tenant binding), `RawEventRecorder` (`@Transactional` insert, duplicate and conflict rules), `IntegrationSourceLookup` (lookup pool, template built inline), `SourceProvisioner`, `IntegrationStatusController`. SQL runs through `JdbcTemplate` on the runtime pool; there are no repository classes (names corrected after review, 2026-12-28).

### Validation
| Field | Rule |
|---|---|
| body | 1 byte to 64 KB; empty is 400 and not stored |
| `messageId` | string, 1 to 200 characters, else stored as INVALID with null `message_id` |
| `X-Source-Key` | required; compared by SHA-256 hash |

### Platform reuse
No existing ingestion code or story delivers this. US-005 reads `raw_events`. US-022 extends the status screen.

### Frontend
The `/admin` route (SYSTEM_ADMIN) replaces its placeholder with the integration adapter screen.
- state:loading
- state:no-source
- state:no-events
- state:events-received
- state:load-error
- state:access-denied
- state:session-expired

### Tier A decisions (owner, 2026-12-28)
1. Rate limit: none for the pilot. A new story adds one before any real utility feed.
2. Raw payload retention: keep indefinitely, no purge.

## Files in Scope

backend/src/main/resources/db/migration/V20261228_0900__Create_ingestion.sql
backend/src/main/resources/application.yml
backend/src/main/java/com/eam/ingest/**
backend/src/main/java/com/eam/config/SecurityConfig.java
backend/src/main/java/com/eam/config/LoginLookupDataSourceConfig.java
backend/src/test/java/com/eam/ingest/**
backend/src/test/java/com/eam/support/**
backend/src/test/java/com/eam/db/**
backend/src/test/resources/**
frontend/src/pages/**
frontend/src/api/**
frontend/src/components/**
frontend/src/styles/**
frontend/src/test/**
frontend/src/App.tsx
frontend/src/App.test.tsx
scripts/fixtures/send-scada-mock.mjs
.env.example
docker-compose.dev.yml
docker-compose.test.yml
ARCHITECTURE.md
docs/design/US-004/**
scripts/visual-check/capture.mjs

## Implementation Evidence (CODER, 2026-12-28)

- Backend `mvnw clean verify`: 34 unit, 111 integration, 0 failures, 2 opt-in skips. Branch coverage 95.2%.
- CHG-010 and CHG-011 fixed, tests seen failing first. CHG-012 moved to US-022.
- Frontend: lint clean, 86 tests, build ok. The 4 new screen tests fail with the screen unwired.
- Review rework (REVIEWER KICK_BACK, 8 findings), each test seen failing first:
  - 1: isolation and immutability tests for `integration_sources` and `raw_event_conflicts`; 3 fail with the protection removed.
  - 2: multipart parsing off (`application.yml`); real-server test across six content types.
  - 3: error dispatch permitted (`SecurityConfig`); a server fault is 500, not 401.
  - 4, 5: provisioning keeps only the configured key working and never revives a revoked source.
  - 6: message IDs with an unpaired surrogate are INVALID.
  - 7: the loading test asserts the loading state; it fails with the indicator removed.
  - 8: design names corrected.
- Live, unmocked (app on 9192, source from `EAM_SCADA_TENANT_ID` and `EAM_SCADA_KEY`): `send-scada-mock.mjs` returned `{ RECEIVED: 52, DUPLICATE: 1, CONFLICT: 1 }`.
- Smoke: real login, adapter screen shows 52, Assets opens, sign out. One console error: `/favicon.ico` 404, on every page since US-001 (CHG-009).
- Visual: 28 shots captured and viewed; `check-visual-evidence.mjs --story US-004` OK.
- The mock feed's out-of-order row reuses a message ID, so it lands as the CONFLICT. US-005 gives it a new ID (Slice 01 packet).
