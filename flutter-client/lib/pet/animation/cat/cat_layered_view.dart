import 'package:flutter/material.dart';

import '../../../core/theme/app_theme.dart';
import '../../animation/pet_animation_timeline.dart';
import '../../visual/cat_visual_state.dart';
import 'cat_animation_presentation.dart';
import 'cat_asset_registry_v2.dart';
import 'cat_motion_profile.dart';

/// CAT V2's hybrid renderer keeps the approved reference silhouette for the
/// lower body/tail and swaps only its aligned state head. It is deliberately
/// Flutter-native; CAT V2 has no fabricated Rive state machine.
class CatLayeredView extends StatefulWidget {
  const CatLayeredView({
    super.key,
    required this.presentation,
    required this.size,
    this.showContactShadow = false,
  });
  final CatAnimationPresentation presentation;
  final double size;
  final bool showContactShadow;

  @override
  State<CatLayeredView> createState() => _CatLayeredViewState();
}

class _CatLayeredViewState extends State<CatLayeredView> {
  bool _layerFailed = false;
  bool _failureScheduled = false;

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
    final p = widget.presentation;
    final frame = CatMotionProfile.sample(
      p.visualState,
      p.persistentProgress,
      p.intensity,
      tapProgress: p.tapProgress,
      entryProgress: p.entryProgress,
    );
    final blinkOpacity = _eyelidOpacity(p);
    final mouthOpen =
        p.talking && PetAnimationTimeline.talkingMouthOpen(p.talkingProgress);
    Widget cat = Stack(
      key: const Key('cat-v2-layered-canvas'),
      fit: StackFit.expand,
      clipBehavior: Clip.none,
      children: [
        _CatTransform(
          transformKey: const Key('pet-body-transform'),
          translate: frame.bodyTranslate,
          scale: frame.bodyScale,
          pivot: const Offset(.5, .86),
          child: Stack(
            fit: StackFit.expand,
            children: [
              _clippedAsset(
                CatAssetRegistryV2.reference1024,
                const Rect.fromLTRB(.58, .47, .82, .88),
                key: const Key('cat-v2-layer-reference-tail'),
              ),
              ClipPath(
                clipper: const _CatReferenceBodyClipper(),
                child: _asset(
                  CatAssetRegistryV2.reference1024,
                  key: const Key('cat-v2-layer-reference-body'),
                ),
              ),
              _CatTransform(
                transformKey: const Key('pet-head-transform'),
                pivot: const Offset(.5, .50),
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
                        CatAssetRegistryV2.headFor(p.visualState),
                        key: ValueKey(
                          'cat-v2-layer-head-${p.visualState.name}',
                        ),
                      ),
                    ),
                    Opacity(
                      key: const Key('cat-v2-blink-layer'),
                      opacity: blinkOpacity,
                      child: Stack(
                        fit: StackFit.expand,
                        children: [
                          _clippedAsset(
                            CatAssetRegistryV2.eyelidLeft,
                            const Rect.fromLTRB(.30, .31, .49, .49),
                            key: const Key('cat-v2-layer-eyelid-left'),
                          ),
                          _clippedAsset(
                            CatAssetRegistryV2.eyelidRight,
                            const Rect.fromLTRB(.51, .31, .70, .49),
                            key: const Key('cat-v2-layer-eyelid-right'),
                          ),
                        ],
                      ),
                    ),
                    Opacity(
                      key: const Key('cat-v2-talking-layer'),
                      opacity: mouthOpen ? 1 : 0,
                      child: _clippedAsset(
                        CatAssetRegistryV2.mouthOpen,
                        const Rect.fromLTRB(.34, .45, .66, .63),
                        key: const Key('cat-v2-layer-mouth-open'),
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
    final ambient = _ambient(p.ambientTone);
    if (ambient != null) cat = ColorFiltered(colorFilter: ambient, child: cat);
    return Stack(
      key: const Key('cat-v2-renderer'),
      fit: StackFit.expand,
      alignment: Alignment.bottomCenter,
      clipBehavior: Clip.none,
      children: [
        if (widget.showContactShadow) _shadow(p.visualState, frame),
        RepaintBoundary(child: cat),
      ],
    );
  }

  double _eyelidOpacity(CatAnimationPresentation p) {
    if (p.visualState == CatVisualState.sleeping) return 0;
    final applicable =
        p.visualState == CatVisualState.neutral ||
        p.visualState == CatVisualState.happy ||
        p.visualState == CatVisualState.headTouch ||
        p.visualState == CatVisualState.cheekTouch ||
        p.visualState == CatVisualState.keepCompany ||
        p.visualState == CatVisualState.sleepy;
    return applicable
        ? CatMotionProfile.blinkOpacity(p.blinkProgress, slow: p.slowBlink)
        : 0;
  }

  ColorFilter? _ambient(CatAmbientTone tone) => switch (tone) {
    CatAmbientTone.morning => const ColorFilter.matrix(<double>[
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
    CatAmbientTone.day => null,
    CatAmbientTone.sunset => const ColorFilter.matrix(<double>[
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
    CatAmbientTone.night => const ColorFilter.matrix(<double>[
      .88,
      0,
      0,
      0,
      0,
      0,
      .90,
      0,
      0,
      0,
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

  Widget _shadow(CatVisualState state, CatMotionFrame frame) {
    final resting =
        state == CatVisualState.sleepy ||
        state == CatVisualState.sleeping ||
        state == CatVisualState.keepCompany;
    final lift = (-frame.bodyTranslate.dy / .018).clamp(0.0, 1.0);
    return Align(
      key: const Key('cat-v2-contact-shadow'),
      // CAT V2's measured alpha feet finish above the 1024 canvas bottom;
      // align the soft contact shadow to that real baseline, not the canvas.
      alignment: const Alignment(0, .67),
      child: Container(
        width: widget.size * (resting ? .39 : .36) * (1 - .07 * lift),
        height: widget.size * (resting ? .07 : .06),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(widget.size),
          gradient: RadialGradient(
            radius: .9,
            colors: [
              Color.fromRGBO(0, 0, 0, .18 * (1 - .2 * lift)),
              Color.fromRGBO(0, 0, 0, .06),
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

  Widget _clippedAsset(String path, Rect rect, {required Key key}) => ClipRect(
    clipper: _NormalizedRectClipper(rect),
    child: _asset(path, key: key),
  );

  Widget _headAsset(String path, {required Key key}) => ClipPath(
    clipper: const _CatHeadClipper(),
    child: _asset(path, key: key),
  );

  Widget _fallback() => Image.asset(
    CatAssetRegistryV2.reference,
    key: const Key('cat-v2-layer-reference-fallback'),
    fit: BoxFit.contain,
    alignment: Alignment.bottomCenter,
    gaplessPlayback: true,
    errorBuilder: (_, _, _) => const Center(
      child: Icon(
        Icons.pets,
        key: Key('cat-v2-generic-fallback'),
        color: AppColors.textSubtle,
      ),
    ),
  );
}

class _CatTransform extends StatelessWidget {
  const _CatTransform({
    required this.child,
    required this.translate,
    required this.scale,
    required this.pivot,
    this.rotation = 0,
    this.transformKey,
  });
  final Widget child;
  final Offset translate;
  final Offset scale;
  final Offset pivot;
  final double rotation;
  final Key? transformKey;
  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (_, constraints) => Transform.translate(
      offset: Offset(
        translate.dx * constraints.maxWidth,
        translate.dy * constraints.maxHeight,
      ),
      child: Transform.rotate(
        key: transformKey,
        angle: rotation,
        alignment: Alignment(pivot.dx * 2 - 1, pivot.dy * 2 - 1),
        child: Transform.scale(
          scaleX: scale.dx,
          scaleY: scale.dy,
          alignment: Alignment(pivot.dx * 2 - 1, pivot.dy * 2 - 1),
          child: child,
        ),
      ),
    ),
  );
}

class _CatHeadClipper extends CustomClipper<Path> {
  const _CatHeadClipper();
  @override
  Path getClip(Size s) => Path()
    ..moveTo(.20 * s.width, .16 * s.height)
    ..lineTo(.80 * s.width, .16 * s.height)
    ..lineTo(.80 * s.width, .56 * s.height)
    // State-head sheets contain a source-only tail overlap at this lower
    // right edge. The locked reference remains the single tail silhouette.
    ..lineTo(.61 * s.width, .56 * s.height)
    ..lineTo(.61 * s.width, .69 * s.height)
    ..lineTo(.33 * s.width, .69 * s.height)
    ..lineTo(.33 * s.width, .56 * s.height)
    ..lineTo(.20 * s.width, .56 * s.height)
    ..close();
  @override
  bool shouldReclip(covariant _CatHeadClipper oldClipper) => false;
}

class _CatReferenceBodyClipper extends CustomClipper<Path> {
  const _CatReferenceBodyClipper();
  @override
  Path getClip(Size s) => Path()
    ..moveTo(.30 * s.width, .54 * s.height)
    ..lineTo(.70 * s.width, .54 * s.height)
    ..quadraticBezierTo(
      .74 * s.width,
      .64 * s.height,
      .75 * s.width,
      .86 * s.height,
    )
    ..lineTo(.24 * s.width, .86 * s.height)
    ..quadraticBezierTo(
      .26 * s.width,
      .64 * s.height,
      .30 * s.width,
      .54 * s.height,
    )
    ..close();
  @override
  bool shouldReclip(covariant _CatReferenceBodyClipper oldClipper) => false;
}

class _NormalizedRectClipper extends CustomClipper<Rect> {
  const _NormalizedRectClipper(this.rect);
  final Rect rect;
  @override
  Rect getClip(Size s) => Rect.fromLTRB(
    rect.left * s.width,
    rect.top * s.height,
    rect.right * s.width,
    rect.bottom * s.height,
  );
  @override
  bool shouldReclip(covariant _NormalizedRectClipper oldClipper) =>
      oldClipper.rect != rect;
}
