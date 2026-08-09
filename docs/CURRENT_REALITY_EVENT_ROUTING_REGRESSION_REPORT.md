# CurrentReality vs Event Routing Regression Report

## Result

CURRENT_REALITY_EVENT_ROUTING = PASS

Backend, Flutter, real API, isolated real MySQL, and real iPhone 16 Pro Simulator gates pass.

## Root Cause

The real `ai_pet` rows proved this was a two-part route-context bug, not an unread-event global override and not a ConversationFocus lock:

1. Flutter classified the generic question “你现在心情怎么样？” as `EVENT_QUICK_QUESTION` whenever a completed unread event was presented. The three reproduced bad requests all persisted `source=EVENT_QUICK_QUESTION` and carried event record `933`, although Mood is not an event-specific question.
2. The backend independently recognized `CURRENT_MOOD`, but also accepted the explicit event source. Both `PET_STATE.MOOD` and `STORY_FACT.EXPLICIT_EVENT_SOURCE` entered one grounded context, and the event `confirmedSummary` overwrote the Mood answer. The stored metadata therefore claimed `replyReason=CURRENT_MOOD` while returning the full event result.

The fix makes quick-question context per-message and semantically scoped, and makes ChatDecision select exactly one route. `COMPLETED_UNREAD` remains presentation state only.

## Decision Trace

The following traces were captured from real Reply API calls against pet `PET_ABB06B9382FE41F8` and real event record `933`. Trace logs and captured metadata contain structured fields only, not full memory/chat history.

### “你现在心情怎么样？”

requestId: `routefinal-mood-1`

explicit source: `NONE`; source ID empty

intent: `CURRENT_MOOD` (`userNeed=PET_WORLD_QUERY`)

subject: `PET`; speechAct: `QUESTION`; target: `PET`

referenceResolution: `NONE`, confidence `0.0`, no clarification

old focus: `PET_STATUS / PET`

new focus: `PET_STATUS / PET`, topic shift `true`

selectedRoute: `CURRENT_REALITY`

selectedCapability: `GET_CURRENT_STATE`

selectedEvent: null; selectedOpenTopic: null; selectedMemoryIds: `[]`

hardFact: `MOOD`; responseMode: `DETERMINISTIC`

groundedFactIds: `PET_STATE.MOOD`, `PET_RELATIONSHIP.CURRENT_CONTEXT`

result: `我今天心情很平静。`

### Second Mood Query

requestId: `routefinal-mood-2`

explicit source: `NONE`; source ID empty

intent: `CURRENT_MOOD` (`userNeed=PET_WORLD_QUERY`)

subject: `PET`; speechAct: `QUESTION`; target: `PET`

referenceResolution: `NONE`, confidence `0.0`, no clarification

old focus: `PET_STATUS / PET`

new focus: `PET_STATUS / PET`, topic shift `true`

selectedRoute: `CURRENT_REALITY`

selectedCapability: `GET_CURRENT_STATE`

selectedEvent: null; selectedOpenTopic: null; selectedMemoryIds: `[]`

hardFact: `MOOD`; responseMode: `DETERMINISTIC`

groundedFactIds: `PET_STATE.MOOD`, `PET_RELATIONSHIP.CURRENT_CONTEXT`

result: `我今天心情很平静。`

### “后来怎么样了？”

requestId: `routefinal-event`

explicit source: `EVENT`; source ID `933`

intent: `CURRENT_EVENT`

subject: `EVENT_NPC`; speechAct: `QUESTION`; target: `EVENT_NPC`

referenceResolution: `EVENT/933`, confidence `1.0`, no clarification

old focus: `PET_STATUS / PET`

new focus: `EVENT_RESULT / EVENT_NPC`, source `EXPLICIT_SOURCE`, topic shift `true`

selectedRoute: `EVENT_FACT`

selectedCapability: `NONE`

selectedEvent: `933`; selectedOpenTopic: null; selectedMemoryIds: `[]`

hardFact: `NONE`; responseMode: `DETERMINISTIC`

groundedFactIds: `STORY_FACT.BOUND_EVENT_SOURCE`, `PET_RELATIONSHIP.CURRENT_CONTEXT`

result: the persisted D02 event-result summary for record `933`.

### “你是谁”

requestId: `routefinal-identity`

explicit source: `NONE`; source ID empty

intent: `OPEN_COMPANION_CHAT` with deterministic identity hard fact

subject: `PET`; speechAct: `QUESTION`; target: `PET`

referenceResolution: `NONE`, confidence `0.0`, no clarification

