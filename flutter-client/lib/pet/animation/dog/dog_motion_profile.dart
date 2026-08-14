import 'dart:math' as math;
import 'dart:ui';

import '../../visual/dog_visual_state.dart';
import 'dog_animation_sequence.dart';
import 'dog_animation_random_source.dart';

class DogMotionFrame {
  const DogMotionFrame({
    this.bodyTranslate = Offset.zero,
    this.bodyScale = const Offset(1, 1),
    this.headTranslate = Offset.zero,
    this.headScale = const Offset(1, 1),
    this.headRotation = 0,
    this.tailRotation = 0,
  });

  final Offset bodyTranslate;
  final Offset bodyScale;
  final Offset headTranslate;
  final Offset headScale;
  final double headRotation;
  final double tailRotation;
}

class DogMotionProfile {
  const DogMotionProfile._(this.state, this.sequence);

  final DogVisualState state;
  final DogAnimationSequence sequence;

  static DogMotionProfile forState(DogVisualState state) =>
      DogMotionProfile._(state, DogAnimationSequence.forState(state));

  DogMotionFrame sample(
    double progress,
    DogReactionIntensity intensity, {
    double tapProgress = 0,
    double entryProgress = 1,
    DogIdleBehavior idleBehavior = DogIdleBehavior.none,
    double idleBehaviorProgress = 0,
  }) {
    final p = progress.clamp(0.0, 1.0);
    final wave = math.sin(p * math.pi * 2);
    final pulse = (math.sin(p * math.pi * 2 - math.pi / 2) + 1) / 2;
    final double strength = switch (intensity) {
      DogReactionIntensity.fresh => 1,
      DogReactionIntensity.familiar => .55,
      DogReactionIntensity.saturated => .16,
    };
    final tap = math.sin(tapProgress.clamp(0, 1) * math.pi);
    final tapRotation = tap * _degrees(1.3);
    final tapScale = tap * .006;
    final entry = entryProgress.clamp(0.0, 1.0);
    final entryEnvelope = math.sin(entry * math.pi);
    final entryRebound = math.sin(entry * math.pi * 2);
    final accent = math.sin(idleBehaviorProgress.clamp(0, 1) * math.pi);

    final frame = switch (state) {
      DogVisualState.neutral => DogMotionFrame(
        bodyTranslate: Offset(0, -.0015 * wave),
        bodyScale: Offset(1, 1 + .006 * pulse),
        headTranslate: Offset(0, -.001 * wave),
        headRotation: _degrees(.3 * wave),
        tailRotation: _degrees(.7 * wave),
      ),
      DogVisualState.happy => DogMotionFrame(
        bodyTranslate: Offset(
          0,
          -.0015 * wave - .014 * entryEnvelope + .003 * entryRebound,
        ),
        bodyScale: Offset(
          1 + .003 * pulse + .004 * entryEnvelope,
          1 + .006 * pulse + .008 * entryEnvelope,
        ),
        headTranslate: Offset(0, -.0015 * wave - .004 * entryEnvelope),
        headRotation: _degrees(.25 * wave + .45 * entryRebound),
        tailRotation: _degrees(2.5 * wave),
      ),
      DogVisualState.excited => DogMotionFrame(
        bodyTranslate: Offset(
          .0015 * wave,
          -.002 * wave - .018 * entryEnvelope + .004 * entryRebound,
        ),
        bodyScale: Offset(
          1 + .004 * pulse + .005 * entryEnvelope,
          1 + .007 * pulse + .01 * entryEnvelope,
        ),
        headTranslate: Offset(.001 * wave, -.002 * wave),
        headRotation: _degrees(.45 * wave + .8 * entryRebound),
        tailRotation: _degrees(4.5 * wave),
      ),
      DogVisualState.worried => DogMotionFrame(
        bodyTranslate: const Offset(0, .004),
        bodyScale: const Offset(1, .995),
        headTranslate: Offset(.0008 * wave, .003),
        headRotation: _degrees(-.4 + .8 * wave),
        tailRotation: _degrees(.2 * wave),
      ),
      DogVisualState.sad => DogMotionFrame(
        bodyTranslate: const Offset(0, .007),
        bodyScale: const Offset(1, .99),
        headTranslate: const Offset(0, .009),
        headRotation: _degrees(1.2),
        tailRotation: _degrees(-2),
      ),
      DogVisualState.curious => DogMotionFrame(
        headTranslate: Offset(.002 + .001 * wave, 0),
        headRotation: _degrees(2.5 + .35 * wave),
        tailRotation: _degrees(1.5 * wave),
      ),
      DogVisualState.sleepy || DogVisualState.sleeping => DogMotionFrame(
        bodyTranslate: Offset(0, .006 + .001 * wave),
        bodyScale: Offset(1, .994 + .0025 * pulse),
        headTranslate: Offset(0, .009 + .001 * wave),
        headRotation: _degrees(.8 + .12 * wave),
      ),
      DogVisualState.playing => DogMotionFrame(
        bodyTranslate: Offset(
          .005 * wave * strength,
          -.018 * math.sin(p * math.pi) * strength,
        ),
        bodyScale: Offset(
          1 + .012 * pulse * strength,
          1 + .018 * pulse * strength,
        ),
        headTranslate: Offset(.005 * wave * strength, -.008 * pulse * strength),
        headRotation: _degrees(1.8 * wave * strength),
        tailRotation: _degrees(5 * wave * strength),
      ),
      DogVisualState.eating => DogMotionFrame(
        bodyTranslate: const Offset(0, .002),
        headTranslate: Offset(
          0,
          .018 * math.sin(p * math.pi * 2).abs() * strength,
        ),
        headRotation: _degrees(
          2.1 * math.sin(p * math.pi * 2).abs() * strength,
        ),
      ),
      DogVisualState.walking => DogMotionFrame(
        bodyTranslate: Offset(.006 * wave, -.005 * pulse),
        headRotation: _degrees(.45 * wave),
        tailRotation: _degrees(4 * wave),
      ),
      DogVisualState.headTouch => DogMotionFrame(
        bodyTranslate: Offset(0, .005 * pulse * strength),
        headTranslate: Offset(0, -.012 * pulse * strength),
        headScale: Offset(
          1 + .012 * pulse * strength,
          1 + .012 * pulse * strength,
        ),
        headRotation: _degrees(.4 * wave * strength),
        tailRotation: _degrees(3.5 * wave * strength),
      ),
      DogVisualState.cheekTouch => DogMotionFrame(
        headTranslate: Offset(
          .006 * pulse * strength,
          -.003 * pulse * strength,
        ),
        headScale: Offset(
          1 + .008 * pulse * strength,
          1 + .008 * pulse * strength,
        ),
        headRotation: _degrees(3 * pulse * strength),
        tailRotation: _degrees(3 * wave * strength),
      ),
      DogVisualState.keepCompany => DogMotionFrame(
        bodyTranslate: Offset(0, .006 + .002 * wave),
        bodyScale: Offset(1, .993 + .003 * pulse),
        headTranslate: Offset(0, .005 + .001 * wave),
        headRotation: _degrees(.7),
      ),
    };

    final accentRotation = idleBehavior == DogIdleBehavior.headTilt
        ? _degrees(1.4 * accent)
        : 0.0;
    final accentTail = idleBehavior == DogIdleBehavior.tailSway
        ? _degrees(3.2 * math.sin(idleBehaviorProgress * math.pi * 2))
        : 0.0;
    return DogMotionFrame(
      bodyTranslate: frame.bodyTranslate + Offset(0, -.003 * tap),
      bodyScale: frame.bodyScale + Offset(tapScale, tapScale),
      headTranslate: frame.headTranslate + Offset(.002 * tap, -.004 * tap),
      headScale: frame.headScale,
      headRotation: frame.headRotation + tapRotation + accentRotation,
      tailRotation: frame.tailRotation + accentTail,
    );
  }

  Duration cycleDuration(DogAnimationRandomSource random) => switch (state) {
    DogVisualState.neutral || DogVisualState.happy || DogVisualState.curious =>
      Duration(milliseconds: 3800 + random.nextInt(1401)),
    DogVisualState.worried => Duration(
      milliseconds: 2700 + random.nextInt(901),
    ),
    DogVisualState.excited => Duration(
      milliseconds: 3000 + random.nextInt(1201),
    ),
    DogVisualState.sad => Duration(milliseconds: 5200 + random.nextInt(1601)),
    DogVisualState.sleepy || DogVisualState.sleeping => Duration(
      milliseconds: 5000 + random.nextInt(1501),
    ),
    _ => sequence.duration,
  };

  Duration get entryDuration => switch (state) {
    DogVisualState.happy => const Duration(milliseconds: 820),
    DogVisualState.excited => const Duration(milliseconds: 1120),
    _ => Duration.zero,
  };

  static double _degrees(double value) => value * math.pi / 180;
}
