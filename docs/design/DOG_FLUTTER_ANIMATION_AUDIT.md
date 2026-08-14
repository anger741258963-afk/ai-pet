# DOG Flutter Animation Audit

Status: `NEEDS_FIX`  
Audit date: 2026-08-12  
Scope: current DOG Flutter animation/resource path, related server DTOs, scene/Care/Touch integration, page usage, fallback, performance, and tests.  
Method: read-only inspection of the current working tree. No implementation or asset was changed.

## 1. Audit boundary and evidence convention

This report treats current source code as authority. `docs/design/DOG_V2_VISUAL_STATE_CLOSEOUT.md` is compared only after the runtime path is established.

Each factual statement names the source file and class/method. `UNKNOWN` means the behavior cannot be proved from the inspected code or current automated assertions.

The working tree was already dirty before this audit. This report does not attribute existing edits to the audit and does not modify them.

## 2. Actual data flow

```text
Server
  GET /api/pets/{petNo}/state
    StateView.location
    StateView.action              <-- Flutter resolver calls this "behavior"
    StateView.status
    StateView.mood
    StateView.scene.family/timePeriod/version

  POST /api/pets/{petNo}/care-actions
    CareActionView.actionType
    CareActionView.reactionCode
    CareActionView.repeatStage
    CareActionView.effective
    CareActionView.responseText
             |
             v
Flutter transport/models
  PetApi.state / PetApi.careAction
  PetStateView / CareActionView
             |
             v
Client state
  HomeState.snapshot (server-authoritative snapshot)
  CareVisualFeedback (short-lived local reaction)
  PetAnimationController (shared in-memory compatibility state)
             |
             v
Presentation resolver
  DogVisualStateResolver.resolve
    Care reaction > sleeping > active action > resting > mood > neutral
  DogVisualStateResolver.intensity
             |
             v
Renderer
  PetHeroCard -> PetAnimatedView -> _buildDogReference
             |
             v
DOG asset
  reference_full_character.png for every full-body state
  expression_*.png for PetAvatarView
             |
             v
Flutter motion
  _DogMotion + AnimatedSwitcher + AnimatedScale/AnimatedSlide
  CareSceneOverlay for food/toy/heart/rest/company effects
```

### 2.1 Server-owned facts

| Fact | Source | Actual use |
| --- | --- | --- |
| `location` | `server-java/.../ApiModels.java:92-99`, `StateView`; decoded by `PetStateView.fromJson` in `flutter-client/lib/models/api_models.dart:359-384` | Display copy and server scene resolution. It is not an input to `DogVisualStateResolver`. |
| `action` | Same DTO and decoder | Passed as `behavior:` by `HomePage` at `home_page.dart:730-737`. This is the real behavior input; there is no separate Flutter `behavior` field. |
| `status` | Same DTO and decoder | Sleeping/walking/resting priority and outing visibility. |
| `mood` | Same DTO and decoder | Numeric fallback after action/status. |
| `scene` | `ApiModels.SceneView` at `ApiModels.java:86-99`; produced by `PetSceneResolver.resolve` at `PetService.java:336-339` | Background family, time variant, pet tint, anchors. |
| Care result | `ApiModels.CareActionView` at `ApiModels.java:281-287`; decoded at `api_models.dart:761-795` | Temporary pose semantics, intensity, overlay, bubble, and duration. |
| Touch result | `TouchReactionView` at `api_models.dart:798-817` | Used only by the compatibility interaction page. |

`PetApi` performs the state and Care requests at `flutter-client/lib/core/api/pet_api.dart:68-90`. `HomeState.refresh` fetches state and Care in parallel, rejects stale refresh completions with `_requestVersion`, and replaces its snapshot only when the newest request completes (`home_state.dart:59-123`).

### 2.2 Flutter-only presentation state

| State | File / class | Lifetime |
| --- | --- | --- |
| `DogVisualState` | `flutter-client/lib/pet/visual/dog_visual_state.dart:3-18` | Derived presentation value; not sent to the server. |
| `DogReactionIntensity` | Same file, lines 20 and 74-79 | Derived from `repeatStage`; temporary presentation only. |
| `DogAmbientTone` | Same file, line 22 | Derived from server `scene.timePeriod`; presentation only. |
| `CareVisualFeedback` | `flutter-client/lib/features/home/home_page.dart:1069-1165` | Exists for 1.1, 1.8, or 2.2 seconds. |
| `PetAnimationController` | `flutter-client/lib/pet/animation/pet_animation_controller.dart` | Shared in-memory compatibility state. It is not server state and is not persisted. |
| `_dogReactionState` | `InteractionPage` at `interaction_page.dart:34-40` | Local 1.2 second Touch reaction. |

The durable client value is the latest `HomeState.snapshot`; Care/Touch reaction state is temporary. The client does not persist `DogVisualState`.

## 3. Actual state priority

`DogVisualStateResolver.resolve` is the sole DOG business-fact resolver (`dog_visual_state.dart:26-72`). The real order is:

1. A non-refused Care `reactionAction`: `TOUCH_HEAD`, `TOUCH_CHEEK`, `PLAY`, `FEED`, `KEEP_COMPANY`.
2. Sleeping from `status` or `action`: `SLEEP`, `SLEEPING`, `ASLEEP`.
3. Active `action`: play, eat, walk/outing/exploring.
4. Rest from `action` or `status`: `REST`, `RESTING`, `KEEP_COMPANY`.
5. Curious action: `OBSERVE`, `OBSERVING`, `CURIOUS`.
6. Mood, in this code order: `>=82 excited`, `>=68 happy`, `<25 sad`, `<40 worried`.
7. `neutral`.

