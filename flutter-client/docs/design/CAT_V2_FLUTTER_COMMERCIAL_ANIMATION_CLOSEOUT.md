# CAT V2 Flutter Commercial Animation Closeout

## Scope and source

- Formal source: `assets/pets/cat_v2/`, copied from the supplied CAT V2 package.
- Legacy `assets/pets/cat/` is retained on disk as a rollback backup but is no longer bundled or referenced at runtime.
- Runtime access is centralized in `CatAssetRegistryV2`; `pubspec.yaml` lists only its formal reference, expression, manifest, state-head, eyelid, and talking-mouth assets.
- CAT V2 is Flutter-native layered PNG rendering. No Rive file or state machine was created or modified.

## Presentation contract

- `CatVisualStateResolver` maps only real behavior, status, mood, and accepted Care feedback. It does not accept story/event attention input.
- `CatLayeredView` uses the approved reference for body/tail and aligned state-heads for expression. This prevents raw layer seams and keeps one consistent CAT identity.
- Neutral motion is 4.2–5.5s and intentionally minimal. Happy/curious/interaction motion stays restrained; talking uses irregular 90–170ms open and 80–180ms closed cadence with occasional pauses.
- Blinks are 3–7s; sleepy states and a subset of idle cycles use a 700ms slow blink.
- Alpha-derived visible reference bounds: `x=235..790`, `y=201..883` on the 1024 canvas. Home scene scale uses these bounds per scene family.

## Known asset limitation

`TRUE_SLEEPING_BODY_POSE_MISSING`: the supplied CAT V2 pose sheet does not contain a production-safe lying/curl body pose aligned to the formal reference. `SLEEPING_PRESENTATION = DOZING_V1`: sleepy eyes, reduced motion, no fake rotation or generated replacement art.

## Visual QA

Three simulator polish rounds were completed on iPhone 16 Pro:

1. `showcase/round1-cat.png` — baseline identity/scale review; found shadow too low.
2. `showcase/round2-shadow.png` — corrected contact-shadow baseline.
3. `showcase/round3-head-touch.png` — found state-head tail overlap.
4. `showcase/round4-head-touch-fixed.png` — narrowed head clip; overlap removed.

Scene evidence:

- `screenshots/scene-lake-house.png`
- `screenshots/scene-mist-forest.png`
- `screenshots/scene-sleep-corner-dozing.png`

Evidence root: `docs/qa/evidence/CAT_V2_FINAL/`.

Dynamic evidence: `videos/sleep-corner-dozing.mov`.

## Verification

- `flutter analyze` — passed.
- Cat/DOG focused widget and asset tests — passed (13 tests).
- Full `flutter test` — passed (301 tests).
