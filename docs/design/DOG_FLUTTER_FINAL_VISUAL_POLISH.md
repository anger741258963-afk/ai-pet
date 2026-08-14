# DOG V2 Flutter Final Visual Polish

Status: `PASS_WITH_LIMITATION`  
Date: 2026-08-13  
Scope: DOG-only Flutter-native commercial visual polish; no Rive, Java, database, CAT renderer, product flow, or world-fact changes.

## Final implementation

- Audited visible alpha bounds: reference canvas `1024 x 1024`, content `(284,175)-(767,875)`, visible height `700/1024`, baseline `875/1024`.
- Scene sizing uses visible content height rather than transparent canvas size. Lake House targets 55-56%, Mist Forest 56-57%, Sleep Corner 50-51%.
- Adoption normalizes DOG against CAT audited alpha height. Computed visible-height mismatch is 0%, below the 8% gate; CAT rendering itself is unchanged.
- Renderer uses the locked reference's masked lower silhouette/tail with high-value state heads, eyelids, and talking mouth. Independent body/tail layers were identity-QA rejected and excluded from the production bundle.
- Head/neck overlap was tapered and repeatedly screenshot-checked. Head rotation remains small; the independent tail is disabled, so no unsafe tail-root transform is possible.
- Natural idle cycles vary between 3.8 and 5.2 seconds for primary states. A deterministic injectable random source schedules one low-intensity head/tail accent every 6-14 seconds.
- Blink is 300 ms normally, slower while resting, randomized 2.8-6.2 seconds, with a 10% double blink. Talking uses irregular cadence and resets neutral immediately.
- Happy/excited states receive one-shot entry energy then settle into a calmer loop. Care reactions are temporary and saturated/refused results remain visually restrained.
- Soft state-aware elliptical contact shadow and scene-period ambient filters preserve grounding without recoloring the source asset.
- Reduce Motion freezes ambient loops while preserving immediate expression/state changes. Timers/controllers are cancelled on disable and dispose.
- `/dev/dog-animation` includes all states, visible bounds, scene scale, pause/play/replay, and 0.5x/1x speed.

## Five visual polish rounds

| Round | Main finding | Action | Result |
| --- | --- | --- | --- |
| 1 | Full-width crop created a body/tail seam | Rejected crop strategy | Identity 7.0/10 |
| 2 | Full reference under state head exposed a second upright ear | Split head from reference silhouette | Identity 7.2/10 |
| 3 | Split lower silhouette removed double ear and preserved body/tail | Kept hybrid approach; tuned anchors | Identity 8.8/10 |
| 4 | Scene scale passed, but a small shoulder/bandana crop edge remained | Tightened upper body and tail masks | Identity 8.4/10 |
| 5 | Mask overlap restored shoulder fur and removed rectangular gaps | Final screenshots/videos/tests | Identity 9.0/10 |

Final review ratings:

| Dimension | Rating |
| --- | ---: |
| Character prominence | 8.8 |
| Identity fidelity | 9.0 |
| Motion naturalness | 8.7 |
| State readability | 8.9 |
| Grounding / scene fit | 8.8 |
| Interaction feedback | 8.7 |

All final dimensions are at least 8.5.

## Verification

- `flutter analyze`: PASS, 0 issues.
- `flutter test`: PASS, 296/296.
- `flutter build ios --simulator --debug`: PASS; generated app 174 MB (debug simulator), bundled DOG assets 2.5 MB.
- iPhone 16 Pro simulator `flutter drive` visual lifecycle: PASS, 4/4.
- Video capture integration modes (showcase/lake/forest/sleep): PASS.
- macOS profile frame timing: 367 frames, p95 `2.84 ms`; steady-state 60fps budget passed. The 381.64 ms worst frame was first-launch/resource warm-up.
- iOS simulator profile build is unsupported by Flutter/Xcode (`release/profile builds are only supported for physical devices`); no connected physical iPhone was available. iPhone simulator debug visual/functional drive passed and this limitation is not reported as a product defect.
- Generated iOS simulator bundle inspection confirms DOG production assets total 2.5 MB. The 6.3 MB source directory stays in-repo, but pose sheets, atlases, source views, and rejected body/tail layers are not bundled.
- No legacy orange DOG path remains in formal DOG rendering. Fallback order is state layer -> locked DOG V2 reference -> generic pet icon.

## Evidence

Root: `docs/qa/evidence/DOG_V2_FINAL/`

- Final scenes: `screenshots/dog_final_lake_day.png`, `dog_final_lake_night.png`, `dog_final_forest_day.png`, `dog_final_forest_sunset.png`, `dog_final_sleep_corner_night.png`.
- Product surfaces: `screenshots/dog_v2_adoption.png`, `dog_v2_chat.png`, `dog_v2_profile.png`.
- State frames: `showcase/dog_anim_*.png`, including blink, talking, refusal, and touch-head start/peak/settle.
- Showcase: `showcase/dog_showcase_20s.mp4` (exactly 20 seconds).
- Home videos: `videos/dog_home_lake_house_10s.mp4`, `dog_home_mist_forest_10s.mp4`, `dog_home_sleep_corner_10s.mp4` (exactly 10 seconds each).
- Iteration record: `before_after/round1`, `round2`, `round3`, and `round5`.

## Accepted limitation

`TRUE_SLEEPING_BODY_POSE_MISSING`.

The supplied pose sheet contains lying/sleeping candidates, but they do not preserve the locked blue-bandana identity cleanly enough for production extraction. The app therefore uses a seated DOZING presentation with slower motion and a softer, wider shadow. No fake rotation or squash is used. This is the only accepted product limitation.

## Release verdict

```text
DOG_V2_FINAL_VISUAL_POLISH = PASS_WITH_LIMITATION
LIMITATION = TRUE_SLEEPING_BODY_POSE_MISSING
```
