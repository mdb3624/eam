## CHG-013: "Disabled the key" is logged before the change commits

**Original Story:** US-004
**Discovered By:** REVIEWER on 2026-12-28
**Root Cause:** `SourceProvisioner.disableKeysExcept` logs inside the transaction.
**Technical Blocker:** None. If a later step fails, the disable is rolled back but the log still says the key was disabled. Startup also fails with the real error, so the key state is right and only the log line is wrong.

**Options:**
1. Log after the commit.
2. Accept and close.

**Recommendation:** 1 with the next change to `SourceProvisioner`.

**Status:** CHG-013 OPEN (awaiting decision)
**Assign to:** LIBRARIAN
