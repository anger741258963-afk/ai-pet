import 'dart:math' as math;
import 'dart:ui';

import '../../visual/cat_visual_state.dart';
import 'cat_animation_random_source.dart';

class CatMotionFrame {
  const CatMotionFrame({
    this.bodyTranslate = Offset.zero,
    this.bodyScale = const Offset(1, 1),
    this.headTranslate = Offset.zero,
    this.headScale = const Offset(1, 1),
    this.headRotation = 0,
  });
  final Offset bodyTranslate;
  final Offset bodyScale;
  final Offset headTranslate;
  final Offset headScale;
  final double headRotation;
}

/// CAT V2 uses deliberately restrained, biological motion. Values are canvas
/// fractions, keeping the seated silhouette stable and feet on the scene floor.
abstract final class CatMotionProfile {
  static CatMotionFrame sample(
    CatVisualState state,
    double progress,
    CatReactionIntensity intensity, {
    double tapProgress = 0,
    double entryProgress = 1,
  }) {
    final p = progress.clamp(0.0, 1.0);
    final wave = math.sin(p * math.pi * 2);
    final pulse = (math.sin(p * math.pi * 2 - math.pi / 2) + 1) / 2;
    final strength = switch (intensity) {
      CatReactionIntensity.fresh => 1.0,
      CatReactionIntensity.familiar => .58,
      CatReactionIntensity.saturated => .18,
    };
    final tap = math.sin(tapProgress.clamp(0.0, 1.0) * math.pi);
    final entry = math.sin(entryProgress.clamp(0.0, 1.0) * math.pi);
    final frame = switch (state) {
      CatVisualState.neutral => CatMotionFrame(
        bodyScale: Offset(1, 1 + .0035 * pulse),
        headTranslate: Offset(0, -.0008 * wave),
        headRotation: _degrees(.22 * wave),
      ),
      CatVisualState.happy => CatMotionFrame(
        bodyTranslate: Offset(0, -.006 * entry),
        bodyScale: Offset(1 + .002 * entry, 1 + .004 * pulse + .005 * entry),
        headTranslate: Offset(0, -.004 * entry),
        headRotation: _degrees(.24 * wave),
      ),
      CatVisualState.excited => CatMotionFrame(
        bodyTranslate: Offset(.001 * wave, -.010 * entry),
        bodyScale: Offset(1 + .003 * entry, 1 + .006 * entry),
        headTranslate: Offset(.001 * wave, -.005 * entry),
        headRotation: _degrees(.42 * wave),
      ),
      CatVisualState.worried => CatMotionFrame(
        bodyTranslate: const Offset(0, .003),
        bodyScale: const Offset(1, .996),
        headTranslate: Offset(.0005 * wave, .003),
        headRotation: _degrees(-.35 + .25 * wave),
      ),
      CatVisualState.sad => const CatMotionFrame(
        bodyTranslate: Offset(0, .005),
        bodyScale: Offset(1, .994),
        headTranslate: Offset(0, .005),
      ),
      CatVisualState.curious => CatMotionFrame(
        headTranslate: Offset(.0015, -.001 * wave),
        headRotation: _degrees(2.8 + .35 * wave),
      ),
      CatVisualState.sleepy || CatVisualState.sleeping => CatMotionFrame(
        bodyTranslate: Offset(0, .004 + .0008 * wave),
        bodyScale: Offset(1, .996 + .0015 * pulse),
        headTranslate: Offset(0, .005 + .0008 * wave),
        headRotation: _degrees(.6),
      ),
      CatVisualState.playing => CatMotionFrame(
        bodyTranslate: Offset(
          .002 * wave * strength,
          -.014 * math.sin(p * math.pi) * strength,
        ),
        bodyScale: Offset(
          1 + .006 * pulse * strength,
          1 + .010 * pulse * strength,
        ),
        headTranslate: Offset(.003 * wave * strength, -.005 * pulse * strength),
        headRotation: _degrees(1.2 * wave * strength),
      ),
      CatVisualState.eating => CatMotionFrame(
        headTranslate: Offset(
          0,
          .014 * math.sin(p * math.pi * 3).abs() * strength,
        ),
        headRotation: _degrees(
          1.5 * math.sin(p * math.pi * 3).abs() * strength,
        ),
      ),
      CatVisualState.walking => CatMotionFrame(
        bodyTranslate: Offset(.003 * wave, -.002 * pulse),
        headRotation: _degrees(.45 * wave),
      ),
      CatVisualState.headTouch => CatMotionFrame(
        headTranslate: Offset(0, -.010 * pulse * strength),
        headScale: Offset(
          1 + .006 * pulse * strength,
          1 + .006 * pulse * strength,
        ),
      ),
      CatVisualState.cheekTouch => CatMotionFrame(
        headTranslate: Offset(
          .004 * pulse * strength,
          -.002 * pulse * strength,
        ),
        headRotation: _degrees(4.2 * pulse * strength),
      ),
      CatVisualState.keepCompany => CatMotionFrame(
        bodyTranslate: Offset(0, .004 + .001 * wave),
        bodyScale: Offset(1, .996 + .002 * pulse),
        headTranslate: const Offset(0, .003),
        headRotation: _degrees(.45),
      ),
    };
    return CatMotionFrame(
      bodyTranslate: frame.bodyTranslate + Offset(0, -.002 * tap),
      bodyScale: frame.bodyScale,
      headTranslate: frame.headTranslate + Offset(0, -.003 * tap),
      headScale: frame.headScale,
      headRotation: frame.headRotation + _degrees(.65 * tap),
    );
  }

  static Duration cycleDuration(
    CatVisualState state,
    CatAnimationRandomSource random,
  ) => switch (state) {
    CatVisualState.neutral => Duration(
      milliseconds: 4200 + random.nextInt(1301),
    ),
    CatVisualState.happy => Duration(milliseconds: 4000 + random.nextInt(1001)),
    CatVisualState.excited => Duration(
      milliseconds: 2500 + random.nextInt(701),
    ),
    CatVisualState.worried => Duration(
      milliseconds: 3600 + random.nextInt(901),
    ),
    CatVisualState.sad => Duration(milliseconds: 5600 + random.nextInt(1201)),
    CatVisualState.sleepy || CatVisualState.sleeping => Duration(
      milliseconds: 5800 + random.nextInt(1201),
    ),
    CatVisualState.playing => const Duration(milliseconds: 1700),
    CatVisualState.eating => const Duration(milliseconds: 1700),
    CatVisualState.headTouch ||
    CatVisualState.cheekTouch => const Duration(milliseconds: 900),
    CatVisualState.keepCompany => const Duration(milliseconds: 2200),
    _ => Duration(milliseconds: 4200 + random.nextInt(1301)),
  };

  static Duration entryDuration(CatVisualState state) => switch (state) {
    CatVisualState.happy => const Duration(milliseconds: 720),
    CatVisualState.excited => const Duration(milliseconds: 820),
    _ => Duration.zero,
  };

  static double blinkOpacity(double progress, {required bool slow}) {
    final p = progress.clamp(0.0, 1.0);
    if (!slow) {
      return p < .38
          ? p / .38
          : p < .62
          ? 1
          : 1 - (p - .62) / .38;
    }
    if (p < .34) return p / .34;
    if (p < .66) return 1;
    return 1 - (p - .66) / .34;
  }

  static double _degrees(double value) => value * math.pi / 180;
}
