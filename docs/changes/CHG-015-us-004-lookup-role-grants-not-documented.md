## CHG-015: Database role docs omit the new `eam_login_lookup` grant

**Original Story:** US-004
**Discovered By:** REVIEWER on 2026-12-31
**Root Cause:** US-004 granted `eam_login_lookup` columns on `integration_sources`. The roles table in `ARCHITECTURE.md` and the Pre-Auth Lookup Role section of `.claude/rules/postgres-native.md` still list only `users`. The Ingestion section of `ARCHITECTURE.md` does describe the grant.
**Technical Blocker:** None. Documentation only. A reader of the rules would believe the pre-auth role cannot read `integration_sources`.

**Options:**
1. Add the grant to both places (ARCHITECT owns `ARCHITECTURE.md`).
2. Accept and close.

**Recommendation:** 1, inside US-004.

**Status:** CHG-015 OPEN (awaiting decision)
**Assign to:** LIBRARIAN
