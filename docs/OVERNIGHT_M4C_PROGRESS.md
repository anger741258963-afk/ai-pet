# P0-M4C Overnight Progress

## Round 0 - Started

- Time: 2026-07-12 (Asia/Shanghai)
- Scope: P0-M4C shared-life diary fact loop only; no new product stages or schema changes.
- Baseline: pending compilation, service restart, and full regression.
- Known risk carried from M4B: provider-concurrency and deterministic-route integration coverage is incomplete. M4C will keep diary facts rule-derived and local-template safe so that this risk does not block the diary loop.

## Round 0 - Baseline and Current-State Analysis

- Started: 2026-07-12 01:14 Asia/Shanghai
- Completed: 2026-07-12 01:18 Asia/Shanghai
- Files inspected: `AGENTS.md`, `docs/ddl.sql`, `PetService`, `GeneralAiReplyWorkflow`, AI generators, memory and outing services, `AppClock`, Unity API/UI scripts, and S7-S11 scripts.
- Commands: `cd server-java && mvn test`.
- Test result: 43 run, 0 failures, 0 errors, 0 skipped across 9 test classes; build passed.
- Findings: `pet_diary` already has `pet_id + biz_date` uniqueness and `ai_usage_daily.diary_generation_count`; no schema change is needed. Its JSON `related_event_ids` field can safely carry the internal immutable fact snapshot and source references. The current diary is written immediately from the old event-choice path and must be superseded by a separate daily aggregation workflow.
- Fix rounds: 0.
- Outstanding: M4B has incomplete provider concurrency/deterministic-route integration coverage. It is recorded as a non-blocking risk because M4C defaults to facts and templates.
- Next: implement daily fact snapshot, safe deterministic template, idempotent reservation, and provider-finalization workflow.

## Round 1 - Diary Domain and Fact Snapshot

- Started: 2026-07-12 01:18 Asia/Shanghai
- Completed: 2026-07-12 01:34 Asia/Shanghai
- Modified: `DailyDiaryService`, `PetService`, `ApiModels`, diary configuration, and S12 smoke scaffolding.
- Commands: repeated `mvn test`; local template server restart; DevClock-backed MySQL scenarios.
- Test result: 44 run, 0 failures, 0 errors, 0 skipped.
- Delivered: business-date cutoff, three-day bounded backfill, adoption-date guard, immutable JSON fact snapshot and source references in `related_event_ids`, D01 careful/deep fact aggregation with inventory cross-check, user-event aggregation, quiet-day template, PENDING/SUCCESS/FALLBACK transitions, and idempotent provider-finalization path.
- Problems and fixes: fixed missing deterministic advice routing after the M4B general-chat split; recognized same-day event dates; used structured `valid_from` for DevClock-consistent memory aggregation; prevented backfill before adoption; resolved concurrent insert visibility so a loser never returns 500.
- Fix rounds: 3 focused rounds.
- Outstanding: provider-mode diary expression and Unity compilation still require verification; M4B provider coverage remains a separate recorded risk.
- Next: API/client integration, S12 smoke, then full S7-S12 regression.

## Round 2 - API, Template, and MySQL Smoke

- Started: 2026-07-12 01:26 Asia/Shanghai
- Completed: 2026-07-12 01:35 Asia/Shanghai
- Modified: diary list/detail APIs, local-only dev generator endpoint, Unity API models and common-diary UI, `tools/s12-daily-diary-smoke.sh`.
- Commands: `CLEANUP=1 ./tools/s12-daily-diary-smoke.sh` with local template service and DevClock.
- Test result: PASS. The smoke runs a cautious cat and deep-exploring dog, performs concurrent generation, asserts one row, validates list/detail, verifies fact source JSON, and cleans its data.
- Problems and fixes: concurrent readers may legitimately see a safe `PENDING` template, so smoke reads a terminal view afterward; assertions moved from truncated list previews to detail content.
- Fix rounds: 2 focused rounds.
- Outstanding: complete regression, Visual QA and docs.
- Next: execute S7-S12 in order and restart from S7 if a legacy script fails.

## Round 3 - Full Regression and Visual QA

- Started: 2026-07-12 01:35 Asia/Shanghai
- Completed: 2026-07-12 01:40 Asia/Shanghai
- Modified: deterministic advice routing, same-day interview extraction, M4C concurrent reservation handling, S12 regression assertions, Unity diary QA path, and M4C documentation.
- Commands: `mvn test`; local service restart; `CLEANUP=1` S7, S8, S9, S10, S12 and S11 smokes; Unity batch macOS build; cat/dog `-visualQa -qaDiary` runs.
- Test result: `mvn test` passed with 44 run, 0 failures, 0 errors, 0 skipped. S7-S10 and S12 all passed. S11 returned the required `SKIP: real AI provider not configured` because no external key was supplied.
- Visual QA: screenshots created in `client-unity/VisualQA-S12/` and `client-unity/VisualQA-S12-DOG/`; manual inspection confirms entry, list, detail, return path and Chinese wrapping for both species.
- Problems and fixes: S12 initially exposed a MySQL next-key-lock race during duplicate diary reservation. Replaced the initial locking read with a unique-key `INSERT IGNORE` race and a post-commit visibility retry; reran S12 twice and the complete S7-S12 sequence successfully.
- Fix rounds: 3 focused rounds.
- Environment cleanup: reset DevClock; removed `s12-daily-diary-*` and `visual-qa-*` test data. Screenshots remain as QA evidence.
- Remaining risk: real Provider diary success was not run because no key is configured; M4B's previously recorded provider-concurrency coverage remains outside this scope.
- Next: final report.

## Round 4 - Final Verification

- Completed: 2026-07-12 01:43 Asia/Shanghai
- Final changes: preserved full pet/user/shared fact detail inside the internal snapshot and added a scrollable Unity diary body for longer future entries.
- Commands: final `mvn test`; local template service restart; final `CLEANUP=1 ./tools/s12-daily-diary-smoke.sh`.
- Result: 44 run, 0 failures, 0 errors, 0 skipped; S12 PASS after the final server restart.
- Status: PASS for template-mode P0-M4C. Real Provider diary-expression verification remains explicitly unrun because no Provider key is configured.