This substantially matches the requested priority. Two details matter:

- The input named `behavior` is populated from server `action`, not a distinct field (`home_page.dart:730-733`).
- `repeatStage` is accepted by `resolve` but is not read inside that method. Intensity is resolved separately by `DogVisualStateResolver.intensity`.

Story/event fields, `pendingDecision`, `displayState`, quick questions, and chat badges are absent from the resolver, so they cannot directly override DOG behavior.

## 4. Full DOG visual-state matrix

All full-body rows below use the same runtime resource:

`assets/pets/dog_v2/reference_full_character.png`

This is selected unconditionally for DOG views larger than 96 px in `_buildDogReference` (`pet_animated_view.dart:375-403`). There is no `assets/pets/dog_v2/poses/` directory in the current checkout.

| Visual state | Source condition | Resource | Flutter motion | Loop / one-shot | Duration | Return state |
| --- | --- | --- | --- | --- | --- | --- |
| `neutral` | No higher-priority condition | full-character reference | ±0.3% Y breathing, Y scale 1.000-1.004 | loop | 3033 ms | Until server/controller input changes |
| `happy` | mood 68-81 | same reference | 0 to -0.8% Y, X scale to 1.008, Y scale to 1.012 | loop | 1200 ms | Until input changes |
| `excited` | mood >=82 | same reference | ±0.8% X, up to -2.4% Y, ±0.012 rad, scale to 1.018/1.020 | loop | 1200 ms | Until input changes |
| `worried` | mood 25-39 | same reference | ±0.5% X, rotation -0.021 to -0.003 rad, Y scale .988 | loop | 2800 ms | Until input changes |
| `sad` | mood <25 | same reference | static +1.5% Y, -.012 rad, Y scale .97 | loop controller, visually static | 2800 ms | Until input changes |
| `sleepy` | `REST`/`RESTING`/`KEEP_COMPANY` | same upright reference | Y .4%-1.2%, rotation -.013 to -.003 rad, Y scale .985-.989 | loop | 4400 ms | Until input changes |
| `sleeping` | `SLEEP`/`SLEEPING`/`ASLEEP` | same upright reference | Y 1.7%-2.3%, rotation -.025 rad, X scale 1.015, Y scale .955-.959 | loop | 4400 ms | Until input changes |
| `curious` | observe/curious action | same reference | ±0.3% X, rotation .008-.024 rad | loop | 3033 ms | Until input changes |
| `playing` | play action or accepted Care PLAY | same reference | ±2.2% X, up to -3.5% Y, ±.020 rad, Y scale to 1.025; amplitude uses reaction intensity | persistent action: loop; Care: bounded by feedback | 1200 ms cycle; Care lasts 2200 ms | Care returns to cached snapshot, then refresh; persistent action waits for server change |
| `eating` | eat action or accepted Care FEED | same reference | 0-2.5% down, 0 to -.018 rad, Y scale 1-.98 | persistent action: loop; Care: bounded | 4400 ms cycle; Care lasts 1800 ms | Same rule as playing |
| `walking` | walk/outing/exploring action/status | same reference | ±1.4% X, up to -.8% Y, ±.008 rad | loop | 3033 ms | Until input changes; Home hides pet for outing status |
| `headTouch` | accepted `TOUCH_HEAD` | same reference | 0-2.2% down, X scale to 1.015, Y scale to .98 | bounded by Care/Touch owner | 1200 ms cycle; Home 1100 ms; Interaction 1200 ms | Cached snapshot / current Interaction snapshot |
| `cheekTouch` | accepted `TOUCH_CHEEK` | same reference | 0-2.2% right, 0-.025 rad, X scale to 1.012 | bounded | Same as head touch | Same as head touch |
| `keepCompany` | accepted `KEEP_COMPANY` | same reference | slow Y drift, fixed lean, Y scale .985-.989 | bounded by Care; persistent REST maps to `sleepy`, not this state | 4400 ms cycle; Care lasts 2200 ms | Cached snapshot, then refresh |

Motion values come from `_DogMotion.sample` (`pet_animated_view.dart:656-756`). State-to-cycle mapping comes from `_effectiveBase` (`pet_animated_view.dart:149-175`) and durations from `PetAnimationTimeline.durations` (`pet_animation_timeline.dart:11-16`). `_base.repeat()` supplies linear repeating progress; the motion uses sine waves rather than a `CurvedAnimation` (`pet_animated_view.dart:208-227`, 671-756).

### 4.1 Recovery after Care/Touch

Actual Home sequence (`HomePage._submitCareAction`, `home_page.dart:358-387`):

```text
POST Care
  -> set _careFeedback
  -> wait feedback.duration
  -> clear _careFeedback
  -> renderer immediately falls back to the existing cached HomeState.snapshot
  -> show response bubble
  -> GET state/care via HomeState.refresh
  -> replace snapshot with latest server state
```

Therefore the immediate return target is **the old/current cached snapshot**, not necessarily the latest server state. The latest state arrives only after the subsequent network refresh. If another refresh completes during the reaction, the reaction still wins and the cleared reaction returns to that newer snapshot.

Actual Interaction-page sequence (`InteractionPage._showDogReaction`, `interaction_page.dart:104-125`): after 1200 ms it clears `_dogReactionState` and resolves from the current `HomeState.snapshot`. Care-mode Touch does not refresh `HomeState`; it only reloads the Touch profile (`interaction_page.dart:67-81`).

## 5. Resource-use audit

`pubspec.yaml:69-72` bundles the whole `assets/pets/dog_v2/` directory. The directory is currently about 4.1 MB on disk.