old focus: `EVENT_RESULT / EVENT_NPC`

new focus: `PET_STATUS / PET`, topic shift `true`

selectedRoute: `CURRENT_REALITY`

selectedCapability: `NONE`

selectedEvent: null; selectedOpenTopic: null; selectedMemoryIds: `[]`

hardFact: `IDENTITY`; responseMode: `DETERMINISTIC`

groundedFactIds: `PET_PROFILE.IDENTITY`, `PET_RELATIONSHIP.CURRENT_CONTEXT`

result: `我是小灰呀，是你给我取的名字。`

## Flutter Route Context

Event QuickQuestion sends eventRecordId: PASS

Normal input after Event sends null: PASS

Retry keeps only its own immutable context: PASS

The Event-result question remains `EVENT_QUICK_QUESTION`; Mood questions on both Chat and Home now use `CHAT_QUICK_QUESTION` / `HOME_QUICK_QUESTION` with a null event ID.

## Backend

Unread event does not override mood: PASS

CurrentReality priority: PASS

Explicit Event context: PASS

Focus topic shift: PASS

Local/dev now emits `chatDecisionTrace` and `chatDecisionResult` using structured identifiers and enums only.

## Event Answer

Whole-summary repeated for all questions: NO

Question-specific grounded answer: PASS

“后来怎么样了？” may summarize the whole selected result. “小翎现在怎么样？” uses the selected record's structured NPC status/location and does not repeat “我回来了”; “你把它带回来了吗？” answers only the persisted bring-home fact.

## Real MySQL/API

Mood with unread event: PASS

Explicit event question: PASS

Next normal mood: PASS

Real API returned Mood, Mood, exact Event 933, and Identity correctly. Event `933` remained `COMPLETED` with `result_read_at=NULL`. The isolated MySQL/Spring suite passed 18/18 and its temporary database was removed.

After capture, the 13 dedicated real-API test request rows and their quota/provider/analytics artifacts were removed, and their exact token/count deltas were subtracted. The pre-test daily chat count was restored to 14; original chat and event rows were not changed.

## Simulator

Header remains `● 有件事想告诉你`: PASS

Mood query with completed-unread Event: PASS

Event quick question: PASS

Mood after event: PASS

Identity: PASS

The authorized iPhone 16 Pro Simulator sequence used the latest Flutter build and real backend:

1. Home Mood quick question, request `2bcf352049a9487c8bca626ae644400f`: returned `我今天心情很平静。`; user source `HOME_QUICK_QUESTION`; route `CURRENT_REALITY`; hard fact `MOOD`; no selected Event.
2. Event quick question “后来怎么样了？”, request `1b755b14e3ad46268e5030acf25bdada`: returned the persisted D02 result; user source `EVENT_QUICK_QUESTION`; route `EVENT_FACT`; explicit/selected Event `933`.
3. Manually entered Mood after the Event, request `bfc3f4b68c8141b48989e484ab1e6acf`: returned `我今天心情很平静。`; ordinary input had no source and no event ID; route `CURRENT_REALITY`; hard fact `MOOD`; explicit source `NONE`.
4. Manually entered Identity, request `e443ecdb9a8c4c9a9b189b64ed5e91a8`: returned `我是小灰呀，是你给我取的名字。`; route `CURRENT_REALITY`; hard fact `IDENTITY`; explicit source `NONE`.

After all four requests, event `933` remained `COMPLETED` with `result_read_at=NULL`. During automation, a stale accessibility index briefly opened the Event detail page and triggered its normal read acknowledgement; that exact row was restored to `NULL` before the four-request route sequence, and the final post-sequence database check again returned `NULL`. No accidental long-form composer content was sent: the client rejected it locally as over-length, and the input was cleared before the two manual requests.

## Regression

新增 cases: 6 permanent route cases, plus Flutter route-context/presentation regressions and one real-MySQL end-to-end sequence.

全部: PASS for Java, Flutter, real API, real MySQL, and real Simulator.

Validation:

- `mvn test -q`: PASS
- Conversation eval: 147/147
- Style: 25/25
- Focus: 31/31
- Semantic safety: 50/50
- Existing chat E2E: 50/50
- New routing: 6/6
- `flutter analyze`: PASS
- `flutter test`: 228/228
- Real MySQL: 18/18; cleanup PASS
- Real Simulator: 4/4; event 933 remained unread
- `git diff --check`: PASS

## Final Gate

Gates 1-8 pass. The real Simulator reproduced the corrected routing sequence end to end, so `CURRENT_REALITY_EVENT_ROUTING` is `PASS`.
