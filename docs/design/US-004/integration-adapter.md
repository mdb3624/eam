# US-004 HFD Design: Integration Adapter Status

Status: READY_FOR_CODER (2026-12-28). Style guide v1 (`docs/standards/style-guide.md`), tokens in `frontend/src/styles/tokens.css`.
Inputs: US-004 ACs (approved 2026-12-28), Architect Design and Field Contract Table (signed 2026-12-28).
Scope: display only. No API or schema decisions are made here.

## Navigation
`/admin` (SYSTEM_ADMIN home, nav label "Administration") now renders this screen instead of the placeholder. No new nav item. No new controls, so no new test ids for interaction.

## Screen

```
SYSTEM ADMINISTRATOR
Integration adapter
+-----------------------------------------+
| SCADA-PILOT                             |
| Events received      Last received      |
| 54                   2026-12-28 14:03:25|
+-----------------------------------------+
```

- AC 3 mapping: "count" is Events received; "most recent receipt time" is Last received.
- One card per source (`.card`, max width 560px). Source ID in mono as the card heading (`--fs-lg`).
- Count and time form a two-column `dl`, count first (it answers "is anything arriving", then "how recently"). Labels `.label`; count `--fs-xl`; time mono, browser local time, `YYYY-MM-DD HH:mm:ss`, in a `<time datetime>` element.
- Below 480px the two columns stack.
- Test ids for assertions: `screen-admin`, `adapter-source`, `adapter-event-count`, `adapter-last-received`, `adapter-empty`.

## States
| State | Display |
|---|---|
| state:loading | Existing `Loading` (`role="status"`) |
| state:events-received | Card as above |
| state:no-events | Count `0`; Last received "No events received yet" in muted text |
| state:no-source | Card text: "No source is configured. Deliveries are rejected until one is set up." |
| state:load-error | Error banner (`.banner`, `role="alert"`, bold "Error:"), message from the API or the generic one |
| state:access-denied | Existing Access denied card for any other role on `/admin` |
| state:session-expired | Existing behavior: sign-in screen with "Your session expired. Sign in again." |

## Accessibility and interaction
No inputs or buttons on this screen, so no hover, focus or disabled states beyond the shell. Headings are h1 then h2. Contrast uses existing tokens only. No new tokens.

## Capture fixtures
Tokens: `admin` (tenant with source SCADA-PILOT and events), `adminempty` (source, no events), `adminnone` (no source), `operator`, `expired`. Loading and load error need the status call held or failed: a shot may carry `"route": {"url": "**/api/v1/integration/status", "status": 500}` or `{"url": ..., "hang": true}` (added to `capture.mjs` in this story).
