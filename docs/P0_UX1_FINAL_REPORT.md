# P0-UX1 Final Report

## Scope

P0-UX1 upgrades the existing runtime UGUI experience without changing backend contracts, database schema, pet facts, or D01-D04 story rules. The work keeps the TEXT_FIRST product model: pet visual anchor first, then natural-language state, story, chat, and shared diary.

## Delivered Experience

- Login: one clear quick-start CTA; local mock-account access remains available but visually secondary.
- Adoption: cat/dog selection uses a checkmark, label, colour, focus state, validation, disabled CTA, and distinct cat/dog response tones.
- Home: pet-first framing, natural-language status, story card, direct chat, compact history entry, and diary entry.
- Chat: scrollable history, user/pet bubbles, dedicated proactive/story cards, sending state, retry, composer focus, and keyboard avoidance.
- Diary: reading-first list, empty state, content cards, long-body scroll, and quiet reading presentation.
- Event: one primary recommendation, lower-emphasis alternatives, and one primary completed-result action.
- States: product-language loading, network error, retry, Toast, disabled buttons, and focus feedback.

## Shared System

- `UiDesignTokens.cs` defines semantic palette, typography tiers, spacing, radii, component dimensions, and motion values.
- `AppController.UiComponents.cs` owns reusable runtime UGUI factories for panels, text, buttons, inputs, scroll body, chips, progress, and Toast.
- `UiFeedbackAudio.cs` generates lightweight tap and species-select feedback without third-party licensed sound files.
- `KeyboardAvoidance.cs` shifts composer controls using `TouchScreenKeyboard.area`; QA exercises the same anchor path through a scoped inset override.

## Evidence

- Before: `docs/ui-review/before/` contains 21 preserved real Unity baseline captures.
- After: `docs/ui-review/after/` contains 13 final representative captures.
- Cat real flow: `client-unity/VisualQA-UX1-FLOW-CAT/`.
- Dog real flow: `client-unity/VisualQA-UX1-FLOW-DOG/`.
- Multi-size CAT/DOG home: `client-unity/VisualQA-UX1-RESPONSIVE/`.
- Chat, diary, event, adoption, login, state, and regression evidence remain in their `client-unity/VisualQA-UX1-*` directories.

## Verification

- Unity batch compile and macOS build completed with `Build Finished, Result: Success`.
- Cat and dog real-service flows completed through login/adoption, home, message, proactive recall, and history-backed home.
- Responsive home QA covers 360x800, 375x667 (macOS window rounding produces 376x668), 390x844, and 430x932.
- QA test users with the `visual-qa-*` device prefix were removed after validation. The active server profile does not expose the optional dev-clock endpoint, so no DevClock override was active to reset.

## Residual Device Check

The composer keyboard layout is verified through its runtime inset path and deterministic visual QA. A final iOS/Android physical-device touch/keyboard pass remains recommended before external distribution, because this macOS workspace cannot present a native mobile keyboard.
