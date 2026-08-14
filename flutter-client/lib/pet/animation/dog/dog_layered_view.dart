import 'package:flutter/material.dart';

import '../../../core/theme/app_theme.dart';
import '../../animation/pet_animation_timeline.dart';
import '../../visual/dog_visual_state.dart';
import 'dog_animation_presentation.dart';
import 'dog_asset_registry_v2.dart';
import 'dog_layer_pivots.dart';
import 'dog_motion_profile.dart';

class DogLayeredView extends StatefulWidget {
  const DogLayeredView({
    super.key,
    required this.presentation,
    required this.size,
    this.showContactShadow = false,
  });

  final DogAnimationPresentation presentation;
  final double size;
  final bool showContactShadow;

  @override
  State<DogLayeredView> createState() => _DogLayeredViewState();
}

class _DogLayeredViewState extends State<DogLayeredView> {
  bool _layerFailed = false;
  bool _failureScheduled = false;

  @override
  void didUpdateWidget(covariant DogLayeredView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (_layerFailed &&
        oldWidget.presentation.visualState != widget.presentation.visualState) {
      _layerFailed = false;
    }
  }

  void _markLayerFailed() {
    if (_layerFailed || _failureScheduled) return;
    _failureScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _failureScheduled = false;
      if (mounted) setState(() => _layerFailed = true);
    });
  }

  @override
  Widget build(BuildContext context) {
    if (_layerFailed) return _fallback();
    final presentation = widget.presentation;
    final profile = DogMotionProfile.forState(presentation.visualState);
    final frame = profile.sample(
      presentation.persistentProgress,
      presentation.intensity,
      tapProgress: presentation.tapProgress,
      entryProgress: presentation.entryProgress,
      idleBehavior: presentation.idleBehavior,
      idleBehaviorProgress: presentation.idleBehaviorProgress,
    );
    final blinkOpacity = _eyelidOpacity(presentation);
    final mouthOpen =
        presentation.talking &&
        PetAnimationTimeline.talkingMouthOpen(presentation.talkingProgress);
    final ambient = switch (presentation.ambientTone) {
      DogAmbientTone.morning => const ColorFilter.matrix(<double>[
        1.01,
        0,
        0,
        0,
        2,
        0,
        1,
        0,
        0,
        1,
        0,
        0,
        .98,
        0,
        0,
        0,
        0,
        0,
        1,
        0,
      ]),
      DogAmbientTone.day => null,
      DogAmbientTone.sunset => const ColorFilter.matrix(<double>[
        1.02,
        0,
        0,
        0,
        3,
        0,
        .98,
        0,
        0,
        1,
        0,
        0,
        .94,
        0,
        0,
        0,
        0,
        0,
        1,
        0,
      ]),
      DogAmbientTone.night => const ColorFilter.matrix(<double>[
        .88,
        0,
        0,
        0,
        0,
        0,
        .90,
        0,
        0,
        1,
        0,
        0,
        .96,
        0,
        4,
        0,
        0,
        0,
        1,
        0,
      ]),
    };

    Widget dog = Stack(
      key: const Key('dog-v2-layered-canvas'),
      fit: StackFit.expand,
      clipBehavior: Clip.none,
      children: [
        DogLayerTransform(
          transformKey: const Key('pet-body-transform'),
          translate: frame.bodyTranslate,
          scale: frame.bodyScale,
          pivot: const Offset(.5, .85),
          child: Stack(
            fit: StackFit.expand,
            children: [
              // Hybrid identity strategy: use the locked reference's lower
              // silhouette and baked tail, then animate only the high-value
              // state head/face. This removes the narrow-body and tail-root
              // seams present in the extracted body/tail layers.
              _clippedAsset(
                DogAssetRegistryV2.reference,
                const Rect.fromLTRB(.56, .53, .76, .87),
                key: const Key('dog-v2-layer-reference-tail'),
              ),
              ClipPath(
                clipper: const _DogReferenceBodyClipper(),
                child: _asset(
                  DogAssetRegistryV2.reference,
                  key: const Key('dog-v2-layer-reference-body'),
                ),
              ),
              DogLayerTransform(
                transformKey: const Key('pet-head-transform'),
                pivot: DogLayerPivots.headNeck,
                translate: frame.headTranslate,
                scale: frame.headScale,
                rotation: frame.headRotation,
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    AnimatedSwitcher(
                      duration: const Duration(milliseconds: 180),
                      switchInCurve: Curves.easeOutCubic,
                      switchOutCurve: Curves.easeInCubic,
                      child: _headAsset(
                        DogAssetRegistryV2.headFor(presentation.visualState),
                        key: ValueKey(
                          'dog-v2-layer-head-${presentation.visualState.name}',
                        ),
                      ),
                    ),
                    Opacity(
                      key: const Key('dog-v2-blink-layer'),
                      opacity: blinkOpacity,
                      child: Stack(
                        fit: StackFit.expand,
                        children: [
                          _clippedAsset(
                            DogAssetRegistryV2.eyelidLeft,
                            const Rect.fromLTRB(.34, .33, .46, .46),
                            key: const Key('dog-v2-layer-eyelid-left'),
                          ),
                          _clippedAsset(
                            DogAssetRegistryV2.eyelidRight,
                            const Rect.fromLTRB(.50, .33, .62, .46),
                            key: const Key('dog-v2-layer-eyelid-right'),
                          ),
                        ],
                      ),
                    ),
                    Opacity(
                      key: const Key('dog-v2-talking-layer'),
                      opacity: mouthOpen ? 1 : 0,
                      child: _clippedAsset(
                        DogAssetRegistryV2.mouthOpen,
                        const Rect.fromLTRB(.32, .41, .62, .60),
                        key: const Key('dog-v2-layer-mouth-open'),
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ],
    );
    if (ambient != null) {
      dog = ColorFiltered(colorFilter: ambient, child: dog);
    }

    return Stack(
      key: const Key('dog-v2-renderer'),
      fit: StackFit.expand,
      alignment: Alignment.bottomCenter,
      clipBehavior: Clip.none,
      children: [
        if (widget.showContactShadow) _shadow(presentation.visualState, frame),
        RepaintBoundary(child: dog),
      ],
    );
  }

  double _eyelidOpacity(DogAnimationPresentation presentation) {
    // The sleeping and Care heads already carry their own expression. Reusing
    // neutral-eye overlays there creates a visibly duplicated pair of eyelids.
    if (presentation.visualState != DogVisualState.neutral) return 0;
    return PetAnimationTimeline.blinkOpacity(presentation.blinkProgress);
  }

  Widget _shadow(DogVisualState state, DogMotionFrame frame) {
    final rest =
        state == DogVisualState.sleepy ||
        state == DogVisualState.sleeping ||
        state == DogVisualState.keepCompany;
    final active =
        state == DogVisualState.playing ||
        state == DogVisualState.excited ||
        state == DogVisualState.walking;
    final lift = (-frame.bodyTranslate.dy / .022).clamp(0.0, 1.0);
    final widthFactor =
        (rest
            ? .38
            : active
            ? .34
            : .36) *
        (1 - .08 * lift);
    final opacity = 1 - .25 * lift;
    return Align(
      key: const Key('dog-v2-contact-shadow'),
      alignment: const Alignment(0, .77),
      child: Container(
        key: Key(
          'dog-v2-contact-shadow-${rest
              ? 'rest'
              : active
              ? 'active'
              : 'normal'}',
        ),
        width: widget.size * widthFactor,
        height: widget.size * (rest ? .075 : .065),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(widget.size),
          gradient: RadialGradient(
            radius: .9,
            colors: [
              Color.fromRGBO(0, 0, 0, .20 * opacity),
              Color.fromRGBO(0, 0, 0, .08 * opacity),
              Colors.transparent,
            ],
            stops: const [0, .54, 1],
          ),
        ),
      ),
    );
  }

  Widget _asset(String path, {required Key key}) => Image.asset(
    path,
    key: key,
    fit: BoxFit.contain,
    alignment: Alignment.bottomCenter,
    gaplessPlayback: true,
    filterQuality: FilterQuality.medium,
    errorBuilder: (_, _, _) {
      _markLayerFailed();
      return const SizedBox.expand();
    },
  );

  Widget _clippedAsset(String path, Rect normalizedRect, {required Key key}) =>
      ClipRect(
        clipper: _NormalizedRectClipper(normalizedRect),
        child: _asset(path, key: key),
      );

  Widget _headAsset(String path, {required Key key}) => ClipPath(
    clipper: const _DogHeadClipper(),
    child: _asset(path, key: key),
  );

  Widget _fallback() => Image.asset(
    DogAssetRegistryV2.reference,
    key: const Key('dog-v2-layer-reference-fallback'),
    fit: BoxFit.contain,
    alignment: Alignment.bottomCenter,
    gaplessPlayback: true,
    filterQuality: FilterQuality.medium,
    errorBuilder: (_, _, _) => const Center(
      child: Icon(
        Icons.pets,
        key: Key('dog-v2-generic-fallback'),
        color: AppColors.textSubtle,
      ),
    ),
  );
}

class _DogHeadClipper extends CustomClipper<Path> {
  const _DogHeadClipper();

  @override
  Path getClip(Size size) => Path()
    ..moveTo(.25 * size.width, .16 * size.height)
    ..lineTo(.67 * size.width, .16 * size.height)
    ..lineTo(.67 * size.width, .55 * size.height)
    ..lineTo(.61 * size.width, .55 * size.height)
    ..lineTo(.61 * size.width, .70 * size.height)
    ..lineTo(.32 * size.width, .70 * size.height)
    ..lineTo(.32 * size.width, .55 * size.height)
    ..lineTo(.25 * size.width, .55 * size.height)
    ..close();

  @override
  bool shouldReclip(covariant _DogHeadClipper oldClipper) => false;
}

/// Keeps the locked reference silhouette below the state head while removing
/// the baked reference face and ears. The tapered top is fully covered by the
/// head's chest-fur overlap, so small head rotations cannot reveal a straight
/// crop seam.
class _DogReferenceBodyClipper extends CustomClipper<Path> {
  const _DogReferenceBodyClipper();

  @override
  Path getClip(Size size) => Path()
    ..moveTo(.32 * size.width, .54 * size.height)
    ..lineTo(.61 * size.width, .54 * size.height)
    ..quadraticBezierTo(
      .65 * size.width,
      .60 * size.height,
      .67 * size.width,
      .70 * size.height,
    )
    ..lineTo(.67 * size.width, .87 * size.height)
    ..lineTo(.28 * size.width, .87 * size.height)
    ..lineTo(.28 * size.width, .70 * size.height)
    ..quadraticBezierTo(
      .29 * size.width,
      .60 * size.height,
      .32 * size.width,
      .54 * size.height,
    )
    ..close();

  @override
  bool shouldReclip(covariant _DogReferenceBodyClipper oldClipper) => false;
}

class _NormalizedRectClipper extends CustomClipper<Rect> {
  const _NormalizedRectClipper(this.rect);

  final Rect rect;

  @override
  Rect getClip(Size size) => Rect.fromLTRB(
    rect.left * size.width,
    rect.top * size.height,
    rect.right * size.width,
    rect.bottom * size.height,
  );

  @override
  bool shouldReclip(covariant _NormalizedRectClipper oldClipper) =>
      oldClipper.rect != rect;
}
