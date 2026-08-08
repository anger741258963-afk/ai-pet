# P0-M8 Story Engine Migration Report

**Status:** PASS  
**Date:** 2026-07-16  
**Scope:** D01-D04 full migration to `GenericStoryEngine`

## Final Execution Chain

All new D01-D04 instances are created with `engineType=GENERIC` and
`definitionVersion=1`. `PetService` and `GeneralAiReplyWorkflow` use
`StoryExecutionRouter`; the router binds execution to the active instance, then
`GenericStoryEngine` performs trigger, phase advance, advice classification,
deterministic decision, settlement, proactive messages, diary facts and
Provider-free fact replies. The database and published rules remain the source
of world facts.

The lock order is `pet_state` first, the current `pet_event_record` second, then
relation/memory/message/diary side effects. Stable database keys make retries
and concurrent requests idempotent.

## Router And Legacy Rules

- `definitionVersion > 0` means Generic; a missing engine marker on such an
  already-bound record is normalized to `GENERIC`.
- Only unfinished records with both engine and version absent may enter a
  registered Legacy adapter.
- A Generic failure, unknown engine, missing definition or missing handler
  fails closed. It never falls back to a specialized service.
- D01's historical choice endpoint now calls the same router and preserves the
  instance binding.
- A real unbound D04 fixture completed through Legacy; Generic fixtures stayed
  Generic.

## Story Migrations

- D01 now executes proposal through return, facts, inventory, experience,
  proactive return and diary in Generic. Direct event choice and free-text
  advice converge on the same advice/decision path.
- D02 now executes discovery, help decision, relation/status settlement,
  messages, facts and diary in Generic.
- D03 now executes observation, departure choice, relation threshold decision,
  clue continuity, messages, facts and diary in Generic.
- D04 now executes observation, investigation and evidence-bound settlement in
  Generic. It snapshots Xiao Ling context and never mutates `npc_relation`.

`XIAOLING_RELATION` and `XIAOLING_DEPARTURE_RULE` are pure decision handlers.
They return codes from immutable context; they do not persist, start
transactions, call AI or render content. D01 and D04 require no custom handler.

## S16 404 Root Cause

The stable `/api/dev/clock` 404 came from the controller's property guard: the
local profile had never enabled `virtual-pet.dev-clock.enabled`. The local-only
profile now enables it. A separate diary 404 was caused by adopting at wall
clock time and then rewinding DevClock to before the pet's birth; S14/S15 now
set the test clock before adoption. No sleep or retry masking was added. S16
passed three consecutive runs on the final source.

## S17 And Real MySQL Evidence

`tools/s17-story-engine-migration-smoke.sh` supports normal, `CLEANUP=0` and
`ONLY_CONCURRENCY=1` modes. It verifies four PUBLISHED v1 definitions, four
completed Generic instances, final results, instance/message/memory
idempotency, Provider=0, idempotent publishing, `TEST_GENERIC_STORY_V1`, and an
explicit Legacy fixture. The retained SQL snapshot was recorded in
`docs/evidence/P0_M8_D01_D04_GENERIC_RECORDS.md` before cleanup.

Real MySQL concurrent trigger, phase, advice and settlement races covered
D01-D04. They produced no HTTP 500, duplicate instances, overwritten results,
duplicate advice/experience/messages/diaries or extra relation changes. D04's
relation snapshot stayed unchanged.

Ownership suites used separate users and pets. Cross-user state, event, chat,
diary, progress, reply and advance operations returned 403; missing and forged
tokens returned 401; database snapshots did not change.

## Regression And Unity

Maven completed 85 tests with zero failures, errors or skips. The final serial
S7-S17 run passed; S11 explicitly skipped because no real Provider was
configured. S16 then passed three additional consecutive runs, and S17
concurrency-only mode passed.

Unity `6000.5.2f1` batch compile and `PrototypeSceneBuilder.BuildMacPrototype`
succeeded. The standalone Player completed CAT and DOG D01 return/fact, D01
diary, D02, D03 and D04 flows plus loading/error QA. It produced 36 CAT and 33
DOG screenshots under `client-unity/VisualQA-P0-M8/`; all 11 logs contain
`VISUAL_QA_COMPLETE`. Visual inspection found no clipping, overlap, internal
engine metadata or species-layout regression.

A newly published ordinary TEXT_FIRST story does not require a client upgrade
when it uses the existing home state, proactive message, pending advice, chat,
fact reply, result and diary components. A client upgrade is needed only for a
new presentation primitive, page, interaction, model or animation.

## Final Cleanup

All `s17-story-engine-*`, `engine-qa-*`, `visual-qa-*` and P0-M8 smoke/debug
users were deleted through their owning pets; cascades removed events, messages,
diaries, advice, experience, relations and sessions. The scoped final user,
pet and event counts are zero. DevClock was reset, `/api/health` returned `UP`,
and all four PUBLISHED v1 definitions remain.
