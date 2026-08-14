import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/pet/animation/dog/dog_animation_random_source.dart';

void main() {
  test('seeded random source makes idle scheduling deterministic', () {
    final first = DogIdleBehaviorScheduler(
      SeededDogAnimationRandomSource(2408),
    );
    final second = DogIdleBehaviorScheduler(
      SeededDogAnimationRandomSource(2408),
    );

    for (var index = 0; index < 24; index += 1) {
      expect(first.nextDelay(), second.nextDelay());
      expect(first.nextBehavior(), second.nextBehavior());
    }
  });

  test('idle scheduler stays within the audited 6-14 second window', () {
    final scheduler = DogIdleBehaviorScheduler(
      SeededDogAnimationRandomSource(7),
    );

    for (var index = 0; index < 100; index += 1) {
      expect(
        scheduler.nextDelay().inMilliseconds,
        inInclusiveRange(6000, 14000),
      );
      expect(DogIdleBehavior.values, contains(scheduler.nextBehavior()));
    }
  });
}
