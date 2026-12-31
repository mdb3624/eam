## CHG-011: Ingest answers 406 after storing the event

**Original Story:** US-004
**Discovered By:** REVIEWER on 2026-12-28
**Root Cause:** `IngestController.receive` leaves the response type to content negotiation, which runs after the event is committed.
**Technical Blocker:** None. A sender with `Accept: text/xml` (or an unreadable Accept header) gets 406 with an empty body although the event is stored, so it sees a failure and may retry without end.

**Options:**
1. Always answer JSON on this endpoint, with a real-server test.
2. Document that senders must accept JSON.

**Recommendation:** 1.

**Decision (owner, 2026-12-28):** option 1, inside US-004.
**Fix:** the ingest endpoint and its errors always answer JSON. Real-server test in `IngestServerIT`.

**Status:** CHG-011 CLOSED, fixed in US-004 and verified by REVIEWER 2026-12-28
**Assign to:** LIBRARIAN
