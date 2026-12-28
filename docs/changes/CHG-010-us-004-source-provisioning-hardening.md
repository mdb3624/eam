## CHG-010: Source provisioning can stop the working key, silently

**Original Story:** US-004
**Discovered By:** REVIEWER on 2026-12-28
**Root Cause:** `SourceProvisioner` disables other keys in separate transactions before the upsert, validates only key length, and has no guard against a second instance. The disable-all-other-keys rule was written into the signed design during rework and has not been ratified.
**Technical Blocker:** None. Observed by probe:
- A source id over 50 characters disables the working key, then fails startup.
- A tenant id that does not exist disables the working key (one WARN that names the tenant only).
- No log line records that a key was disabled. Unset key and blank source id stop every delivery with no cause on record.
- Two instances provisioning a new source at once: one fails startup with `DuplicateKeyException` (19 of 40 starts). A restart succeeds.
- Any instance started on the same database without the three variables disables the pilot key.

**Options:**
1. Validate source id and tenant before disabling anything, run disable and upsert in one unit of work, log each disabled source, tolerate the insert race.
2. Replace startup disabling with an explicit revoke operation.

**Recommendation:** 1 before any real utility feed; owner or ARCHITECT confirms the disable rule.

**Decision (owner, 2026-12-28):** option 1, inside US-004. The disable rule and the never-revive rule are approved, including that an instance started without the three variables disables the key.
**Fix:** source id and tenant are checked before anything changes; disable and upsert are one transaction under an advisory lock; each disabled source is logged. Tests in `SourceProvisionerIT`.

**Status:** CHG-010 CLOSED, fixed in US-004 and verified by REVIEWER 2026-12-28
**Assign to:** LIBRARIAN