| Resource/group | Runtime used | Used where | Purpose |
| --- | --- | --- | --- |
| `reference_full_character.png` (240x325 RGBA) | YES | Every full-body DOG renderer; avatar/thumbnail fallback | Only production full-body raster |
| `expression_neutral.png` | YES | Every current DOG `PetAvatarView`; compact `PetAnimatedView` thumbnail | Neutral bust/avatar |
| `expression_happy/sad/worried/sleepy/curious/excited.png` | Reachable but no current page passes a non-neutral `dogVisualState` to `PetAvatar` | Registry and tests; all are also precached by every DOG `PetAnimatedView` | Intended expression busts |
| `expression_open.png` | NO display path | Included in `expressionAssets` and precached | No `avatarAsset` switch branch returns it |
| `body/head/ear/eye/pupil/eyelid/brow/mouth/paw/tail/bandana` | NO for DOG | Registered in `DogAssetRegistry.layers`; bundled and asset-tested | Future rig inputs. `DogVisualConfig.alignedLayerCanvas=false` prevents `_buildLayers`. |
| `manifest.json` | NO production parse | Asset test loads it | Future rig metadata |
| `animation_spec.json` | NO production parse | Constant only | Future animation reference; runtime timing differs |
| `pose_sheet.png` | NO | Bundled only | Reference sheet, not runtime pose |
| `expression_sheet.png` | NO | Bundled only | Reference sheet |
| `reference_front/3q/side/back.png` | NO | Bundled only | Art references |
| `asset_atlas.png` (~2.1 MB) | NO | Bundled only | No runtime atlas loader |
| `assets/pets/dog/` legacy folder | NO | No Flutter source reference; not listed in pubspec | Repository backup only |

`DogAssetRegistry` is the single path registry (`dog_asset_registry.dart:10-84`). The runtime decision not to compose cropped layers is explicit in `DogVisualConfig` (`dog_visual_config.dart:7-24`) and `PetVisualConfig.renderAssetPaths` (`pet_visual_config.dart:69-71`).

## 6. Flutter motion details

Values below are fractions of the square pet widget. Rotation is radians.

| State/motion | X | Y | Scale X | Scale Y | Rotation | Cycle | Curve/wave | Repeat |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- | --- |
| neutral breathing | ±.003 | ±.003 | 1 | 1-.004 pulse | 0 | 3033 ms | sine | yes |
| happy bounce | 0 | 0 to -.008 | 1-1.008 | 1-1.012 | 0 | 1200 ms | sine pulse | yes |
| excited | ±.008 | 0 to -.024 | 1-1.018 | 1-1.020 | ±.012 | 1200 ms | sine | yes |
| worried hesitation | ±.005 | 0 | 1 | .988 | -.021 to -.003 | 2800 ms | sine | yes |
| sad | 0 | .015 | 1 | .97 | -.012 | 2800 ms | static result | controller repeats |
| resting/sleepy | 0 | .004-.012 | 1 | .985-.989 | -.013 to -.003 | 4400 ms | sine | yes |
| sleeping | 0 | .017-.023 | 1.015 | .955-.959 | -.025 | 4400 ms | sine | yes |
| curious | ±.003 | 0 | 1 | 1 | .008-.024 | 3033 ms | sine | yes |
| playing FRESH | ±.022 | 0 to -.035 | 1 | 1-1.025 | ±.020 | 1200 ms | sine | yes while state exists |
| eating FRESH | 0 | 0-.025 | 1 | 1-.98 | 0 to -.018 | 4400 ms | sine pulse | yes while state exists |
| walking | ±.014 | 0 to -.008 | 1 | 1 | ±.008 | 3033 ms | sine | yes |
| head touch FRESH | 0 | 0-.022 | 1-1.015 | 1-.98 | 0 | 1200 ms | sine pulse | yes while state exists |
| cheek touch FRESH | 0-.022 | 0 | 1-1.012 | 1 | 0-.025 | 1200 ms | sine pulse | yes while state exists |
| keep company FRESH | 0 | .005-.013 | 1 | .985-.989 | -.008 | 4400 ms | sine | yes while state exists |

`FAMILIAR` multiplies only the `strength`-using components by .55; `SATURATED` supplies .16. Several state components do not use `strength`, so this is not a uniform whole-motion amplitude reduction.

Additional transitions:

- `AnimatedSwitcher`: 200 ms, `easeOutCubic` in and `easeInCubic` out (`pet_animated_view.dart:431-474`).
- Scene/Care translation: `AnimatedSlide`, 420 ms, `easeInOut` (`pet_animated_view.dart:291-294`; `app_theme.dart:81-90`).
- Scene/Care scale: `AnimatedScale`, 260 ms, `easeOutBack` (`pet_animated_view.dart:295-298`).
- DOG ambient tint: `ColorFiltered` with `BlendMode.softLight`; morning `0x0CFFD29B`, sunset `0x10FF9D78`, night `0x140F2865` (`pet_animated_view.dart:388-468`).

### 6.1 Blink, tap, and talking

`PetAnimatedView` owns `_blink` (333 ms), `_tap` (500 ms), `_talking` (1 s), and `_base` controllers (`pet_animated_view.dart:59-74`). For layered cats, blink opacity, mouth switching, and tap transforms are consumed by `_buildLayers`.

For DOG, `_buildDogReference` consumes only `_base.value`; it does not read `_blink.value`, `_tap.value`, `_talking.value`, `_effectiveTalking`, or `PetAnimationTimeline.tap`. Consequently:

- automatic DOG blink timers run but do not change pixels;
- DOG `tapRevision` starts a controller but does not add a tap motion;
- DOG reply/talking starts `_talking.repeat()` but does not change mouth or reference image.

## 7. Care animation audit

### 7.1 Per-action flow

| Action | Click/API | Accepted temporary state | Outer pet transform | Overlay | Duration | Bubble/refresh |
| --- | --- | --- | --- | --- | ---: | --- |
| FEED | Home button -> `POST care-actions` | `eating` | scale 1.025, Y +.025 | ramen/restaurant icon rises | 1800 ms | Server text appears after motion; then state/Care refresh |
| PLAY | Home button -> API | `playing` | scale 1.05, offset (.02,.01) | moving ball; bedtime icon on refusal | 2200 ms | Same |
| KEEP_COMPANY | Home button -> API | `keepCompany` | scale 1.025, Y +.018 | dim + lilac glow; rest icon on refusal | 2200 ms | Same |
| TOUCH_HEAD | Home pet/button -> region sheet -> API | `headTouch` | scale .97, Y +.035 | two hearts only for fresh accepted Touch; rest icon on refusal | 1100 ms | Same |
| TOUCH_CHEEK | Same | `cheekTouch` | scale 1.015, X +.045 | same heart/refusal rules | 1100 ms | Same |

The API/loading serialization is in `_openCareAction` and `_submitCareAction` (`home_page.dart:326-387`). Overlay drawing is in `CareSceneOverlay` (`home_page.dart:1167-1370`). The response bubble is shown for four seconds by `_showCareBubble` (`home_page.dart:424-437`).

### 7.2 Repeat-stage matrix

| Stage | Resolver intensity | Outer transform | Overlay | Heart | Haptic |
| --- | ---: | --- | --- | --- | --- |
| FRESH | 1.0 | full configured transform | full movement/size | two hearts for accepted Touch | medium impact |
| FAMILIAR | .55 | halfway between neutral and configured transform | .55 intensity | none | selection click |
| SATURATED | .16 value is passed, but explicit refusal usually prevents the temporary state | fixed scale .98 and X -.035 | refusal-specific icon; no company glow | none | selection click |

The refusal sets are inconsistent:

- `DogVisualStateResolver` treats `REFUSED` as refusal (`dog_visual_state.dart:81-88`).
- `CareVisualFeedback.fromResult` and `isRefusal` omit `REFUSED` (`home_page.dart:1080-1089`, 1136-1144).
- Home feedback does not inspect `CareActionView.effective`.

Thus an explicit `reactionCode=REFUSED` preserves the long-term DOG state but can still display positive scale/offset and positive overlay semantics.

## 8. Page and renderer usage

| Page/area | Full body | Animation source | Avatar | Overlay |
| --- | --- | --- | --- | --- |
| Adoption dog preview | YES | Per-card private `PetAnimationController`; selected dog calls `showHappy` | NO | NO |
| Home main scene | YES | Explicit `DogVisualStateResolver` from server snapshot + Care reaction | NO | Scene gradient, ambient pet tint, contact shadow, speech/status, Care overlay |
| Chat header | NO | None visible | neutral expression | Pending/completed event text only |
| Chat pet bubbles/thinking row | NO | None visible | neutral expression | Message UI only |
| Profile relationship card | NO | None | neutral expression, 84 px | NO |
| Pet profile | NO | None | neutral expression, 124 px | NO |
| Diary/memory card (`DiaryCard`) | NO | None | neutral expression, 72 px | NO |
| Shared/relationship memory page | NO | None | none in current page | NO |
| Growth page | NO | None | neutral expression | NO |
| Event notification/detail | YES | Shared global `PetAnimationController`; not resolved from page event/state | NO | Page card only |
| Today event | YES via `PetVisual` | Shared global controller | NO | Frame/card depends on wrapper |
| Interaction/Touch page | YES | Current Home snapshot + local 1.2 s reaction | NO | contact shadow; loading spinner |
| Login/bootstrap/onboarding character | YES | Shared controller; these flows call thinking/happy/sad/idle explicitly | NO | Page-specific frames |
| Debug scene preview | YES | Explicit compatibility `PetVisualState` override | NO | Scene controls |

Evidence: all `PetAnimatedView`, `PetAvatarView`, and `PetAvatar` call sites are enumerated by the current sources. Key files are `pet_type_selector.dart`, `home_page.dart`, `chat_page.dart`, `profile_relationship_widgets.dart`, `profile_secondary_pages.dart`, `interaction_page.dart`, `event_pages.dart`, `today_event_page.dart`, `growth_page.dart`, `login_page.dart`, `bootstrap_page.dart`, and `onboarding_pages.dart`.

No current production call passes a non-default `dogVisualState` to `PetAvatar`. The expression registry supports multiple states, but current page avatars remain neutral.

## 9. Scene integration

The Home stage is always a 3:2 `AspectRatio` capped at 720 logical px wide (`app_components.dart:475-504`). Pet size is `sceneWidth * petWidthFactor`, clamped to 112-276 px. The pet square is placed by `Alignment`; the image and shadow use bottom-center within that square.

| Family | Background variants | Pet anchor by time | Width factor | Visual scale/offset | Bubble anchor | Status anchor |
| --- | --- | --- | ---: | --- | --- | --- |
| lake house | `lake_house_{morning,day,sunset,night}.webp` | x -.02 to .04; y .18-.21 | .548 | 1.0 / (0,.01) | (.98,-.90) | (0,.96) |
| mist forest | `mist_forest_{morning,day,sunset,night}.webp` | x -.08 to -.04; y .22-.24 | .516 | .98 / (0,.015) | (.98,-.90) | (0,.96) |
| sleep corner | `sleep_corner_{morning,day,sunset,night}.webp` | (.08,.30), night y .31 | .451 | .94 / (0,.04) | (-.90,-.82) | (0,.96) |

