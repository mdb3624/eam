# US-006: Map Source Asset Identifier to Canonical Asset ID

**Epic:** EPIC-02 Integration & Events
**Actor:** Maria Alvarez, Control-Center Operator; reconciliation reviewed by Sam Whitfield, System Administrator
**Status:** READY_FOR_DESIGN
**Size:** S — 3 ACs, one persona
**Risk:** HIGH — wrong mapping puts an alarm on the wrong asset
**Scope:** FULL_STACK

## User Story
As a **control-center operator**, I want the **event's source-system asset identifier automatically resolved to the platform's canonical Asset ID**, so that **I see the alarm against the real asset record, not a raw source code**.

## Acceptance Criteria (Gherkin)
```gherkin
Scenario: Known source identifier resolves cleanly
  Given source system "SCADA-PILOT" identifier "RTU-2231" is mapped to canonical Asset ID "TX-4587"
  When a normalized event references "RTU-2231"
  Then the event is linked to canonical asset "TX-4587"

Scenario: Unmapped source identifier creates a reconciliation task
  Given no mapping exists for source identifier "RTU-9999"
  When a normalized event references "RTU-9999"
  Then a reconciliation task is created
  And the event is not silently linked to an incorrect asset

Scenario: Unmapped identifier is listed for the administrator
  Given a reconciliation task exists for "RTU-9999"
  When the administrator opens the reconciliation queue
  Then "RTU-9999" is listed as unresolved
```

## Edge Cases
- Conflicting mapping (two source identifiers claim the same canonical asset) — must be surfaced as a conflict, never silently overwritten (BRD §8.4: "never silently overwrite authoritative information without a configured rule and audit record").

## INVEST Self-Check
- [x] Independent
- [x] Negotiable
- [x] Valuable — this is the MVP's stated identity-mapping success metric ("percentage of events that resolve to the correct canonical asset without a manual reconciliation task," `MVP_Scope_Definition.md` §10).
- [x] Estimable
- [x] Small — single source system per MVP boundary.
- [x] Testable

## Field Contract Table
**Scope:** FULL_STACK

| UI Field | API Param | DB Column | Type | Required |
|---|---|---|---|---|
| Reconciliation queue list (source ID, candidate assets) | *(ARCH to fill)* | | | |

**BA sign-off:** [x] Mike Barnes — ACs approved 2026-12-28

## Decision Log
- 2026-12-28 (owner, Slice 01): Mappings are seeded. Manual resolution and its audit record moved to US-026, which follows US-003.
