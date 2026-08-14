import 'dart:async';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../models/pet_type.dart';
import '../../services/app_services.dart';
import '../animation/pet_animation_controller.dart';
import '../animation/pet_animation_state.dart';
import '../animation/pet_animation_timeline.dart';
import '../animation/dog/dog_animation_presentation.dart';
import '../animation/dog/dog_animation_random_source.dart';
import '../animation/dog/dog_asset_registry_v2.dart';
import '../animation/dog/dog_layered_view.dart';
import '../animation/dog/dog_motion_profile.dart';
import '../animation/cat/cat_animation_presentation.dart';
import '../animation/cat/cat_animation_random_source.dart';
import '../animation/cat/cat_asset_registry_v2.dart';
import '../animation/cat/cat_layered_view.dart';
import '../animation/cat/cat_motion_profile.dart';
import '../config/dog_asset_registry.dart';
import '../config/pet_visual_config.dart';
import '../config/pet_visual_config_resolver.dart';
import '../visual/dog_visual_state.dart';
import '../visual/cat_visual_state.dart';
import 'pet_layer.dart';

class PetAnimatedView extends StatefulWidget {
  const PetAnimatedView({
    super.key,
    this.config,
    this.controller,
    this.size = 220,
    this.onTap,
    this.backgroundColor = AppColors.lilac,
    this.borderRadius = AppRadii.xlarge,
    this.showFrame = true,
    this.visualScale = 1,
    this.visualOffset = Offset.zero,
    this.visualStateOverride,
    this.dogVisualState,
    this.dogReactionIntensity = DogReactionIntensity.fresh,
    this.dogAmbientTone = DogAmbientTone.day,
    this.catVisualState,
    this.catReactionIntensity = CatReactionIntensity.fresh,
    this.catAmbientTone = CatAmbientTone.day,
    this.showContactShadow = false,
    this.tapEnabled = true,
    this.randomSource,
    this.catRandomSource,
  });

  final PetVisualConfig? config;
  final PetAnimationController? controller;
  final double size;
  final VoidCallback? onTap;
  final Color backgroundColor;
  final double borderRadius;
  final bool showFrame;
  final double visualScale;
  final Offset visualOffset;
  final PetVisualState? visualStateOverride;
  final DogVisualState? dogVisualState;
  final DogReactionIntensity dogReactionIntensity;
  final DogAmbientTone dogAmbientTone;
  final CatVisualState? catVisualState;
  final CatReactionIntensity catReactionIntensity;
  final CatAmbientTone catAmbientTone;
  final bool showContactShadow;
  final bool tapEnabled;
  final DogAnimationRandomSource? randomSource;
  final CatAnimationRandomSource? catRandomSource;

  @override
  State<PetAnimatedView> createState() => _PetAnimatedViewState();
}