All 12 specs are defined in `SceneAssetRegistry._specs` (`scene_asset_registry.dart:83-189`). Unknown family codes fall back to lake house. Protocol versions other than 1 fall back to lake-house day (`scene_asset_registry.dart:55-73`).

There is no separate outing background. Outing retains the resolved background but `HomePage` passes `hidePet=true` (`home_page.dart:749-757`).

### 9.1 Baseline, shadow, and future-pose limits

- Image alignment: `Alignment.bottomCenter`, `BoxFit.contain` (`pet_animated_view.dart:394-403`).
- Contact shadow: fixed left/right 23%, bottom 1.5%, height 6.5% of the pet square (`pet_animated_view.dart:410-430`). It does not change by state or posture.
- Sleeping uses the same upright raster and increases X scale to 1.015 while compressing Y. It is not a horizontal sleeping pose.
- The current renderer has no independent horizontal pose, so pose-specific overflow, sleep baseline, and wide-shadow behavior are `UNKNOWN` for future pose assets.
- Current tests prove the pet square stays inside the scene and that the bubble center is outside the pet rectangle; they do not prove ears are never covered in every scene/state.

## 10. Time and scene consistency

Server `PetSceneResolver` computes `SceneView.timePeriod` in the pet timezone with boundaries 05:00/09:00/17:00/20:00 (`server-java/.../PetSceneResolver.java:31-56`).

For protocol version 1, these three Home outputs use the same server `scene.timePeriod`:

1. Background variant: `SceneAssetRegistry.resolveProtocol` (`home_page.dart:530-534`).
2. Environment time label when status is not overriding it: `HomeContentResolver._environmentSummary` (`home_content_resolver.dart:333-359`).
3. DOG ambient tint: switch at `home_page.dart:741-748`.

Two split-source cases exist:

- Header greeting uses device `DateTime.now().hour`, not server `scene.timePeriod` (`home_content_resolver.dart:129-142`, 472-477). A device timezone different from the pet timezone can show a night greeting with a day scene.
- For unsupported scene protocol versions, the background falls back to lake-house day, but ambient tint and environment label still use the raw supplied `timePeriod`. A version-2 NIGHT payload can therefore render day background + night tint/label.

If `scene` is null, background/tint default to day while environment copy falls back to device hour. That is another concrete split.

## 11. AnimatedSwitcher effectiveness

Result:

`EFFECTIVE for child/transform-state transition; INEFFECTIVE as a distinct Pose cross-fade.`

Why:

- Child identity changes through `dog-v2-transition-{state}-{revision}` and `dog-v2-state-{state}` keys (`pet_animated_view.dart:431-473`). The 200 ms transition does run.
- The selected full-body asset remains `reference_full_character.png` for every state, and the inner image key remains `pet-reference-dog` (`pet_animated_view.dart:375-403`).
- The visible transition cross-fades two transformed instances of the same raster. It never switches from one full-body pose asset to another.

## 12. Animation lifecycle

| Event | Actual behavior |
| --- | --- |
| Widget enters | `_syncAnimationState` sets duration and starts `_base.repeat()` when `renderAnimatedPet=true`; auto-blink timer is scheduled for 2.5-6.0 s. |
| Production/test mode | `AppServices.production` defaults animation on; most widget tests use it off unless explicitly enabled (`app_services.dart:21-41`, test harness). |
| App background | Home completes a reply reveal, but `PetAnimatedView` has no lifecycle observer and does not explicitly stop controllers. Flutter frame scheduling/ticker behavior outside the code is not asserted here. |
| Tab switch | App uses `StatefulShellRoute.indexedStack` (`app.dart:122-151`). go_router 17.3.0 wraps inactive branches in `TickerMode(enabled:false)`, so tickers are muted while the Home widget is retained. Dart `Timer`-based auto-blink still exists. |
| State refresh | The constant Home pet key preserves the widget/controller. `didUpdateWidget` recomputes effective state and updates duration instead of recreating controllers. |
| Dispose | Auto-blink timer is canceled, model listener removed, and all four controllers disposed (`pet_animated_view.dart:258-267`). |
| Fast route/tab changes | Mounted checks guard timers and async UI writes. Home/Chat also cancel their own timers/listeners. No current test proves every cross-page global-controller ordering. |

## 13. Concurrency and race audit

### Care A followed by Care B

Home serializes Care from API start through feedback delay and refresh using `_careSubmittingAction`; all Care buttons are disabled while it is non-null (`home_page.dart:358-387`, 885-895). A second user action cannot normally start.

`_playCareFeedback` clears only when `identical(_careFeedback, feedback)`, so an older delayed completion cannot clear a newer feedback object (`home_page.dart:410-421`). Bubble timers are canceled and identity-checked (`home_page.dart:424-437`).

### Care plus independent state refresh

An independent refresh may replace `HomeState.snapshot` while Care feedback is active. The temporary reaction remains higher priority; when it clears, the renderer uses whichever snapshot is current. `HomeState._requestVersion` prevents an older refresh response from overwriting a newer request (`home_state.dart:45-123`).

### Interaction page

`submitting` prevents concurrent Touch requests, and `_reactionTimer` is canceled before a new local reaction (`interaction_page.dart:54-125`). The main risk is not callback ordering; it is restoration from a snapshot that Care mode does not refresh.

### Shared controller

