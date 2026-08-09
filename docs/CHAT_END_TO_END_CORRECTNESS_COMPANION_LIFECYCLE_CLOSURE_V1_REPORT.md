# Chat End-to-End Correctness & Companion Lifecycle Closure V1 Report

## Result

CHAT_END_TO_END_CORRECTNESS_V1 = PARTIAL

All automated, JVM, Flutter, and real-MySQL gates pass. The only remaining gate is the real Simulator visual QA. The app is stopped at the local-login legal-consent checkbox, which must be confirmed by the user.

## P0 Atomicity

Provider failure domain mutation: PASS

OpenTopic unchanged: PASS

Memory unchanged: PASS

Profile unchanged: PASS

Quota released: PASS

## P0 Reply Correlation

reply_to_message_id / actual mechanism: nullable `chat_message.reply_to_message_id`, unique index, self foreign key, and exact source-user-message lookup. Existing rows are intentionally not inferred or backfilled.

Duplicate exact reply: PASS

Proactive insertion isolation: PASS

Concurrent reply isolation: PASS

## Home Speech

New bubble talks: PASS

Duration: 900-2200 ms, computed from Unicode code-point length.

Stops: PASS

Same bubble no replay: PASS

New bubble replay: PASS

Sleeping blocks: PASS

DOG: PASS

CAT: PASS

## Event Read

DB field: `pet_event_record.result_read_at datetime(3) null`

Mark read API: `POST /api/pets/{petNo}/events/{recordId}/read`, ownership checked, completed-only, idempotent through `COALESCE`.

Unread -> Read: PASS

Header clears: PASS

Badge clears: PASS

Other unread preserved: PASS

Restart persistence: PASS

Mark-read failure retry: PASS

## Quick Question

Structured source context: PASS

“后来怎么样了？” event binding: PASS

Manual ambiguous query clarification: PASS

## Event UX

Actor-aware result summary: PASS

Completed detail tense: PASS

Historical card no unread styling: PASS

## Pending Recovery

Stale PENDING: PASS

Quota repaired: PASS

## Memory Mutation

0 match: PASS

1 match: PASS

Multiple match clarification: PASS

ID-only confirmation: PASS

## Memory Usage

Structured usedMemoryIds: PASS

Provider failure no increment: PASS

Invalid ID rejected: PASS

## Memory Retrieval

USER namespace: PASS

PET namespace: PASS

SHARED namespace: PASS

Filter before TopK: PASS

## Open Topic

Displayable filtering: PASS

## Verifier / Fallback

Verifier safe fallback: PASS

Network failure classification: PASS

Structured output failure: PASS

## Safety

Allowed story fact not blocked: PASS

Actual unsafe output blocked: PASS

Unicode code point consistency: PASS

## Automatic Memory

Unified MemoryPersistenceDecision: PASS

Explicit target ID: PASS

Ambiguous target clarification: PASS

## Refresh

Pure chat request count: one reply request after policy has been hydrated; no unconditional post-reply Home or policy GET.

Action targeted refresh: PASS

Retry consistency: PASS

## Abuse / Idempotency

MySQL request uniqueness: PASS

JVM guard treated as UX only: PASS

## ChatDecision

Implemented: YES

Raw text interpreted once: PASS

Legacy router cannot independently mutate: PASS

## Evaluation

Existing conversation: 147/147

Style: 25/25

Focus: 31/31

Semantic safety: 50/50

New E2E: 50/50

## Real MySQL

Provider failure: PASS

Duplicate reply: PASS

Stale pending: PASS

Memory clarification: PASS

Event read: PASS

Temporary DB cleanup: PASS

The current `ai_pet` database was migrated additively without historical inference: 294 existing chat rows and 19 existing event rows were preserved; historical reply correlation and read timestamps remain null.

## Flutter

analyze: PASS, no issues.

tests: PASS, 226/226.

## Simulator

Home bubble mouth moves once: PENDING USER CONSENT HANDOFF

Stops after speech: PENDING USER CONSENT HANDOFF

Event read reminder disappears: PENDING USER CONSENT HANDOFF

Quick question follows event: PENDING USER CONSENT HANDOFF

Completed detail copy correct: PENDING USER CONSENT HANDOFF

## Remaining Issues

The Simulator app is at the local-login consent screen. The user must personally tick “我已阅读并同意 隐私政策 与 用户协议” and complete local login before visual QA can continue. No automated or database correctness issue remains open.

## Final Gate

Gates 1-19 pass. Gate 20, real Simulator QA, is pending the required user consent handoff. Therefore the result remains PARTIAL until the five Simulator checks above pass.