class _PetAnimatedViewState extends State<PetAnimatedView>
    with TickerProviderStateMixin {
  late final AnimationController _base = AnimationController(vsync: this);
  late final AnimationController _blink = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 333),
  );
  late final AnimationController _tap = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 500),
  );
  late final AnimationController _talking = AnimationController(
    vsync: this,
    duration: const Duration(seconds: 1),
  );
  late final AnimationController _entry = AnimationController(vsync: this);
  late final AnimationController _idleBehavior = AnimationController(
    vsync: this,
  );
  late final DogAnimationRandomSource _random =
      widget.randomSource ?? SystemDogAnimationRandomSource();
  late final DogIdleBehaviorScheduler _idleScheduler = DogIdleBehaviorScheduler(
    _random,
  );
  late final CatAnimationRandomSource _catRandom =
      widget.catRandomSource ?? SystemCatAnimationRandomSource();

  PetAnimationController? _model;
  PetBaseAnimation? _baseState;
  PetVisualConfig? _cachedConfig;
  Map<PetLayerKind, Widget> _images = const {};
  int _tapRevision = -1;
  int _blinkRevision = -1;
  DogVisualState? _renderedDogState;
  CatVisualState? _renderedCatState;
  Timer? _autoBlinkTimer;
  Timer? _doubleBlinkTimer;
  Timer? _talkingTimer;
  Timer? _idleBehaviorTimer;
  DogIdleBehavior _idleBehaviorKind = DogIdleBehavior.none;
  bool _animationsEnabled = true;
  bool _catSlowBlink = false;

  @override
  void initState() {
    super.initState();
    _base.addStatusListener(_handleBaseStatus);
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _animationsEnabled =
        context.read<AppServices>().renderAnimatedPet &&
        !MediaQuery.disableAnimationsOf(context) &&
        TickerMode.valuesOf(context).enabled;
    _attach(widget.controller ?? context.read<PetAnimationController>());
    _prepareConfig(_resolvedConfig(context));
    _syncAnimationState();
  }

  @override
  void didUpdateWidget(covariant PetAnimatedView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.controller != widget.controller) {
      _attach(widget.controller ?? context.read<PetAnimationController>());
    }
    _prepareConfig(_resolvedConfig(context));
    _syncAnimationState();
  }

  PetVisualConfig _resolvedConfig(BuildContext context) {
    if (widget.config case final config?) return config;
    final petType = context.read<AppServices>().pet.pet?.petType ?? PetType.dog;
    return PetVisualConfigResolver.fromType(petType);
  }

  void _attach(PetAnimationController model) {
    if (identical(model, _model)) return;
    _model?.removeListener(_handleModelChange);
    _model = model..addListener(_handleModelChange);
    _tapRevision = model.tapRevision;
    _blinkRevision = model.blinkRevision;
  }

  void _prepareConfig(PetVisualConfig config) {
    if (identical(config, _cachedConfig)) return;
    _cachedConfig = config;
    _images = config.alignedLayerCanvas
        ? {
            for (final entry in config.layers.entries)
              entry.key: Image.asset(
                entry.value,
                fit: BoxFit.contain,
                gaplessPlayback: true,
                filterQuality: FilterQuality.medium,
              ),
          }
        : const {};
    final renderAssets = config.petType == PetType.dog
        ? <String>{
            DogAssetRegistryV2.reference,
            DogAssetRegistryV2.headNeutral,
            DogAssetRegistryV2.headFor(_effectiveDogState),
            DogAssetRegistry.thumbnail,
          }
        : config.petType == PetType.cat
        ? <String>{
            CatAssetRegistryV2.reference,
            CatAssetRegistryV2.reference1024,
            CatAssetRegistryV2.headNeutral,
            CatAssetRegistryV2.headFor(_effectiveCatState),
            CatAssetRegistryV2.avatarFor(_effectiveCatState),
          }
        : config.renderAssetPaths;
    for (final path in renderAssets) {
      unawaited(precacheImage(AssetImage(path), context).onError((_, _) {}));
    }
  }

  void _handleModelChange() {
    if (!mounted) return;
    _syncAnimationState();
    setState(() {});
  }

  PetBaseAnimation get _effectiveBase {
    if (_cachedConfig?.petType == PetType.dog) {
      return switch (_effectiveDogState) {
        DogVisualState.happy ||
        DogVisualState.excited ||
        DogVisualState.playing ||
        DogVisualState.headTouch ||
        DogVisualState.cheekTouch => PetBaseAnimation.happy,
        DogVisualState.sad || DogVisualState.worried => PetBaseAnimation.sad,
        DogVisualState.sleepy ||
        DogVisualState.sleeping ||
        DogVisualState.eating ||
        DogVisualState.keepCompany => PetBaseAnimation.sleep,
        _ => PetBaseAnimation.idle,
      };
    }
    if (_cachedConfig?.petType == PetType.cat) {
      return switch (_effectiveCatState) {
        CatVisualState.happy ||
        CatVisualState.excited ||
        CatVisualState.playing ||
        CatVisualState.headTouch ||
        CatVisualState.cheekTouch => PetBaseAnimation.happy,
        CatVisualState.sad || CatVisualState.worried => PetBaseAnimation.sad,
        CatVisualState.sleepy ||
        CatVisualState.sleeping ||
        CatVisualState.eating ||
        CatVisualState.keepCompany => PetBaseAnimation.sleep,
        _ => PetBaseAnimation.idle,
      };
    }
    final override = widget.visualStateOverride;
    if (override != null) {
      return switch (override) {
        PetVisualState.happy => PetBaseAnimation.happy,
        PetVisualState.sad => PetBaseAnimation.sad,
        PetVisualState.sleeping => PetBaseAnimation.sleep,
        _ => PetBaseAnimation.idle,
      };
    }
    return _model!.baseAnimation;
  }

  DogVisualState get _effectiveDogState {
    if (widget.dogVisualState case final state?) return state;
    final override = widget.visualStateOverride;
    if (override != null) {
      return switch (override) {
        PetVisualState.happy => DogVisualState.happy,
        PetVisualState.sad => DogVisualState.sad,
        PetVisualState.sleeping => DogVisualState.sleeping,
        PetVisualState.outing => DogVisualState.walking,
        PetVisualState.watchingUser => DogVisualState.curious,
        _ => DogVisualState.neutral,
      };
    }
    return switch (_model?.state) {
      PetVisualState.happy => DogVisualState.happy,
      PetVisualState.sad => DogVisualState.sad,
      PetVisualState.sleeping => DogVisualState.sleeping,
      PetVisualState.outing => DogVisualState.walking,
      PetVisualState.watchingUser => DogVisualState.curious,
      _ => DogVisualState.neutral,
    };
  }

  CatVisualState get _effectiveCatState {
    if (widget.catVisualState case final state?) return state;
    final override = widget.visualStateOverride;
    if (override != null) {
      return switch (override) {
        PetVisualState.happy => CatVisualState.happy,
        PetVisualState.sad => CatVisualState.sad,
        PetVisualState.sleeping => CatVisualState.sleeping,
        PetVisualState.outing => CatVisualState.walking,
        PetVisualState.watchingUser => CatVisualState.curious,
        _ => CatVisualState.neutral,
      };
    }
    return switch (_model?.state) {
      PetVisualState.happy => CatVisualState.happy,
      PetVisualState.sad => CatVisualState.sad,
      PetVisualState.sleeping => CatVisualState.sleeping,
      PetVisualState.outing => CatVisualState.walking,
      PetVisualState.watchingUser => CatVisualState.curious,
      _ => CatVisualState.neutral,
    };
  }

  bool get _effectiveTalking => widget.visualStateOverride == null
      ? _model!.talking && !_model!.sleeping
      : widget.visualStateOverride == PetVisualState.talking;

  bool get _effectiveSleeping => widget.visualStateOverride == null
      ? _model!.sleeping
      : widget.visualStateOverride == PetVisualState.sleeping;

  void _syncAnimationState() {
    final model = _model;
    if (model == null) return;
    if (!_animationsEnabled) {
      _base.stop();
      _blink.stop();
      _tap.stop();
      _talkingTimer?.cancel();
      _idleBehaviorTimer?.cancel();
      _doubleBlinkTimer?.cancel();
      _base.value = 0;
      _blink.value = 0;
      _tap.value = 0;
      _talking.value = 0;
      _idleBehavior.value = 0;
      _entry.value = 1;
    }
    final nextBase = _effectiveBase;
    if (_cachedConfig?.petType == PetType.dog) {
      final nextDogState = _effectiveDogState;
      if (_renderedDogState != nextDogState) {
        _renderedDogState = nextDogState;
        final profile = DogMotionProfile.forState(nextDogState);
        _entry.stop();
        _entry.duration = profile.entryDuration;
        if (_animationsEnabled && profile.entryDuration > Duration.zero) {
          _entry.forward(from: 0);
        } else {
          _entry.value = 1;
        }
        _scheduleIdleBehavior();
      }
    }
    if (_cachedConfig?.petType == PetType.cat) {
      final nextCatState = _effectiveCatState;
      if (_renderedCatState != nextCatState) {
        _renderedCatState = nextCatState;
        _entry.stop();
        _entry.duration = CatMotionProfile.entryDuration(nextCatState);
        if (_animationsEnabled && _entry.duration! > Duration.zero) {
          _entry.forward(from: 0);
        } else {
          _entry.value = 1;
        }
      }
    }
    if (_baseState != nextBase) {
      _baseState = nextBase;
      _base.duration = _cachedConfig?.petType == PetType.dog
          ? DogMotionProfile.forState(_effectiveDogState).sequence.duration
          : _cachedConfig?.petType == PetType.cat
          ? CatMotionProfile.cycleDuration(_effectiveCatState, _catRandom)
          : PetAnimationTimeline.durations[nextBase];
      if (_animationsEnabled) {
        if (_cachedConfig?.petType == PetType.dog) {
          _startDogBaseCycle();
        } else if (_cachedConfig?.petType == PetType.cat) {
          _startCatBaseCycle();
        } else {
          _base.repeat();
        }
      } else {
        _base.value = 0;
      }
    } else if (_animationsEnabled && !_base.isAnimating) {
      if (_cachedConfig?.petType == PetType.dog) {
        _startDogBaseCycle();
      } else if (_cachedConfig?.petType == PetType.cat) {
        _startCatBaseCycle();
      } else {
        _base.repeat();
      }
    }
    if (_effectiveTalking && _animationsEnabled) {
      _startTalkingCadence();
    } else {
      _talkingTimer?.cancel();
      _talking.value = 0;
    }
    if (model.tapRevision != _tapRevision) {
      _tapRevision = model.tapRevision;
      if (_animationsEnabled && !_effectiveSleeping) {
        _tap.duration = const Duration(milliseconds: 420);
        _tap.forward(from: 0);
        _runBlink(doubleBlink: false);
      }
    }
    if (model.blinkRevision != _blinkRevision) {
      _blinkRevision = model.blinkRevision;
      if (_animationsEnabled && !_effectiveSleeping && !_blink.isAnimating) {
        _runBlink(doubleBlink: false);
      }
    }
    _scheduleAutoBlink();
  }

  void _scheduleAutoBlink() {
    _autoBlinkTimer?.cancel();
    if (!_animationsEnabled || _effectiveSleeping) return;
    final isCat = _cachedConfig?.petType == PetType.cat;
    final sleepy = isCat
        ? _effectiveCatState == CatVisualState.sleepy
        : _effectiveDogState == DogVisualState.sleepy;
    final delay = isCat
        ? Duration(milliseconds: 3000 + _catRandom.nextInt(4001))
        : sleepy
        ? Duration(milliseconds: 4500 + _random.nextInt(3001))
        : Duration(milliseconds: 2800 + _random.nextInt(3401));
    _autoBlinkTimer = Timer(delay, () {
      if (!mounted || _effectiveSleeping) return;
      if (!_blink.isAnimating && !_idleBehavior.isAnimating) {
        _runBlink(doubleBlink: isCat ? false : _random.nextDouble() < .10);
      }
      _scheduleAutoBlink();
    });
  }

  void _runBlink({required bool doubleBlink}) {
    if (!_animationsEnabled || _effectiveSleeping || _blink.isAnimating) {
      return;
    }
    final isCat = _cachedConfig?.petType == PetType.cat;
    _catSlowBlink =
        isCat &&
        (_effectiveCatState == CatVisualState.sleepy ||
            _catRandom.nextDouble() < .28);
    _blink.duration = isCat
        ? Duration(milliseconds: _catSlowBlink ? 700 : 340)
        : _effectiveDogState == DogVisualState.sleepy
        ? const Duration(milliseconds: 560)
        : const Duration(milliseconds: 300);
    _blink.forward(from: 0).whenCompleteOrCancel(() {
      _catSlowBlink = false;
      if (!doubleBlink || !mounted || !_animationsEnabled) return;
      _doubleBlinkTimer?.cancel();
      _doubleBlinkTimer = Timer(const Duration(milliseconds: 90), () {
        if (mounted && _animationsEnabled && !_effectiveSleeping) {
          _blink.forward(from: 0);
        }
      });
    });
  }

  void _startTalkingCadence() {
    if (_talkingTimer?.isActive ?? false) return;
    _talking.value = .12;
    void schedule(bool open) {
      if (!mounted || !_animationsEnabled || !_effectiveTalking) return;
      final isCat = _cachedConfig?.petType == PetType.cat;
      final nextDouble = isCat ? _catRandom.nextDouble : _random.nextDouble;
      final nextInt = isCat ? _catRandom.nextInt : _random.nextInt;
      final longPause = !open && nextDouble() < .14;
      final milliseconds = open
          ? 90 + nextInt(81)
          : longPause
          ? 200 + nextInt(101)
          : 80 + nextInt(101);
      _talkingTimer = Timer(Duration(milliseconds: milliseconds), () {
        if (!mounted || !_effectiveTalking) return;
        _talking.value = open ? .30 : .12;
        schedule(!open);
      });
    }

    schedule(true);
  }

  void _scheduleIdleBehavior() {
    _idleBehaviorTimer?.cancel();
    if (!_animationsEnabled || _cachedConfig?.petType != PetType.dog) return;
    final eligible = switch (_effectiveDogState) {
      DogVisualState.neutral ||
      DogVisualState.happy ||
      DogVisualState.curious ||
      DogVisualState.sleepy => true,
      _ => false,
    };
    if (!eligible) return;
    _idleBehaviorTimer = Timer(_idleScheduler.nextDelay(), () {
      if (!mounted || !_animationsEnabled || _blink.isAnimating) {
        _scheduleIdleBehavior();
        return;
      }
      _idleBehaviorKind = _idleScheduler.nextBehavior();
      _idleBehavior.duration = Duration(
        milliseconds: 700 + _random.nextInt(401),
      );
      setState(() {});
      _idleBehavior.forward(from: 0).whenCompleteOrCancel(() {
        if (!mounted) return;
        _idleBehaviorKind = DogIdleBehavior.none;
        setState(() {});
        _scheduleIdleBehavior();
      });
    });
  }

  void _handleBaseStatus(AnimationStatus status) {
    if (status == AnimationStatus.completed && mounted && _animationsEnabled) {
      if (_cachedConfig?.petType == PetType.dog) {
        final sequence = DogMotionProfile.forState(_effectiveDogState).sequence;
        if (sequence.loop) _startDogBaseCycle();
      } else if (_cachedConfig?.petType == PetType.cat) {
        _startCatBaseCycle();
      }
    }
  }

  void _startDogBaseCycle() {
    final profile = DogMotionProfile.forState(_effectiveDogState);
    _base.duration = profile.cycleDuration(_random);
    _base.forward(from: 0);
  }

  void _startCatBaseCycle() {
    _base.duration = CatMotionProfile.cycleDuration(
      _effectiveCatState,
      _catRandom,
    );
    _base.forward(from: 0);
  }

  @override
  void dispose() {
    _autoBlinkTimer?.cancel();
    _doubleBlinkTimer?.cancel();
    _talkingTimer?.cancel();
    _idleBehaviorTimer?.cancel();
    _model?.removeListener(_handleModelChange);
    _base.dispose();
    _blink.dispose();
    _tap.dispose();
    _talking.dispose();
    _entry.dispose();
    _idleBehavior.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final config = _resolvedConfig(context);
    _prepareConfig(config);
    final override = widget.visualStateOverride;
    final stateScale = override == PetVisualState.happy ? 1.045 : 1.0;
    final stateOffset = override == PetVisualState.outing
        ? const Offset(.025, 0)
        : Offset.zero;
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    final effectiveScale = reduceMotion
        ? 1 + (widget.visualScale * stateScale - 1) * .25
        : widget.visualScale * stateScale;
    final effectiveOffset = reduceMotion
        ? (widget.visualOffset + stateOffset) * .25
        : widget.visualOffset + stateOffset;
    return Semantics(
      label: '可互动的宠物动画',
      image: true,
      button: widget.tapEnabled,
      enabled: widget.tapEnabled,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: widget.tapEnabled
            ? () {
                _model?.tap();
                widget.onTap?.call();
              }
            : null,
        child: AnimatedSlide(
          offset: effectiveOffset,
          duration: reduceMotion ? Duration.zero : AppMotion.slow,
          curve: AppCurves.standard,
          child: AnimatedScale(
            scale: effectiveScale,
            duration: reduceMotion ? Duration.zero : AppMotion.normal,
            curve: AppCurves.emphasized,
            child: Container(
              key: const Key('pet-animated-model'),
              width: widget.size,
              height: widget.size,
              decoration: widget.showFrame
                  ? BoxDecoration(
                      color: widget.backgroundColor,
                      borderRadius: BorderRadius.circular(widget.borderRadius),
                      border: Border.all(color: AppColors.border),
                      boxShadow: AppShadows.card,
                    )
                  : null,
              clipBehavior: widget.showFrame ? Clip.antiAlias : Clip.none,
              child: RepaintBoundary(
                child: AspectRatio(
                  aspectRatio: 1,
                  child: AnimatedBuilder(
                    animation: Listenable.merge([
                      _base,
                      _blink,
                      _tap,
                      _talking,
                      _entry,
                      _idleBehavior,
                    ]),
                    builder: (_, _) => LayoutBuilder(
                      builder: (_, constraints) {
                        final canvasScale =
                            constraints.biggest.shortestSide / 1600;
                        return config.alignedLayerCanvas
                            ? _buildLayers(config, canvasScale)
                            : _buildReference(config, canvasScale);
                      },
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildReference(PetVisualConfig config, double canvasScale) {
    if (config.petType == PetType.dog) return _buildDogReference(config);
    if (config.petType == PetType.cat) return _buildCatReference(config);
    final base = PetAnimationTimeline.sample(_effectiveBase, _base.value);
    final tap = PetAnimationTimeline.tap(_tap.value);
    final bodyY = (base.bodyY + tap.bodyY) * canvasScale;
    final rotation = (base.headRotation + tap.headRotation) * .14;
    final useThumbnail = widget.size <= 96 && config.thumbnailAsset != null;
    final primaryAsset = useThumbnail
        ? config.thumbnailAsset!
        : config.referenceAsset;

    return Transform.translate(
      key: const Key('pet-body-transform'),
      offset: Offset(0, bodyY),
      child: Transform.rotate(
        key: const Key('pet-head-transform'),
        angle: rotation,
        alignment: Alignment.bottomCenter,
        child: Image.asset(
          primaryAsset,
          key: ValueKey(
            'pet-${useThumbnail ? 'thumbnail' : 'reference'}-${config.petType.name}',
          ),
          fit: BoxFit.contain,
          alignment: Alignment.bottomCenter,
          gaplessPlayback: true,
          filterQuality: FilterQuality.medium,
          errorBuilder: (_, _, _) =>
              useThumbnail ? _referenceFallback(config) : _missingReference(),
        ),
      ),
    );
  }

  Widget _buildDogReference(PetVisualConfig config) {
    final state = _effectiveDogState;
    final useThumbnail = widget.size <= 96 && config.thumbnailAsset != null;
    if (useThumbnail) {
      final asset = widget.dogVisualState == null
          ? config.thumbnailAsset!
          : DogAssetRegistry.avatarAsset(state);
      return Image.asset(
        asset,
        key: const Key('pet-thumbnail-dog'),
        fit: BoxFit.contain,
        alignment: Alignment.bottomCenter,
        gaplessPlayback: true,
        filterQuality: FilterQuality.medium,
        errorBuilder: (_, _, _) => _referenceFallback(config),
      );
    }

    return KeyedSubtree(
      key: const Key('pet-reference-dog'),
      child: KeyedSubtree(
        key: ValueKey('dog-v2-state-${state.name}'),
        child: DogLayeredView(
          presentation: DogAnimationPresentation(
            visualState: state,
            intensity: widget.dogReactionIntensity,
            talking: _effectiveTalking,
            ambientTone: widget.dogAmbientTone,
            persistentProgress: _base.value,
            blinkProgress: _blink.value,
            talkingProgress: _talking.value,
            tapProgress: _tap.value,
            entryProgress: _entry.value,
            idleBehavior: _idleBehaviorKind,
            idleBehaviorProgress: _idleBehavior.value,
          ),
          size: widget.size,
          showContactShadow: widget.showContactShadow,
        ),
      ),
    );
  }

  Widget _buildCatReference(PetVisualConfig config) {
    final state = _effectiveCatState;
    final useThumbnail = widget.size <= 96 && config.thumbnailAsset != null;
    if (useThumbnail) {
      return Image.asset(
        CatAssetRegistryV2.avatarFor(state),
        key: const Key('pet-thumbnail-cat'),
        fit: BoxFit.contain,
        alignment: Alignment.bottomCenter,
        gaplessPlayback: true,
        filterQuality: FilterQuality.medium,
        errorBuilder: (_, _, _) => _referenceFallback(config),
      );
    }
    return KeyedSubtree(
      key: const Key('pet-reference-cat'),
      child: KeyedSubtree(
        key: ValueKey('cat-v2-state-${state.name}'),
        child: CatLayeredView(
          presentation: CatAnimationPresentation(
            visualState: state,
            intensity: widget.catReactionIntensity,
            talking: _effectiveTalking,
            ambientTone: widget.catAmbientTone,
            persistentProgress: _base.value,
            blinkProgress: _blink.value,
            talkingProgress: _talking.value,
            tapProgress: _tap.value,
            entryProgress: _entry.value,
            slowBlink: _catSlowBlink,
          ),
          size: widget.size,
          showContactShadow: widget.showContactShadow,
        ),
      ),
    );
  }

  Widget _referenceFallback(PetVisualConfig config) {
    if (config.thumbnailAsset != null) {
      return Image.asset(
        config.referenceAsset,
        key: ValueKey('pet-reference-fallback-${config.petType.name}'),
        fit: BoxFit.contain,
        alignment: Alignment.bottomCenter,
        gaplessPlayback: true,
        filterQuality: FilterQuality.medium,
        errorBuilder: (_, _, _) => _missingReference(),
      );
    }
    return _missingReference();
  }

  Widget _missingReference() =>
      const Center(child: Icon(Icons.pets, color: AppColors.textSubtle));

  Widget _buildLayers(PetVisualConfig config, double canvasScale) {
    final base = PetAnimationTimeline.sample(_effectiveBase, _base.value);
    final tap = PetAnimationTimeline.tap(_tap.value);
    final bodyY = (base.bodyY + tap.bodyY) * canvasScale;
    final headRotation = base.headRotation + tap.headRotation;
    final eyelidOpacity = _effectiveSleeping
        ? 1.0
        : PetAnimationTimeline.blinkOpacity(_blink.value);
    final mouthOpen =
        _effectiveTalking &&
        PetAnimationTimeline.talkingMouthOpen(_talking.value);
    final happyMouth =
        !_effectiveTalking && _effectiveBase == PetBaseAnimation.happy;
    final sadMouth =
        !_effectiveTalking &&
        _effectiveBase == PetBaseAnimation.sad &&
        config.hasSadMouth;

    return Stack(
      fit: StackFit.expand,
      children: [
        Transform.translate(
          key: const Key('pet-body-transform'),
          offset: Offset(0, bodyY),
          child: Stack(
            fit: StackFit.expand,
            children: [
              _layer(
                config,
                PetLayerKind.tail,
                rotation: base.tailRotation,
                pivot: config.tailPivot,
              ),
              _layer(config, PetLayerKind.body),
              if (config.hasIndependentPaws) ...[
                _layer(
                  config,
                  PetLayerKind.leftPaw,
                  pivot: config.leftPawPivot,
                ),
                _layer(
                  config,
                  PetLayerKind.rightPaw,
                  pivot: config.rightPawPivot,
                ),
              ],
              Positioned.fill(
                child: Transform.translate(
                  offset: Offset(0, base.headY * canvasScale),
                  child: Transform.rotate(
                    key: const Key('pet-head-transform'),
                    angle: headRotation,
                    alignment: Alignment(
                      config.headPivot.dx * 2 - 1,
                      config.headPivot.dy * 2 - 1,
                    ),
                    child: Stack(
                      fit: StackFit.expand,
                      children: [
                        _layer(
                          config,
                          PetLayerKind.leftEar,
                          rotation: base.leftEarRotation,
                          pivot: config.leftEarPivot,
                        ),
                        _layer(
                          config,
                          PetLayerKind.rightEar,
                          rotation: base.rightEarRotation,
                          pivot: config.rightEarPivot,
                        ),
                        _layer(config, PetLayerKind.head),
                        _layer(config, PetLayerKind.leftEye),
                        _layer(config, PetLayerKind.rightEye),
                        _layer(
                          config,
                          PetLayerKind.leftPupil,
                          offset: Offset(0, base.pupilY * canvasScale),
                        ),
                        _layer(
                          config,
                          PetLayerKind.rightPupil,
                          offset: Offset(0, base.pupilY * canvasScale),
                        ),
                        if (config.hasBrows) ...[
                          _layer(
                            config,
                            PetLayerKind.leftBrow,
                            rotation: base.leftBrowRotation,
                            pivot: config.leftEarPivot,
                          ),
                          _layer(
                            config,
                            PetLayerKind.rightBrow,
                            rotation: base.rightBrowRotation,
                            pivot: config.rightEarPivot,
                          ),
                        ],
                        _layer(
                          config,
                          PetLayerKind.neutralMouth,
                          opacity: happyMouth || sadMouth || mouthOpen ? 0 : 1,
                        ),
                        _layer(
                          config,
                          PetLayerKind.happyMouth,
                          opacity: happyMouth ? 1 : 0,
                        ),
                        _layer(
                          config,
                          PetLayerKind.openMouth,
                          opacity: mouthOpen ? 1 : 0,
                        ),
                        if (config.hasSadMouth)
                          _layer(
                            config,
                            PetLayerKind.sadMouth,
                            opacity: sadMouth ? 1 : 0,
                          ),
                        _layer(
                          config,
                          PetLayerKind.leftEyelid,
                          opacity: eyelidOpacity,
                        ),
                        _layer(
                          config,
                          PetLayerKind.rightEyelid,
                          opacity: eyelidOpacity,
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }

  Widget _layer(
    PetVisualConfig config,
    PetLayerKind kind, {
    double opacity = 1,
    Offset offset = Offset.zero,
    double rotation = 0,
    Offset pivot = const Offset(.5, .5),
  }) => PetLayer(
    key: ValueKey('pet-layer-${kind.name}'),
    opacity: opacity,
    offset: offset,
    rotation: rotation,
    pivot: pivot,
    child: _images[kind],
  );
}