Home, Chat, event pages, and several onboarding surfaces share one `PetAnimationController` from the app provider (`app.dart:300-302`). Home's explicit `dogVisualState` overrides the controller for DOG base motion, but event/today pages use the shared controller directly. A transient state written by another page can therefore be inherited by those full-body pages.

## 14. Fallback chain

| Failure | Actual chain | Old DOG possible? |
| --- | --- | --- |
| Full-body reference load fails | `reference_full_character.png` -> generic `Icons.pets` (`pet_animated_view.dart:394-403`, 495-496) | NO |
| Compact `PetAnimatedView` thumbnail fails | expression neutral/current -> full reference -> generic icon (`pet_animated_view.dart:480-496`) | NO |
| `PetAvatarView` expression fails | expression -> full reference (`pet_avatar_view.dart:59-79`) | NO |
| `PetAvatarView` fallback reference also fails | No second `errorBuilder`; generic icon is not reached | NO, but avatar failure is unhandled |
| Scene background fails | Solid `AppColors.petStageSurface` (`app_components.dart:508-520`) | N/A |

No `assets/pets/dog/` path is referenced by current Flutter sources, and pubspec does not bundle that directory.

## 15. Performance facts

- Full-body source is only 240x325 but can be displayed in a 276 logical-pixel square. On high-DPR devices it is upscaled; visible sharpness risk is real, although memory cost is modest.
- Avatar sources are about 155x200. `PetAvatarView` uses a device-pixel `ResizeImage` capped at 512 (`pet_avatar_view.dart:43-78`), but the 124 dp profile avatar can still request far more pixels than the source contains.
- Every DOG `PetAnimatedView._prepareConfig` precaches the reference **and all eight expression assets**, even on full-body-only Home/event/adoption views (`pet_animated_view.dart:120-141`).
- Avatar `ResizeImage` keys differ from the un-resized `AssetImage` precache keys, so that precache does not necessarily satisfy the avatar cache entry.
- Each `PetAnimatedView` creates four `AnimationController`s and one recurring blink `Timer`; DOG uses only the base controller in its renderer.
- `AnimatedSwitcher` may retain the previous transformed reference for 200 ms. Current reference size is small, so this is not the primary memory risk.
- Chat/diary/profile rows use bust avatars, not the full-body image, which avoids decoding the full character per row.
- The entire 4.1 MB DOG V2 directory is bundled, including the unused ~2.1 MB atlas, reference sheets, cropped layers, and additional views.
- Home scene images use a `ResizeImage` cache width capped at 1536 and pre-cache only the next time period (`scene_asset_registry.dart:75-81`, `home_page.dart:592-618`).

## 16. Current test coverage

| File / tests | What is actually covered | Asset/pixel distinction? |
| --- | --- | --- |
| `test/core/pet_asset_test.dart` — registry, transparency, cat isolation | Asset existence, manifest signature, reference alpha | Reference pixels only; no state asset diversity |
| `test/pet/dog_visual_state_test.dart` — resolver priority, mood, Care refusal, intensity, story isolation, avatar paths | Enum/value mapping and path namespace | No full-body asset difference; reaction return test asserts widget keys |
| `test/pet/pet_animated_view_test.dart` — all business states, compact thumbnail, fallback | Renderer survives controller transitions and fallback | All DOG states assert the same `pet-reference-dog`; tap test samples body translation while the neutral base loop is already moving, so it does not isolate tap contribution |
| `test/pet/pet_animation_controller_test.dart` | In-memory mood/sleep/talking/tap/blink/dispose values | Controller values only; not DOG pixels |
| `test/features/care_visual_feedback_test.dart` | Care transform flags and overlay icon presence | Overlay widgets only; does not assert DOG pose/resource |
| `test/widgets/dog_v2_usage_test.dart` | DOG V2 appears on adoption/Home/Chat/Profile/Interaction/Event and scene bounds at three viewports | Checks keys, bounds, and neutral avatar; no image comparison |
| `test/widgets/scene_rendering_test.dart` | 3:2 stage, bounds, bubble center, missing background, 12 debug scenes | Layout only; no ear/pose/shadow visual comparison |
| relevant `test/widgets/home_page_test.dart` tests | Care serialization, feedback timers, outing/sleep gates, event/behavior separation, reply lifecycle | State/widgets only; DOG talking pixels are not verified |
| `integration_test/dog_v2_visual_test.dart` | Captures named screenshots for ten states and several pages | Screenshots are captured, but no golden/image-diff assertion compares state pixels or distinct assets |

The current checkout contains no screenshot files under `docs/qa/evidence/DOG_V2/` other than `.DS_Store`, despite the closeout document listing them.

## 17. Design-document comparison

Source compared: `docs/design/DOG_V2_VISUAL_STATE_CLOSEOUT.md`.

