# US-026: Resolve an Unmapped Source Identifier

**Epic:** EPIC-02 Integration & Events
**Actor:** Sam Whitfield, System Administrator
**Status:** DRAFT — awaiting story owner approval
**Size:** S — 3 ACs, one persona
**Risk:** HIGH — audit trail, and a wrong mapping puts alarms on the wrong asset
**Scope:** FULL_STACK

## User Story
As a **system administrator**, I want to **map an unresolved source identifier to the right asset**, so that **later events show against the real asset record**.

## Acceptance Criteria (Gherkin)
```gherkin
Scenario: Administrator resolves a reconciliation task
  Given a reconciliation task exists for "RTU-9999"
  When an authorized user maps it to canonical Asset ID "TX-5000"
  Then the mapping is saved with an effective date

Scenario: The mapping decision is audited
  Given an authorized user saved a mapping
  When the audit trail is searched for that asset
  Then it shows who made the decision and when

Scenario: Conflicting mapping is surfaced
  Given another source identifier already claims "TX-5000"
  When a user tries to map "RTU-9999" to it
  Then the conflict is shown and the existing mapping is not overwritten
```

## Dependencies
- US-003 (audit trail) and US-006 (reconciliation queue).

## Field Contract Table
**Scope:** FULL_STACK

| UI Field | API Param | DB Column | Type | Required |
|---|---|---|---|---|
| Reconciliation resolution action | *(ARCH to fill)* | | | |

**BA sign-off:** [ ] Mike Barnes — pending story-owner approval of ACs

## Decision Log
- 2026-12-28: split from US-006 scenario 3 (Slice 01).
