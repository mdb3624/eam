# INF-008: Stale-evidence check covers every frontend input that can change what renders

**Type:** Infrastructure / gap in the Visual Evidence Gate
**Raised by:** CHG-014 (US-004 REVIEWER, 2026-12-29). Moved here by the project owner on 2026-12-31.
**Status:** DRAFT, not scheduled, no code written
**Related:** CHG-014, INF-005, INF-006

## Problem

`scripts/visual-check/check-visual-evidence.mjs` dates the latest frontend change from `frontend/src` only. A change to `frontend/index.html` or `vite.config.ts` can alter what renders without marking screenshots stale.

## Acceptance Criteria

1. A change to `frontend/index.html` or `frontend/vite.config.ts` after capture marks evidence stale, committed or not.
2. A change to a frontend file that cannot affect what renders (for example a README) does not.
3. DONE stories stay exempt as in INF-005.
4. Each case has a test in `check-visual-evidence.test.mjs` that fails on the old script.
5. `docs/standards/Definition_of_Done.md` names the watched paths.