| Document statement | Actual code | Result |
| --- | --- | --- |
| Resolver uses behavior/status/mood/Care and excludes story waiting | Uses server `action` under parameter name `behavior`; story absent | MATCH with naming clarification |
| Care > sleeping > active > resting > mood > neutral | Resolver order matches | MATCH |
| Care expiry returns to latest real behavior state | Clears feedback before requesting the latest state, briefly returning to cached state | MISMATCH |
| FRESH/FAMILIAR/SATURATED are 100%/55%/16% amplitude | Only selected motion components use `strength`; refusal usually bypasses temp pose | PARTIAL |
| Food/toy/touch/company overlays exist | `CareSceneOverlay` implements them | MATCH |
| 200 ms AnimatedSwitcher and fixed bottom baseline | Mechanically true, but it cross-fades the same raster | PARTIAL |
| Full body is locked reference | Every full-body state uses it | MATCH |
| Expression avatars are shared across listed pages | Registry supports them, but all current call sites request neutral | PARTIAL |
| pose sheet and cropped layers are not assembled | `alignedLayerCanvas=false`; no pose runtime | MATCH |
| Contact shadow and mild time tint | Implemented | MATCH |
| BoxFit.contain and bottom-center alignment | Implemented | MATCH |
| DOG failures go reference then generic icon | True for compact `PetAnimatedView`; incomplete for `PetAvatarView` fallback-reference failure | MISMATCH |
| Old DOG not bundled/referenced | Confirmed | MATCH |
| Speech anchors verified not to cover ears/eyes | Current tests only prove bubble center is outside pet rect; listed screenshots are absent | UNKNOWN / EVIDENCE MISSING |
| Expression assets precached | All are precached by every full-body DOG view | MATCH, but over-broad |
| Analyze/test/integration counts and screenshots | Historical claims were not accepted as current fact; current commands are recorded below | RECHECKED BELOW |

## 18. Issues

### P0 — 3

#### P0-1: Every full-body state displays the same character pose

- **Impact:** sleeping, playing, eating, worried, and Touch states cannot communicate their body state as distinct poses. The largest semantic changes are the same upright raster with small transforms.
- **Evidence:** `PetAnimatedView._buildDogReference`, `pet_animated_view.dart:375-403`; `DogAssetRegistry.reference`, `dog_asset_registry.dart:14`.
- **Recommendation:** provide identity-approved independent full-body state assets or a calibrated rig before claiming pose-level state expression. Do not use the rejected candidate pose pack.

#### P0-2: `REFUSED` can produce positive Care feedback

- **Impact:** explicit refusal can preserve the base state but still show positive scale/offset, hearts, food/play positive icons, or companionship glow. `effective=false` is not used to stop this.
- **Evidence:** refusal mismatch between `dog_visual_state.dart:81-88` and `home_page.dart:1080-1089,1136-1144`.
- **Recommendation:** use one shared refusal predicate including `effective`, or pass a normalized accepted/refused presentation fact to both resolver and overlay.

#### P0-3: Avatar fallback is incomplete at the second failure

- **Impact:** if both an expression asset and the full reference fail, `PetAvatarView` has no generic-icon fallback and can surface an unhandled image error/blank avatar.
- **Evidence:** `pet_avatar_view.dart:59-79` compared with the complete fallback in `pet_animated_view.dart:480-496`.
- **Recommendation:** make the avatar chain expression -> DOG V2 reference -> generic pet icon, without any legacy DOG path.

### P1 — 7

#### P1-1: Home Care restores cached state before fetching latest state

- **Impact:** a state-changing Care result can briefly show the pre-action state before the network refresh completes.
- **Evidence:** `_playCareFeedback` clears at `home_page.dart:410-421`; refresh begins afterward at lines 376-377.
- **Recommendation:** refresh authoritative state before ending the temporary presentation, or retain the reaction until the refresh result is available.

#### P1-2: Interaction Care mode never refreshes Home state

- **Impact:** after the 1.2 second reaction, the compatibility Touch page can restore an old action/status/mood snapshot.
- **Evidence:** `interaction_page.dart:67-81,121-144`.
- **Recommendation:** refresh/reuse the authoritative state after a Care-mode result before clearing the reaction.

#### P1-3: DOG talking, blink, and controller tap signals are visually dead

- **Impact:** reply reveal and tap lifecycle tests can report state changes while the DOG pixels do not blink, speak, or add the intended tap response.
- **Evidence:** controllers start in `pet_animated_view.dart:208-255`; DOG rendering at lines 375-478 reads only `_base.value`.
- **Recommendation:** either consume these signals in the DOG renderer or remove DOG claims/tests that imply they are visible.

#### P1-4: Event full-body pages inherit shared transient controller state

- **Impact:** event/today pages do not resolve from their current server snapshot and may display a stale happy/sad/idle compatibility state written by another page.
- **Evidence:** unconfigured `PetAnimatedView` calls in `event_pages.dart:41,173` and `today_event_page.dart:67`; shared provider at `app.dart:300-302`.
- **Recommendation:** pass an explicit state source for formal full-body pages or give them an owned controller when global carry-over is not intended.

#### P1-5: All production avatars are neutral despite the expression registry

- **Impact:** Chat, Profile, diary, growth, and pet-profile avatars do not reflect happy/worried/sleepy/talking state. The closeout overstates runtime expression use.
- **Evidence:** all `PetAvatar` call sites omit `dogVisualState`; default is neutral at `app_components.dart:996-1013`.
- **Recommendation:** decide explicitly whether avatars are identity-only neutral assets or stateful. Document and test the chosen behavior.

#### P1-6: Time presentation has multiple authorities

- **Impact:** greeting, scene, label, and tint can disagree for different device/pet timezones, null scene payloads, or unsupported scene versions.
- **Evidence:** device greeting in `home_content_resolver.dart:472-477`; server scene time in `PetSceneResolver.java:31-56`; client fallback split in `scene_asset_registry.dart:55-73` and `home_page.dart:741-748`.
- **Recommendation:** derive all visible time presentation from the accepted scene protocol/fallback result.

#### P1-7: Shadow and posture transforms are not state-aware

- **Impact:** sleeping remains an upright dog, is widened 1.5%, and keeps the same standing/sitting ellipse; future wide poses would not have a matching contact shadow.
- **Evidence:** sleeping motion at `pet_animated_view.dart:701-706`; fixed shadow at lines 410-430.
- **Recommendation:** pair approved pose metadata with baseline and shadow profiles. Until then, do not claim a true sleeping pose.

