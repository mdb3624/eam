# US-009: Alarm Creation and Severity Classification

**Epic:** EPIC-04 Alarm & Incident
**Actor:** Maria Alvarez, Control-Center Operator
**Status:** READY_FOR_DESIGN
**Size:** M — 4 ACs
**Risk:** HIGH — safety and operational consequences
**Scope:** FULL_STACK

## User Story
As a **control-center operator**, I want a **normalized event to automatically generate an alarm with a rule-based severity**, so that **I can prioritize my attention without manually triaging every raw event**.

## Acceptance Criteria (Gherkin)
```gherkin
Scenario: Critical event generates a critical alarm
  Given a normalized event is a breaker trip, or a temperature of 105 C or more
  And the event's asset identity is verified (US-006)
  When alarm classification runs
  Then a critical alarm is created and linked to the asset

Scenario: Non-critical event generates a lower-severity alarm
  Given a normalized event does not meet critical criteria
  When alarm classification runs
  Then a temperature from 100 C to under 105 C is "warning"
  And a temperature below 100 C is "info"
  And a communications loss is "major"
  And the severity sent by the source does not decide the result

Scenario: Operator sees the alarm on the console immediately
  Given a new alarm has been created
  When the operator has the Alarm console open
  Then the alarm appears within 10 seconds without a manual refresh
  And it shows its severity and linked asset

Scenario: Event with an unresolved asset is still visible
  Given a normalized event references an unmapped source identifier
  When alarm classification runs
  Then the alarm appears on the console as "Asset unknown" with the source identifier
  And it is not linked to any asset
```

## Edge Cases
- Event whose asset identity is unresolved (reconciliation task pending, US-006) — the alarm is shown as "Asset unknown", never silently linked to the wrong asset.

## INVEST Self-Check
- [x] Independent
- [x] Negotiable
- [x] Valuable — directly implements BRD §18 business rule: "IF critical internal-fault event is received AND asset identity is verified → create critical alarm and incident."
- [x] Estimable
- [x] Small — one configured severity rule per MVP boundary (`MVP_Scope_Definition.md` §3.3).
- [x] Testable

## Field Contract Table
**Scope:** FULL_STACK

| UI Field | API Param | DB Column | Type | Required |
|---|---|---|---|---|
| Alarm console row (severity, asset, time) | *(ARCH to fill)* | | | |

**BA sign-off:** [x] Mike Barnes — ACs approved 2026-12-28

## Decision Log
- Initial event types and severity rule are an open decision per `Business_Requirements_v1.md` §29 — this story assumes at least one critical-fault rule is configured before build; exact rule content is an ARCH/BA follow-up once the pilot source system is confirmed.
- 2026-12-28 (owner, Slice 01): Severity is computed by the platform from event type and value.
- 2026-12-28 (owner, Slice 01): Unresolved asset: shown as "Asset unknown", not held. Applies to every severity.
- 2026-12-28 (owner, Slice 01): "Immediately" means within 10 seconds on an open console.
