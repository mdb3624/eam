## CHG-012: A disabled or replaced source is not handled on screen or in duplicate detection

**Original Story:** US-004
**Discovered By:** REVIEWER on 2026-12-28
**Root Cause:** Duplicate detection and the status query are keyed on the source row. The status response does not say whether a source has a working key.
**Technical Blocker:** None.
- A source whose key is disabled still shows a normal card. Nothing tells the administrator that deliveries are rejected.
- After a source is revoked and given a new key (also after a source id or tenant change), a redelivery of `MSG-1001` is stored as a new raw event.
- A revoked source's retained events no longer appear on the screen.

**Options:**
1. Show key state on the status screen (fits US-022) and decide whether duplicate detection spans replaced sources.
2. Accept for the pilot and document it.

**Recommendation:** 1.

**Decision (owner, 2026-12-28):** move to US-022, which extends the status screen. US-004 carries no open work from this ticket.

**Status:** CHG-012 MOVED to US-022
**Assign to:** LIBRARIAN
