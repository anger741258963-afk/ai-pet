# P0 Chat Fallback Refactor Execution

## Audit before the change

`PetService` delegates normal replies to `GeneralAiReplyWorkflow`; that workflow persisted a pending PET row before calling `PetReplyOrchestrator`. `IntentReplyFallback` supplied a generic companion sentence for `OPEN_COMPANION_CHAT`. When the provider was unavailable, timed out, returned an empty result, or was rejected by output validation, the orchestrator converted that fallback into a normal successful PET reply and `finalizeReply` consumed the reserved quota.

The affected paths were:

| Situation | Previous result | Corrected result |
|---|---|---|
| Unrecognised normal chat | Generic companion fallback could be persisted | `LLM_CONVERSATION` calls the provider |
| Provider unavailable, timeout, empty/rejected output | Generic companion fallback could be persisted and quota consumed | `CHAT_PROVIDER_UNAVAILABLE`, reservation released, Flutter keeps a retryable user bubble |
| Hard facts, event facts, memory commands | Provider was unnecessarily involved | Rule-owned deterministic reply route |
| Input/output safety | Safety service route | Kept separate; not mapped to companion fallback |
| Prompt construction error | Unhandled provider-style failure | Reservation release and retryable failure |

The fixed generic sentence is no longer a user-visible normal-response fallback. The remaining provider-context placeholder is never persisted as a successful PET message.

## Implemented routing

1. Safety remains before the general reply workflow.
2. `PetProfileSettingsService` resolves gender query/proposal/confirm/cancel before hard facts.
3. Hard facts, events and memory commands use a deterministic route.
4. `OPEN_COMPANION_CHAT` uses `LLM_CONVERSATION` and calls the provider when available.
5. Provider failure releases `chat_usage_record` reservation and deletes the provisional request rows, so the Flutter retry reuses the same request id without duplicate data or quota use.

## Authoritative profile scope

The authoritative `pet.gender` field supports `MALE`, `FEMALE`, and `UNSPECIFIED`. Proposed chat changes are first stored in `pet_profile_change_candidate` and require confirmation before updating `pet.gender`. `displayRole` is intentionally not stored independently in this iteration: it is a presentation derived from gender (`MALE` → 弟弟, `FEMALE` → 妹妹), avoiding two sources of truth.

## Diagnostics and bounded context

Each finalized PET reply metadata JSON records `replyRoute`, `replyReason`, `providerUsed`, `providerName`, `fallbackType`, `contextVersion=CHAT_CONTEXT_V2`, request id and selected shared-memory ids. The existing context remains bounded to eight recent messages and at most three relevant memories; profile gender is represented as natural language, not an output enum.
