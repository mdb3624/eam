# Slice 01 approval packet

**Status:** all six decisions answered "A" on 2026-12-28. Stories updated. Gate 1 approved 2026-12-28.

## The outcome

> A simulated SCADA event shows up as an alarm on the right asset.

**Demo:** send the mock feed (`docs/fixtures/scada-pilot/`). An operator sees a critical alarm on TX-4587. A retry creates nothing new. An unknown tag is visibly unresolved.

## Stories, in order

| # | Story | What you get | Change from the draft |
|---|---|---|---|
| 1 | US-004 Ingest raw event | Original payload kept, duplicates ignored, adapter status screen | None |
| 2 | US-005 Normalize | One event shape, bad rows flagged | None |
| 3 | US-006 Map source ID | Tag resolves to asset, unknown tags queue | Manual resolution moves out (decision 1) |
| 4 | US-009 Alarm and severity | Alarm console | "Immediately" gets a number (decision 5) |

## Decisions (answer each: A, B or your own)

**1. Audit trail: now or next slice? (Tier A: compliance)**
US-006 scenario 3 (a user resolves a mapping) needs the audit trail from US-003.
- **A (recommended):** move scenario 3 to the next slice, with US-003. Mappings are seeded. US-006 gets a replacement third AC: "an unmapped identifier is listed in the reconciliation queue for the administrator."
- **B:** build US-003 first. Adds a story to this slice. Its first AC edits an asset, and US-002 built read endpoints only, so it needs rewriting too.

**2. Critical event with an unknown asset (Tier A: safety of operations)**
The draft says "held or flagged". Held means an operator may see nothing.
- **A (recommended):** show it on the console as "Asset unknown" with the source tag. No asset link.
- **B:** hold it. It appears only in the reconciliation queue.

**3. Severity rules**
- **A (recommended):** computed by us from type and value. Breaker trip = critical. Temperature 105 C or more = critical, 100 to under 105 = warning, below 100 = info. Comms loss = major.
- **B:** trust the severity the source sends.

**4. How the feed arrives (security)**
- **A (recommended):** HTTP POST with a per-source key.
- **B:** the adapter reads a dropped file. Less to secure, weaker demo.

**5. "Operator sees the alarm immediately"**
- **A (recommended):** on the open console within 10 seconds, no manual refresh.
- **B:** on next page load.

**6. Same message ID, different content**
- **A (recommended):** keep the first, record that a conflicting copy arrived.
- **B:** ignore it silently, as a plain retry.

## Fix needed in the mock feed

The "out-of-order" row reuses an earlier message ID. Deduplication drops it, so event-time ordering is never tested. US-005 should give it a new ID.

## Cut from this slice

| Stories | Why |
|---|---|
| US-003 audit | Next slice (if 1 = A) |
| US-007, 008 map | Demo needs no map |
| US-010 acknowledge and close | Alarm only has to appear |
| US-011 to 022 | Incidents, work orders, mobile, closure |
| US-023 to 025 census and substation | Not on this path |

No new roles, hooks or harness work.

## To approve

1. Reply with your six answers, or "all A".
2. BA updates the four stories, replaces the pre-ticked sign-off lines with real ones, and records Gate 1 after you confirm the final ACs.
3. You set `bike-method-phase: 2` in the sprint-run skill, if you want one stop per story.

**Pass test:** ACs approved within 48 hours, one story DONE within two weeks of approval.
