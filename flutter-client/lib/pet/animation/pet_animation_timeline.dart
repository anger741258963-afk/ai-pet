import 'dart:math' as math;

import 'package:flutter/animation.dart';

import 'pet_animation_state.dart';
import 'pet_animation_values.dart';

class PetAnimationTimeline {
  const PetAnimationTimeline._();

  static const durations = <PetBaseAnimation, Duration>{
    PetBaseAnimation.idle: Duration(milliseconds: 3033),
    PetBaseAnimation.happy: Duration(milliseconds: 1200),
    PetBaseAnimation.sad: Duration(milliseconds: 2800),
    PetBaseAnimation.sleep: Duration(milliseconds: 4400),
  };

  static PetAnimationValues sample(PetBaseAnimation state, double progress) {
    final p = progress.clamp(0.0, 1.0);
    return switch (state) {
      PetBaseAnimation.idle => PetAnimationValues(
        bodyY: _sample(p, [0, -8, -18, -8, 0]),
        headY: _sample(p, [0, 3, 6, 3, 0]),
        headRotation: _degrees(_sample(p, [0, .8, 1.5, .8, 0])),
        leftEarRotation: _degrees(_sample(p, [0, 1.8, -1.2, 1, 0])),
        rightEarRotation: _degrees(_sample(p, [0, -1.5, 1.4, -.8, 0])),
        tailRotation: _degrees(_sample(p, [0, 3, -4, 2, 0])),
      ),
      PetBaseAnimation.happy => PetAnimationValues(
        bodyY: _sample(p, [0, 12, -38, 10, -20, 5, 0]),
        headRotation: _degrees(_sample(p, [0, 4, -8, 6, -4, 2, 0])),
        leftEarRotation: _degrees(_sample(p, [0, 7, -16, 10, -11, 5, 0])),
        rightEarRotation: _degrees(_sample(p, [0, -7, 16, -10, 11, -5, 0])),
        tailRotation: _degrees(_sample(p, [0, 26, -30, 30, -26, 18, 0])),
        leftBrowRotation: _degrees(_sample(p, [0, -2, 3, -2, 0])),
        rightBrowRotation: _degrees(_sample(p, [0, 2, -3, 2, 0])),
      ),
      PetBaseAnimation.sad => PetAnimationValues(
        bodyY: _sample(p, [0, 4, 10, 10, 4, 0]),
        headY: _sample(p, [0, 16, 45, 45, 16, 0]),
        headRotation: _degrees(_sample(p, [0, 4, 11, 11, 4, 0])),
        leftEarRotation: _degrees(_sample(p, [0, -7, -22, -22, -7, 0])),
        rightEarRotation: _degrees(_sample(p, [0, 6, 17, 17, 6, 0])),
        tailRotation: _degrees(_sample(p, [0, -4, -8, -8, -4, 0])),
        pupilY: _sample(p, [0, 3, 9, 9, 3, 0]),
        leftBrowRotation: _degrees(_sample(p, [0, -6, -12, -12, -6, 0])),
        rightBrowRotation: _degrees(_sample(p, [0, 6, 12, 12, 6, 0])),
      ),
      PetBaseAnimation.sleep => PetAnimationValues(
        bodyY: _sample(p, [0, -3, -5, -3, 0]),
        headY: _sample(p, [0, 1, 2, 1, 0]),
        headRotation: _degrees(_sample(p, [0, 1, 2.5, 1, 0])),
        tailRotation: _degrees(_sample(p, [0, .8, 0, -.6, 0])),
      ),
    };
  }

  static PetAnimationValues tap(double progress) => PetAnimationValues(
    bodyY: _sample(progress, [0, 12, -24, 4, 0]),
    headRotation: _degrees(_sample(progress, [0, 10, -5, 2, 0])),
  );

  static double blinkOpacity(double progress) {
    if (progress < .2 || progress > .75) return 0;
    if (progress < .35) return (progress - .2) / .15;
    if (progress <= .6) return 1;
    return 1 - ((progress - .6) / .15);
  }

  static bool talkingMouthOpen(double progress) {
    final frame = (progress.clamp(0.0, .9999) * 60).floor();
    return (frame >= 6 && frame < 12) ||
        (frame >= 19 && frame < 27) ||
        (frame >= 34 && frame < 42) ||
        (frame >= 49 && frame < 55);
  }

  static double _sample(double progress, List<double> values) {
    if (values.length == 1) return values.single;
    final items = <TweenSequenceItem<double>>[];
    for (var i = 0; i < values.length - 1; i++) {
      items.add(
        TweenSequenceItem(
          tween: Tween<double>(
            begin: values[i],
            end: values[i + 1],
          ).chain(CurveTween(curve: Curves.easeInOut)),
          weight: 1,
        ),
      );
    }
    return TweenSequence<double>(items).transform(progress.clamp(0.0, 1.0));
  }

  static double _degrees(double value) => value * math.pi / 180;
}
