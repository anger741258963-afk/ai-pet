# Pet Speech & Event Read Lifecycle Fix Report

## Result

`PET_SPEECH_EVENT_READ_FIX = PARTIAL`

Flutter implementation and targeted regression tests pass. The Java module cannot currently compile because an unrelated, pre-existing workspace change added `currentMessage` to `ConversationContext` without updating `ConversationContextBuilder`; therefore the full Java test suite and live REST verification remain blocked.

## Talking Root Cause

`home_page.dart` and `chat_page.dart` set `showTalking()` as soon as a reply request succeeded. That state could outlive the one-time typewriter widget, especially on page disposal or a skipped/rebuilt reply. A static snapshot bubble had no matching lifecycle end.

The repair starts Talking only while a newly arrived reply is actually revealed. It ends on reveal completion, cancellation, app backgrounding, error handling, and page disposal. Sleeping and outing states reject a reply-reveal talking signal.

## Event Read Lifecycle

- Added persisted `pet_event_record.result_read_at` through `V20260809__event_result_read_lifecycle.sql`.
- Added `POST /api/pets/{petNo}/events/{recordId}/read` with ownership validation.
- Only a `COMPLETED` event may be acknowledged; the update uses `COALESCE` so repeated reads retain the first timestamp and do not change status, result, or completion time.
- Event Detail calls the endpoint only after its completed result loads successfully, then refreshes the shared home snapshot.
- `EventPresentationResolver` now maps the server timestamp to `COMPLETED_UNREAD` or `COMPLETED_READ`; the chat header and tab badge use that shared presentation state.

## Validation

- `flutter analyze`: PASS.
- Full `flutter test`: PASS (184 tests).
- Targeted Flutter widget/controller suites: PASS (68 tests).
- Isolated MySQL migration: PASS. The temporary database verified `result_read_at` and its index, first-read persistence, repeat-read idempotency, and rejection of a waiting event by the guarded update predicate. The temporary database was dropped after verification.
- `mvn -f server-java/pom.xml test`: BLOCKED before tests by the unrelated `ConversationContextBuilder` constructor mismatch described above.

## Remaining Work

After the existing conversation-workspace compile mismatch is reconciled, run the full Maven suite and exercise the new REST endpoint against the isolated database. No Flutter local preference or event-read workaround was added.
