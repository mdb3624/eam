# CHG-014: Stale-evidence check ignores frontend files outside `src/`

**Raised:** 2026-12-29
**Origin:** US-004 REVIEWER, reviewing the CHG-009 fix.
**Root Cause:** `scripts/visual-check/check-visual-evidence.mjs` dates the latest frontend change from `frontend/src` only.
**Impact:** A change to `frontend/index.html` or `vite.config.ts` can alter what renders without marking screenshots stale. The CHG-009 change (icon link only) does not affect them. Low.
**Options:** A) include `frontend/index.html` and the build config in the stale check. B) leave it.
**Recommendation:** A.
**Status:** CHG-014 OPEN (awaiting decision)
**Assign to:** LIBRARIAN
