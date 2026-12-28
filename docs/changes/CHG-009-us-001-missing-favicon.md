# CHG-009: No favicon, so every page logs a 404

**Raised:** 2026-12-28
**Origin:** US-001 (app shell). Found during the US-004 smoke test, 2026-12-28.
**Root Cause:** `frontend/index.html` declares no icon and there is no `frontend/public/favicon.ico`.
**Impact:** One console error on every page. Cosmetic, but the Integration Smoke Test Gate forbids any 4xx.
**Options:** A) add an inline icon link in `index.html` as its own small change. B) leave it.
**Recommendation:** A.
**Decision (owner, 2026-12-28):** A, as its own change.
**Status:** CHG-009 FIXED (inline icon in `index.html`).
