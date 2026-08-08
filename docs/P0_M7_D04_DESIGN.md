# P0-M7 D04: 林边的淡蓝线索

## Scope

D04 is a deterministic evidence investigation after D03. It advances the blue-thread clue without attributing it to Xiao Ling, explaining all D01 blue light, adding an NPC, or changing `npc_relation`.

## State Machine

| Phase | Event status | Pet state | Result |
| --- | --- | --- | --- |
| `CLUE_OBSERVATION` | `EXECUTING` | `HOME_IDLE` | Pet notices reflected pale-blue fibers. |
| `AWAITING_INVESTIGATION_DECISION` | `WAITING_USER_CHOICE` | `HOME_IDLE` | The user can suggest an investigation approach. |
| `INVESTIGATION_ACTION` | `EXECUTING` | `OUTING` | Pet investigates at `FOREST_EDGE`. |
| `COMPLETED` | `COMPLETED` | `HOME_IDLE_AFTER_EVENT` | Evidence, memory and return message are persisted. |

Trigger requires a completed D03 with `blueClueObserved=true` or `blueClueType=PALE_BLUE_THREAD`, at least two business days elapsed, no active main story, and a home state. The existing event uniqueness keys remain the concurrency boundary.

## Decisions And Evidence

- `FOLLOW_THE_TRACE` -> `FOLLOW_TRACE_CAREFULLY` -> `FOUND_FIBER_CLUSTER`.
- `OBSERVE_AND_MARK` -> `DOCUMENT_WITHOUT_TOUCHING` -> `DOCUMENTED_CLUE_SITE`.
- `LEAVE_UNTOUCHED` -> `PRESERVE_SITE_AND_RETURN` -> `LEFT_SITE_UNDISTURBED`.
- `FOLLOW_YOUR_JUDGMENT` maps deterministically from personality, never from a Provider.

Final JSON records observed evidence, inference/unknown boundaries, D03 Xiao Ling snapshots, and `relationshipDelta=0`. It never states that Xiao Ling made the line, that the line is magic, or that the D01 blue light has been fully explained.

## TEXT_FIRST

The client continues to render the fixed cat or dog model. `FOREST_EDGE` is only a backend fact. No forest scene, clue model, footprint model, nest model, NPC, or investigation animation is added.

## Current Verification

- `BlueThreadInvestigationStoryServiceTest`: advice normalization, negation, deterministic personality routing and safe default.
- `mvn test`: 59 tests, 0 failures and 0 errors.
- `tools/s16-blue-thread-investigation-smoke.sh`: real MySQL PASS for all three outcomes.

P0-M7 remains in progress until D04 four-stage concurrency, authorization, S7-S16 regression, and Unity TEXT_FIRST QA have all completed.
