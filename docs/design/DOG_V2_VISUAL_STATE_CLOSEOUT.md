# DOG V2 Visual State Closeout

Status: complete with sleeping-pose limitation (2026-08-13)

## State authority

DOG V2 presentation is resolved from server-owned `behavior`, `status`, numeric mood, and a short-lived accepted Care result. It never parses bubble text and Story waiting state is not an input.

| Priority | Product fact | DOG V2 state |
| --- | --- | --- |
| 1 | accepted `TOUCH_HEAD` / `TOUCH_CHEEK` | `headTouch` / `cheekTouch` |
| 1 | accepted `PLAY` / `FEED` / `KEEP_COMPANY` | `playing` / `eating` / `keepCompany` |
| 2 | `SLEEP`, `SLEEPING`, `ASLEEP` | `sleeping` |
| 3 | `PLAYING`, `EATING`, `WALKING` / outing | corresponding active state |
| 4 | `RESTING`, `REST` | `sleepy` |
| 5 | stable mood bands | `excited`, `happy`, `worried`, or `sad` |
| 6 | otherwise | `neutral` |

`REFUSED`, ineffective, and saturated Care results preserve the real base state and never trigger positive feedback. Temporary reactions remain visible until authoritative Home refresh completes, then return to the latest server behavior.

## Rendering

Full-scene DOG rendering uses the 1024 x 1024 transparent layer set in `assets/pets/dog_v2/layers_v2/`: independent tail, body, state head, neutral blink eyelids, and talking mouth. Motion profiles provide breathing, head/tail movement, tap, and Care sequences. Assets are clipped to the manifest's useful regions to suppress extraction remnants without recoloring or redesigning the character.

Formal small avatars use expression busts through `PetAvatarView`; fallback is official V2 reference, then generic pet icon. Cat assets and rendering are unchanged.

## Scene and lifecycle

- Scene protocol period owns greeting, image, label, and ambient tint.
- Existing lake-house, mist-forest, and sleep-corner anchors remain authoritative.
- Event/Today surfaces render explicit neutral state instead of inheriting shared transient Home state.
- All controllers/timers are disposed safely; DOG layers are behind `RepaintBoundary`.

## Verification

- `flutter analyze`: PASS, 0 issues.
- `flutter test`: PASS, 290/290.
- iPhone 16 Pro integration QA: PASS, 4/4.
- Evidence: `docs/qa/evidence/DOG_V2/`.

Known limitation: the pack has no horizontal sleeping body. Sleeping is intentionally presented as seated dozing rather than faked with a large transform.
