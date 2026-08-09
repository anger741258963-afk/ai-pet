# Conversation Focus & State Consistency V1 Report

## Result

`CONVERSATION_FOCUS_STATE_V1 = PASS`

## Root Cause

The hospital regression had two independent causes:

1. `ConversationFocus` retained only a short raw-text topic. It had no explicit subject or topic-shift signal, so a historical pet episode could be treated as the active subject.
2. `GeneralAiReplyWorkflow` called `storyRouter.factReply` before it established whether the current message was a first-person user statement. “我今天从医院回来了” therefore matched a completed story's broad return wording and was deterministically routed as a pet-event answer.

The stale-event-header risk came from Home, Chat header, and quick questions deriving related meaning separately from nullable event fields. A completed result could be visible while an older presentation still used action-oriented copy.

## Conversation Focus

- Subject model: `ConversationModels.ConversationSubject` (`USER`, `PET`, `SHARED`, `EVENT_NPC`, `UNKNOWN`).
- Focus record: topic, subject, source id, update time, confidence, and topic-shift flag.
- Current-message precedence: explicit first-person and user-life statements are resolved before story-fact routing.
- Historical event isolation: completed shared-event context is not injected into a clear `USER` statement.
- Provider context: relevant snippets are source-labelled as `RELEVANT_USER_MEMORY` or `RECENT_COMPLETED_EVENT`; instructions explicitly make `CURRENT_USER_STATEMENT` dominant.
- Local trace metadata records subject, old/new focus, topic shift, relevant memory ids, and dominant source without storing extra message text.

## Memory Payoff and Plan Lifecycle

`ChatMemoryExtractor` now recognizes hospital visits as a user upcoming-event semantic type, alongside existing event types. `OpenTopicService` accepts unambiguous completion language and records the matching plan as `eventStatus=COMPLETED`, with `completedAt`; it keeps the resolved plan briefly available for the current payoff, but it is no longer an upcoming plan.

The lookup remains scoped to the same pet, active confirmed memory, and normal validity constraints. Forgotten and edited memories retain their existing retrieval behavior.

## Event Presentation

Flutter now uses `EventPresentationResolver` as the shared derivation for Home and Chat:

| Server-derived situation | Presentation | Action copy |
| --- | --- | --- |
| `pendingDecision` exists | `WAITING_FOR_USER` | `有件事等你回应` |
| completed event return | `COMPLETED_UNREAD` | `有件事想告诉你` |
| no event presentation | `NONE` | no event marker |

Only `pendingDecision` can create an advice CTA or decision-oriented quick question. Completed returns retain their historical result card and instead use result-oriented questions such as “后来怎么样了？”.

## Regression Evidence

- Existing conversation evaluation: `147/147`.
- Existing companion-style evaluation: `25/25`.
- New Focus/State golden scenarios: `30/30`.
- Real MySQL temporary database: hospital plan matched and transitioned to `COMPLETED`; the completed forest memory was not retrieved as dominant context.
- Real local MySQL/API repro: the first request reproduced the forest misroute; after the routing fix, the same hospital-return input answered “回来就好…” with provider success, selected the `HOSPITAL_VISIT` memory, and did not mention forest, blue light, or footprints.
- Real local MySQL/API state transition: `WAITING_USER_CHOICE` snapshot exposed `pendingDecision`; after advice and expiry advance, the same event became `COMPLETED`, state returned `EVENT_RETURN`, and omitted `pendingDecision`.
- Temporary MySQL integration database and local QA user/pet were removed after verification; the dev clock was reset.

## Flutter and Simulator QA

- Widget tests cover waiting marker, completed marker, no completed-event advice CTA, completed quick questions, and live refresh from waiting to completed.
- Rebuilt current Flutter source on the iPhone 16 Pro simulator.
- Completed event visual: Chat displayed `● 有件事想告诉你`, displayed historical result cards, did not display `● 有件事等你回应`, and showed non-decision quick questions.

## Test Results

- `mvn -q test`: PASS.
- `./tools/conversation-intelligence-mysql.sh`: PASS; isolated database dropped by the launcher.
- `dart format lib test`: PASS.
- `flutter analyze`: PASS.
- `flutter test`: PASS (`218` tests).

## Final Gate

- Current user statement cannot be preempted by a completed pet event: PASS.
- “我回来” / “你回来” subject distinction: PASS.
- New user topic replaces old focus: PASS.
- Hospital memory payoff and plan completion: PASS.
- Completed event never presents as waiting for advice: PASS.
- Home, Chat, and quick questions share the same event presentation: PASS.
- Real MySQL verification: PASS.
- Existing conversation and Flutter regressions: PASS.