### P2 — 6

#### P2-1: Unused DOG V2 assets are bundled

- **Impact:** roughly 4.1 MB is shipped although runtime uses one full-body reference and currently one neutral avatar; the 2.1 MB atlas, sheets, extra views, and cropped layers are unused.
- **Evidence:** broad directory entry at `pubspec.yaml:69-71`; runtime searches above.
- **Recommendation:** after asset-production decisions are final, narrow runtime bundles or move non-runtime references outside the bundled directory.

#### P2-2: DOG precache is over-broad and cache keys differ

- **Impact:** every DOG full-body view requests all expression images; avatars then request resized variants under different keys.
- **Evidence:** `pet_animated_view.dart:120-141`; `pet_avatar_view.dart:43-78`.
- **Recommendation:** precache only the current/likely next asset with the same resized provider used by the consumer.

#### P2-3: DOG allocates unused blink/tap/talking machinery

- **Impact:** three controllers and an auto-blink timer run per DOG view without affecting DOG pixels.
- **Evidence:** `pet_animated_view.dart:59-85,208-255,375-478`.
- **Recommendation:** separate reference-raster DOG motion lifecycle from layered-cat controls, or consume the signals.

#### P2-4: Two overlapping visual-state systems increase dead branches

- **Impact:** `PetVisualState/PetAnimationController` and `DogVisualState/DogVisualStateResolver` coexist; Home explicitly overrides the former, while other pages inherit it. `repeatStage` is also an unused resolver argument.
- **Evidence:** `pet_animation_state.dart:21-32`; `dog_visual_state.dart:26-79`; `_effectiveDogState` at `pet_animated_view.dart:177-198`.
- **Recommendation:** document one authority per surface and remove compatibility paths only after callers are migrated.

#### P2-5: Tests mainly validate keys/enums, not visible state distinction

- **Impact:** tests can pass while every full-body state uses the same raster and DOG talking/tap remain invisible. Integration screenshots have no golden comparison.
- **Evidence:** Section 16; especially `pet_animated_view_test.dart:57-116` and `integration_test/dog_v2_visual_test.dart:21-75`.
- **Recommendation:** add asset-identity assertions for pose-enabled states and golden/image-difference checks when approved poses exist. Isolate tap motion from base breathing in its test.

#### P2-6: `animation_spec.json` is unused and differs from runtime

- **Impact:** maintainers can read 3.2 s idle, .22 s blink, 4.0 s sleep, 1.4 s play, 1.6 s eat, and .9 s walk while runtime uses different timings and looping behavior.
- **Evidence:** `assets/pets/dog_v2/animation_spec.json`; runtime `pet_animation_timeline.dart:11-16` and Care durations at `home_page.dart:1111-1115`.
- **Recommendation:** label the spec as non-runtime art guidance or make one generated/loaded timing authority in a later approved change.

## 19. Verification performed for this audit

The audit used source searches, full file inspection of the listed runtime classes, asset metadata inspection with `sips`, and current test-source inspection. No simulator screenshots were captured because this task requested a code-fact document rather than a visual acceptance run.

Command results on 2026-08-12:

- `flutter analyze`: PASS, exit code 0, `No issues found!`.
- `flutter test`: PASS, exit code 0, 281 tests passed.

## 20. Overall result

`NEEDS_FIX`

The state resolver and server/Story separation are structurally sound, and legacy DOG assets do not re-enter runtime. However, current DOG full-body state expression is not pose-based: every state uses the same upright reference. Care refusal semantics and avatar fallback also contain P0 inconsistencies. The current implementation should be described as **one locked full-body raster plus Flutter micro-motion and neutral production avatars**, not a complete full-body visual-state system.

## 21. 2026-08-13 implementation resolution

This document preserves the 2026-08-12 pre-implementation audit. The current runtime has since closed its P0/P1 findings after the user explicitly approved continuing with the candidate DOG V2 layer pack:

| Audit issue | Current result |
| --- | --- |
| P0-1 same full-body raster | CLOSED: body, tail, state heads, eyelids, and mouth are composed by `DogLayeredView` |
| P0-2 refused positive Care | CLOSED: one `CarePresentationResult` predicate controls pose and overlays |
| P0-3 avatar fallback | CLOSED: expression -> official V2 reference -> generic icon |
| P1-1 cached Home restore | CLOSED: temporary reaction persists through authoritative refresh |
| P1-2 stale Interaction state | CLOSED: Home/profile refresh before return |
| P1-3 dead blink/talking/tap | CLOSED: each signal changes rendered DOG pixels |
| P1-4 stale Event state | CLOSED: Event/Today use explicit neutral state |
| P1-5 avatar policy | CLOSED BY POLICY: formal product avatars are intentionally identity-first; renderer and tests make this explicit |
| P1-6 multiple time authorities | CLOSED: effective server scene period drives the display group |
| P1-7 fixed shadow/posture | CLOSED WITH LIMITATION: state-aware shadow is implemented; a true horizontal sleeping body is not supplied |

P2-1, P2-2, P2-3, and P2-5 were also closed by narrowing bundled assets and precache, consuming all three animation signals, and adding real RGBA pixel-difference tests. P2-4 remains a deliberate compatibility boundary while cat and existing callers share `PetAnimationController`. P2-6 remains art guidance rather than runtime authority.

Current verification: `flutter analyze` PASS, `flutter test` 290/290 PASS, and iPhone 16 Pro `flutter drive` 4/4 PASS. The authoritative current status is recorded in `DOG_FLUTTER_COMMERCIAL_ANIMATION_CLOSEOUT.md`.
