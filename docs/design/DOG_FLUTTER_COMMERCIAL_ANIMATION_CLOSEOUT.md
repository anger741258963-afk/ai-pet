# DOG Flutter Commercial Animation Closeout

Status: `DOG_FLUTTER_COMMERCIAL_ANIMATION = COMPLETE_WITH_LIMITATION`  
Date: 2026-08-13  
Scope: DOG only; Flutter-native layered animation; no Rive, Java, database, Story state-machine, cat, or product-flow changes.

The earlier asset identity gate was explicitly waived for this implementation pass. The candidate pack was integrated as-is, with runtime clipping limited to the manifest's useful regions to hide isolated extraction remnants. The locked one-upright/one-folded-ear identity, warm gray/cream coat, brown eyes, and blue bandana remain unchanged.

## 1. Architecture

```text
server pet facts
  -> DogVisualStateResolver
  -> DogAnimationPresentation
  -> DogLayeredView
  -> DogMotionProfile + persistent/temporary timelines
```

`DogVisualStateResolver` owns state priority. The renderer consumes only presentation state and animation progress; it does not infer world facts or read Story waiting state.

## 2. Hybrid renderer and runtime assets

Runtime layers are in `flutter-client/assets/pets/dog_v2/layers_v2/`:

- eight complete state heads;
- left/right eyelids and open mouth;
- `reference_full_character_1024.png` fallback;
- `layout_manifest.json`.

All runtime PNGs are 1024 x 1024 RGBA with transparent and visible pixels. Final production rendering uses the locked reference's masked lower silhouette and tail plus state head, eyelid, and mouth layers. Independent `body_base` and `tail` were identity-QA rejected because their joins and width altered the approved silhouette. They remain as source material but are not bundled. `pubspec.yaml` uses an explicit runtime whitelist, so pose sheets, atlases, source views, and rejected independent layers are excluded.

## 3. Pivots and motion

Normalized pivots are centralized in `DogLayerPivots`; profiles are centralized in `DogMotionProfile`. Persistent breathing/head/tail motion is separated from blink, talking, tap, and Care reaction timelines. Tap is additive and does not reset breathing.

Supported visual states:

```text
neutral, happy, excited, worried, sad, curious,
sleepy/resting, sleeping, walking, playing, eating,
headTouch, cheekTouch, keepCompany
```

## 4. Blink, talking, and tap

- Blink uses the two supplied eyelid layers on the neutral head, a 2.8-6.2 second normal interval, a slower resting cadence, and a 10% double-blink chance.
- Talking uses the supplied open-mouth overlay with irregular 70-320 ms syllable/pause timing and returns to neutral immediately.
- Tap uses its own short body/head transform sequence.
- Pixel-difference widget tests prove that these signals alter rendered DOG pixels.

State heads that already contain their own expression do not receive the neutral eyelid overlays; this prevents duplicated eyes on Care and resting states.

## 5. Care reactions and refusal

Feed, play, head touch, cheek touch, and companionship have distinct motion profiles. `CarePresentationResult` is the single accepted/refused predicate. `REFUSED`, ineffective results, and saturated results cannot render positive hearts, companionship glow, or a positive DOG pose.

After an accepted reaction, Home keeps the temporary pose until authoritative Home refresh completes (with a safe timeout), then resolves the latest server behavior. Interaction Care refreshes Home and the touch profile before returning. Care feedback does not advance Story state.

## 6. State and event isolation

Priority remains:

```text
accepted Care/Touch reaction
SLEEPING
PLAYING/EATING/WALKING
RESTING
CURIOUS
mood
NEUTRAL
```

Event and Today surfaces pass explicit neutral DOG state and do not inherit a stale shared Home reaction. Story waiting status is not an input to `DogVisualStateResolver`.

## 7. Scene, avatar, fallback, and performance

- Server scene period is the single source for greeting, scene image, label, and ambient tone; unsupported scene protocol versions use the same daytime fallback throughout.
- Existing scene anchors are preserved; DOG uses `BoxFit.contain`, a stable foot baseline, and a state-aware soft contact shadow.
- Chat/Profile avatars use formal expression busts. Runtime fallback is expression -> official DOG V2 reference -> generic pet icon; no old orange DOG path is used.
- Full-scene assets are decoded by path and isolated behind `RepaintBoundary`; precache is limited to the reference, neutral/current head, and thumbnail.
- Debug-only route `/dev/dog-animation` exposes every state, visible bounds, scene scale, play/pause/replay, and 0.5x/1x speed without adding a production page.

## 8. Tests and simulator QA

- `flutter analyze`: PASS, 0 issues.
- `flutter test`: PASS, 296/296.
- iPhone 16 Pro `flutter drive`: PASS, 4/4 integration lifecycle results.
- Automated coverage includes transparent/aligned assets, real state-head swaps, pixel differences, blink/talking/tap, refusal truth, authoritative restore, event isolation, avatar fallback, cat isolation, small/large phone bounds, and scene-time consistency.

Final simulator evidence is under `docs/qa/evidence/DOG_V2_FINAL/`; see `DOG_FLUTTER_FINAL_VISUAL_POLISH.md` for the complete screenshot/video index, five visual rounds, frame timing, and release rating.

- `dog_anim_neutral.png`, `dog_anim_happy.png`, `dog_anim_worried.png`, `dog_anim_sleeping.png`;
- `dog_anim_blink_open.png`, `dog_anim_blink_closed.png`;
- `dog_anim_talking_closed.png`, `dog_anim_talking_open.png`;
- `dog_anim_touch_head_peak.png`, `dog_anim_touch_cheek_peak.png`, `dog_anim_play_peak.png`, `dog_anim_feed_peak.png`, `dog_anim_company_peak.png`, `dog_anim_refused.png`;
- `dog_anim_lake_night.png`, `dog_anim_forest_sunset.png`, `dog_anim_sleep_corner_night.png`;
- adoption, chat, and profile screenshots.

## 9. Known limitation

`TRUE_SLEEPING_BODY_POSE = MISSING`.

The supplied body is seated, so sleeping currently uses a quiet dozing head, slower motion, and a wider/softer shadow. It does not fake a horizontal sleeping pose using a large rotation or squash. This is the only accepted visual limitation in this closeout.

## P0/P1 closeout matrix

| Issue | Fix | Verification | Result |
| --- | --- | --- | --- |
| P0-1 one full-body raster | Real body/tail/state-head Flutter composition | asset + pixel + simulator tests | PASS |
| P0-2 refused positive Care | unified accepted predicate | refusal widget/state tests | PASS |
| P0-3 avatar fallback | expression -> V2 reference -> icon | fallback test | PASS |
| P1-1 Care cached restore | hold reaction through authoritative refresh | Home regression test | PASS |
| P1-2 Interaction stale state | refresh Home/profile before return | Flutter tests | PASS |
| P1-3 dead blink/talking/tap | real overlay/transform timelines | pixel-difference tests | PASS |
| P1-4 event stale global state | explicit neutral event renderers | route regression test | PASS |
| P1-5 avatar policy | unified formal avatar renderer | cross-page usage test | PASS |
| P1-6 time authorities | one effective server scene period | resolver tests | PASS |
| P1-7 shadow/posture | state-aware shadow; seated dozing documented | simulator QA | PASS WITH LIMITATION |

## Final result

```text
DOG_FLUTTER_COMMERCIAL_ANIMATION = COMPLETE_WITH_LIMITATION
LIMITATION: TRUE_SLEEPING_BODY_POSE_MISSING
```
