# Sprint Log — eam

Owned by LIBRARIAN. Append-only decision/status log.

## 2026-09-25 — MVP Backlog Created

- **Action:** Created 5 personas (`docs/product/Personas.md`) and 22 user stories (`docs/project/stories/US-001` through `US-022`) covering the MVP reference workflow, sourced from `docs/requirements/` (BRD v1.0, MVP Scope and Delivery Baseline, MVP Scope Definition).
- **Status:** All 22 stories are `DRAFT`. None have story-owner (Mike Barnes) approval of Acceptance Criteria yet, so none are `READY_FOR_DESIGN`. No ARCHITECT/CODER work should start against them until that approval happens per the BA Governance Gate.
- **Open decisions blocking full readiness (see individual story Decision Logs and `MVP_Scope_Definition.md` §11):**
  - Pilot source system for the single integration adapter (US-004, US-009, US-011, US-013).
  - Notification channel — email or SMS (US-016).
  - Target mobile platform(s) (US-017).
  - Initial event types / severity and emergency-work-order rule content (US-009, US-011, US-013).
- **Not created:** Sprint assignments/points — no sprint has been planned yet; this log currently reflects backlog creation only.

## 2026-09-25 — Fast-Track Exception Adopted as Standard Pattern

- **Decision:** The Fast-Track exception (PR #1, PR #2) is now the standard, permanent pattern for resolving cosmetic-only ambiguities — UI copy wording, field/display labels, formatting/rounding of a display value — without a full CHG-### ticket. It is defined identically in `CLAUDE.md` (Sequential Lock Protocol, item 5) and in `docs/roles/BUSINESS_ANALYST.md`, `ARCHITECT.md`, `HUMAN_FACTORS_DESIGNER.md`, `CODER.md`, `REVIEWER.md`, and `LIBRARIAN.md`.
- **Boundary (non-negotiable):** Fast-Track never applies to AC pass/fail criteria, schema/contract shape, or business/compliance/money logic. Anything in that category is a CHG-### escalation to LIBRARIAN as before — a Fast-Track note covering a structural issue is a Sequential Lock violation, not a valid exception, and REVIEWER must reject it regardless of the inline note.
- **Traceability requirement:** Every Fast-Track use must produce a `[FAST-TRACK]` entry in the Technical Debt Ledger (or the story's own file) — LIBRARIAN logs this even when no CHG-### ticket exists, so the decision remains auditable.
- **Reference:** `docs/project/RACI_Design_Flow.md` reflects this pattern in its Fast-Track rows for BA, ARCHITECT, HFD, and CODER.

## 2026-10-20 — Gate 1: US-001 and US-002 ACs Approved

- **Action:** Story owner (Mike Barnes) approved the ACs of US-001 and US-002 as written. Both move DRAFT → READY_FOR_DESIGN.
- **Build order decision:** US-001 first, then US-002. US-002 needs a tenant bound to web requests, which only US-001 provides.
- **US-001 scoping decisions:** stateless JWT access token (no refresh tokens yet); email is globally unique, so login finds the tenant from the email via `eam_login_lookup`; users are created by seed/test fixtures only (no admin create-user endpoint, to be storied later).
- **US-002 scoping decisions:** assets modeled as one self-referencing table (`asset_type` + `parent_id`) covering substation, feeder and transformer; the tenant is the utility, so no utility row; FULL_STACK, HFD included.
- **Branching:** scaffold is not on `main` yet; feature branches are cut from `chore/story-scope-guard-and-sprint-backlog`, which sits on `chore/quality-gates`.

## 2026-10-27 — US-001 REVIEW_PASSED

- **Action:** REVIEWER audited US-001 in a separate session. First verdict KICK_BACK (`OTHER`): the branch was not on origin, so CI could not be verified. Branch pushed; CI run 40553689502 green (Visual Evidence Gate, Backend build and verify, Frontend lint/test/build). REVIEWER PASS and VISUAL PASS are both in `gate_log.csv`. US-001 moves CODE_REVIEW → REVIEW_PASSED.
- **Evidence:** backend 34 unit + 31 integration, 0 failures, branch coverage about 92.9% (floor 65%, target 80%); frontend 41 tests, lint clean; all 14 screenshots opened.
- **Not yet DONE:** DONE needs the PR merged (merge state to be verified, not assumed), the Librarian Sign-Off section, and `check-visual-evidence.mjs --story US-001 --level 2` pasted in.
- **Carried to US-019 (BA to add at its Gate 1):** "no loss of unsaved form data on session expiry". No forms exist yet, so nothing to fix in US-001.
- **Open, owner decision:** scope drift. Files changed after the story's scope guard that are not in Files in Scope: `DataSourceIsolationIT`, `scripts/visual-check/*`, `.claude/hooks/visual-evidence-guard.sh`, `.claude/settings.json`, `.claude/rules/*`, root `CLAUDE.md`, `docs/roles/*`, `docs/standards/*`, the US-002 story doc, and US-001 evidence files. Mostly harness and governance work. Options: amend the story's Files in Scope, or file an INF ticket.
- **Debt:** frontend coverage tool (`@vitest/coverage-v8`) not installed, so frontend coverage is unmeasured. No screenshot of the session-expired banner. Scope-guard hook wrote no `CODER_SCOPE` rows for the out-of-scope files; check the hook.
- **Known and documented:** a disabled user keeps a valid token until expiry; no rate limiting.

## 2026-10-27 — US-001 DONE

- **Action:** PR #7 merged to `main` (merge commit 5b90e2c, verified on GitHub). Level 2 visual evidence check passed on `main`. Librarian Sign-Off appended to the story file. US-001 moves REVIEW_PASSED → DONE.
- **Unblocks:** US-002 (needs the tenant bound to web requests from US-001). Next gate: ARCHITECT design.
- **Still open from the REVIEWER pass:** scope drift decision (amend Files in Scope or INF ticket), session-expiry clause carried to US-019, frontend coverage tool missing, scope-guard hook wrote no CODER_SCOPE rows for out-of-scope files.
- **Process note:** this close-out is a follow-up commit after merge, not in the code PR, because DONE requires a verified merge. The LIBRARIAN rule says close-out ships in the same PR as the code, so for DONE-after-merge stories there is a tension to resolve in the role docs.

## 2026-10-27 — INF-001: US-001 scope drift resolved

- **Decision:** file an INF ticket, do not amend US-001's Files in Scope. US-001 is DONE and merged, and the 20 out-of-scope files are harness and governance work, not login.
- **Root cause of the silent guard:** `ARCHITECT.md` says one path per line; the scope-guard hook only read `- ` bullets, so it saw an empty scope on US-001 and never logged a `CODER_SCOPE` row. The hook now reads both formats and always allows the story's evidence directory.
- **Evidence:** `scripts/scope-guard/test.sh`, 14 cases pass; against the previous hook 4 fail.
- **Record:** `docs/changes/INF-001-us-001-harness-and-governance-drift.md`. The "Open, owner decision" scope-drift item in the 2026-10-27 US-001 entry is closed.

## 2026-11-03 - INF-002 applied, CHG-001 to CHG-006 filed

- **Owner rule:** no debt carried. Debt found before a story's design is approved is fixed in the story. After design approval it is a CHG-### routed to LIBRARIAN. A change to approved ACs is always a CHG-###. Tier A gaps go to the owner.
- **Why:** US-001 reached DONE with five known gaps. REVIEWER.md allowed "Approve but flag" and LIBRARIAN.md said to log debt silently. Both are replaced.
- **INF-002 applied (pending REVIEWER and merge):** REVIEWER, LIBRARIAN, ARCHITECT, HFD, CODER role docs and the Definition of Done. `check-visual-evidence.mjs` now fails when a shot does not cover every AC and every architect `state:`.
- **Filed, all OPEN awaiting LIBRARIAN decision:** CHG-001 frontend coverage unmeasured; CHG-002 no session-expired screenshot; CHG-003 disabled user keeps a valid token (Tier A); CHG-004 no login rate limiting (Tier A); CHG-005 scope guard in warn mode; CHG-006 US-002 multi-field asset search.

## 2026-11-04 - INF-004 coverage check fixed, CHG-007 filed

- **Defect:** the INF-002 coverage check read the Architect Design section only up to its first `###` subsection, so US-002's `state:` bullets under `### Frontend` were never required. Found by HFD while authoring US-002's `visual-checks.json`.
- **Fix:** `coverageProblems` now reads sections by heading level and tracks code fences and HTML comments, and it reports a problem instead of passing when it cannot read the story (unclosed fence or comment, no readable Architect Design heading, an Acceptance Criteria section with no scenario, a malformed `visual-checks.json`).
- **Review:** REVIEWER ran 5 rounds in separate sessions (4 KICK_BACK, then PASS). No silent miss or false positive on any of the 44 real story files. 62 of 62 visual-check tests, `--all` green, scope-guard 14 of 14.
- **Filed:** CHG-007 (loud over-reports and exotic markdown the line scanner does not handle), OPEN awaiting LIBRARIAN decision. Recommendation: leave as is, revisit with a real markdown parser if another patch round is needed.
- **Record:** `docs/changes/INF-004-coverage-check-section-bounds.md`.

## 2026-11-06 - US-002 REVIEW_PASSED, in LIBRARIAN_VERIFICATION

- **Shipped on branch** `feature/US-002-canonical-asset-record-search` (pushed, no PR yet): migration `V20261103_0900__Create_assets.sql` (PostGIS, `eam.assets`, RLS, parent-type trigger), `GET /api/v1/assets` and `GET /api/v1/assets/{id}`, Asset search and Asset 360 UI, 22 visual-evidence shots.
- **Review:** REVIEWER ran 3 rounds in separate sessions. Round 1 KICK_BACK (CI unverified, phone shots cut off, Error label, weak tests, 50-char limit, card width). Round 2 KICK_BACK (test ids on links, raw UUID in shots). Round 3 PASS and VISUAL PASS. All findings were fixed in the story, none carried.
- **Evidence:** backend `verify` 34 unit and 64 integration tests, 0 failures (AssetIT 22, MigrationIT 20); frontend 81 tests, lint and build clean; visual-check tests 62 of 62; scope-guard 14 of 14. CI run 42261449622: all jobs green except the Visual Evidence Gate, which fails only on US-001 evidence staleness.
- **Not DONE, two blockers:**
  1. Visual Evidence Gate red on US-001 staleness. Owner chose option B on 2026-11-06: an INF to scope staleness per story. Not yet filed or applied.
  2. CHG-006 (multi-field asset search, BRD 8.2) is OPEN on this story. LIBRARIAN refuses DONE while a CHG on the story is OPEN. It changes ACs, so the decision is the owner's.
- **Also needed before DONE:** open the PR and verify the merge state, then sign-off.

## 2026-11-06 - CHG-006 decided: Option A

- **Decision (owner):** ship US-002 as approved. Multi-field asset search (address, feeder, substation, coordinates; BRD 8.2) becomes a new story for the BA to draft, then Gate 1. No story ID yet.
- **Effect on US-002:** blocker 2 cleared. Remaining before DONE: Visual Evidence Gate fix (INF for per-story staleness, owner approved the design), PR open, merge state verified, sign-off.
## 2026-11-06 - INF-005 applied: DONE stories exempt from evidence staleness

- **Why:** US-002's nav item staled US-001's DONE evidence, failing the CI gate. Owner chose to fix the gate. The first design (per-story Files in Scope) would not have worked because US-001's scope is `frontend/src/**`; replaced with: a DONE story is not stale-checked.
- **Applied (pending REVIEWER and merge):** `lib.mjs`, `check-visual-evidence.mjs`, tests (67 of 67), Definition of Done. In-flight stories still stale-checked; DONE stories still need intact, complete, reviewed evidence.
- **Record:** `docs/changes/INF-005-done-stories-exempt-from-evidence-staleness.md`.
- **Review:** REVIEWER PASS (separate session), CI green on the branch. Filed CHG-008, OPEN awaiting LIBRARIAN: a Bash `sed` that flips a story to DONE bypasses the hook and now the CI stale check too. Recommendation: CI compares Story_Map at the base ref (option B).

## 2026-11-06 - US-002 DONE

- **Merged:** PR #13 (US-002) at 04dfac9, after PR #14 (INF-005). Both verified MERGED on GitHub. CI on #13 all green including the Visual Evidence Gate.
- **Shipped:** assets schema and PostGIS, two read endpoints, Asset search and Asset 360, Assets nav item, 22 visual shots.
- **Closed:** CHG-006 (Option A). **Open and unrelated to a blocker:** CHG-001 (frontend coverage unmeasured), CHG-008 (Bash DONE flip skips the CI stale check), CHG-007, CHG-003 and CHG-004 (Tier A, owner).
- **Backlog:** multi-field asset search (BRD 8.2), new story for the BA, Gate 1.
- **Record:** sign-off at the bottom of `docs/project/stories/US-002-canonical-asset-record-search.md`. Close-out is a follow-up PR because DONE needs a verified merge.

## 2026-11-09 - INF-006 applied: CI stale-checks stories that become DONE in the PR

- **Why:** CHG-008. After INF-005 a Bash flip to DONE with stale evidence passed CI. Option B (LIBRARIAN recommendation) taken when the owner said "go".
- **Applied (pending REVIEWER and merge):** `check-visual-evidence.mjs --all --base <ref>`, `ci.yml` passes the PR base sha, tests 70 of 70, REVIEWER PASS.
- **Closed:** CHG-008. **Record:** `docs/changes/INF-006-ci-stale-checks-stories-flipped-to-done.md`.

## 2026-11-12 - Decision: pilot source system is a simulated SCADA JSON feed

- **Decision (owner):** The pilot source system for the single integration adapter is a **simulated SCADA JSON-lines feed, source id `SCADA-PILOT`**. A real utility feed is deferred.
- **Unblocks:** US-004, US-005, US-006, US-009, US-011, US-013 (the "pilot source system" blocker in the 2026-09-25 entry is resolved). Still open: notification channel (US-016), mobile platform (US-017), initial event types, severity and emergency work order rule content (US-009, US-011, US-013); the sample file's severity rules are a starting point only.
- **Fixture:** `docs/fixtures/scada-pilot/scada-pilot-sample.jsonl` (54 events incl. duplicate, out-of-order, unmapped tag, malformed and missing-field rows), generated by `scripts/fixtures/generate-scada-mock.mjs` (seeded, reproducible). `expectedAsset` is test-only and must be ignored by the adapter.
- **Consequence to revisit:** when a real utility feed is chosen, the adapter's payload mapping and the US-009 event-type and severity rules are re-confirmed against it. Source tags in the fixture are invented, not a vendor format.

## 2026-12-28 - Slice 01: Gate 1 for US-004, US-005, US-006, US-009

- **Outcome:** a simulated SCADA event shows up as an alarm on the right asset. **Record:** `docs/project/Slice_01_Approval_Packet.md`.
- **Decisions (owner):** manual mapping and audit deferred to US-026 (after US-003); unresolved asset shows as "Asset unknown" at every severity; severity computed by the platform; HTTP POST with per-source key; alarm visible within 10 seconds; conflicting duplicate keeps the first and records a conflict.
- **Status:** the four stories are READY_FOR_DESIGN. US-026 added as DRAFT.

## 2026-12-28 - US-004 review outcome and change requests

- **US-004:** CODE_REVIEW. First review KICK_BACK (8 findings, all fixed); second review BLOCK on process only (CI, CHG-009).
- **Owner decisions:** CHG-009 fixed as its own change. CHG-010 and CHG-011 fixed inside US-004. CHG-012 moved to US-022. Disable and never-revive provisioning rules approved.
- **Before a real utility feed:** a new story adds an ingest rate limit (design Tier A decision 1).
- **INF-007** (develop and test in local Docker) approved, scheduled after US-004.

## 2026-12-29 - US-004: CHG-009 and CHG-013 fixed, waiting on CI

- **Owner decision:** fix CHG-013 now.
- **Done locally (not pushed):** CHG-009 favicon fix brought into the US-004 branch; CHG-013 closed (log written after commit).
- **Review:** REVIEWER BLOCK on process only. No code defect; CI has not run on the new commits. US-004 stays CODE_REVIEW.
- **Open:** CHG-014 (stale-evidence check ignores frontend files outside `src/`), awaiting the owner. It must be decided before US-004 can be DONE.

## 2026-12-31 - CHG-014 moved to INF-008

- **Decision (owner):** the stale-evidence gap (CHG-014) gets its own infrastructure story, INF-008 (DRAFT, not scheduled). US-004 carries no open work from it.

## 2026-12-31 - US-004 REVIEW_PASSED

- **Review:** REVIEWER PASS and VISUAL PASS at 56bc0b3, CI green. Backend 34 unit + 111 integration (2 opt-in skips), branch 118/124; frontend 86 tests. Rows in `gate_log.csv`.
- **Change requests:** CHG-010, CHG-011, CHG-013 closed; CHG-012 moved to US-022; CHG-014 moved to INF-008; CHG-009 fixed, closes at merge.
- **Open:** CHG-015 (low, database role docs), awaiting the owner. Blocks DONE.
