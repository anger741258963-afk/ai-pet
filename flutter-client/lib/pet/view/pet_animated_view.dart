import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../models/pet_type.dart';
import '../../services/app_services.dart';
import '../animation/pet_animation_controller.dart';
import '../animation/pet_animation_state.dart';
import '../animation/pet_animation_timeline.dart';
import '../config/pet_visual_config.dart';
import '../config/pet_visual_config_resolver.dart';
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
    this.tapEnabled = true,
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
  final bool tapEnabled;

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
  final math.Random _random = math.Random();

  PetAnimationController? _model;
  PetBaseAnimation? _baseState;
  PetVisualConfig? _cachedConfig;
  Map<PetLayerKind, Widget> _images = const {};
  int _tapRevision = -1;
  int _blinkRevision = -1;
  Timer? _autoBlinkTimer;
  bool _animationsEnabled = true;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _animationsEnabled = context.read<AppServices>().renderAnimatedPet;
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
    _images = {
      for (final entry in config.layers.entries)
        entry.key: Image.asset(
          entry.value,
          fit: BoxFit.contain,
          gaplessPlayback: true,
          filterQuality: FilterQuality.medium,
        ),
    };
    for (final path in config.assetPaths) {
      unawaited(precacheImage(AssetImage(path), context));
    }
  }

  void _handleModelChange() {
    if (!mounted) return;
    _syncAnimationState();
    setState(() {});
  }

  PetBaseAnimation get _effectiveBase {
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

  bool get _effectiveTalking => widget.visualStateOverride == null
      ? _model!.talking && !_model!.sleeping
      : widget.visualStateOverride == PetVisualState.talking;

  bool get _effectiveSleeping => widget.visualStateOverride == null
      ? _model!.sleeping
      : widget.visualStateOverride == PetVisualState.sleeping;

  void _syncAnimationState() {
    final model = _model;
    if (model == null) return;
    final nextBase = _effectiveBase;
    if (_baseState != nextBase) {
      _baseState = nextBase;
      _base.duration = PetAnimationTimeline.durations[nextBase];
      if (_animationsEnabled) {
        _base.repeat();
      } else {
        _base.value = 0;
      }
    }
    if (_effectiveTalking && _animationsEnabled) {
      if (!_talking.isAnimating) _talking.repeat();
    } else {
      _talking.stop();
      _talking.value = 0;
    }
    if (model.tapRevision != _tapRevision) {
      _tapRevision = model.tapRevision;
      if (_animationsEnabled && !_effectiveSleeping) _tap.forward(from: 0);
    }
    if (model.blinkRevision != _blinkRevision) {
      _blinkRevision = model.blinkRevision;
      if (_animationsEnabled && !_effectiveSleeping && !_blink.isAnimating) {
        _blink.forward(from: 0);
      }
    }
    _scheduleAutoBlink();
  }

  void _scheduleAutoBlink() {
    _autoBlinkTimer?.cancel();
    if (!_animationsEnabled || _effectiveSleeping) return;
    final delay = Duration(milliseconds: 2500 + _random.nextInt(3501));
    _autoBlinkTimer = Timer(delay, () {
      if (!mounted || _effectiveSleeping) return;
      if (!_blink.isAnimating) _blink.forward(from: 0);
      _scheduleAutoBlink();
    });
  }

  @override
  void dispose() {
    _autoBlinkTimer?.cancel();
    _model?.removeListener(_handleModelChange);
    _base.dispose();
    _blink.dispose();
    _tap.dispose();
    _talking.dispose();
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
          offset: widget.visualOffset + stateOffset,
          duration: AppMotion.slow,
          curve: AppCurves.standard,
          child: AnimatedScale(
            scale: widget.visualScale * stateScale,
            duration: AppMotion.normal,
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
                    ]),
                    builder: (_, _) => LayoutBuilder(
                      builder: (_, constraints) => _buildLayers(
                        config,
                        constraints.biggest.shortestSide / 1600,
                      ),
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
