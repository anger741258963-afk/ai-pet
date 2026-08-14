import 'dart:math' as math;

abstract interface class DogAnimationRandomSource {
  double nextDouble();
  int nextInt(int max);
}

class SystemDogAnimationRandomSource implements DogAnimationRandomSource {
  SystemDogAnimationRandomSource([math.Random? random])
    : _random = random ?? math.Random();

  final math.Random _random;

  @override
  double nextDouble() => _random.nextDouble();

  @override
  int nextInt(int max) => _random.nextInt(max);
}

class SeededDogAnimationRandomSource extends SystemDogAnimationRandomSource {
  SeededDogAnimationRandomSource(int seed) : super(math.Random(seed));
}

enum DogIdleBehavior { none, headTilt, tailSway }

class DogIdleBehaviorScheduler {
  const DogIdleBehaviorScheduler(this.random);

  final DogAnimationRandomSource random;

  Duration nextDelay() => Duration(milliseconds: 6000 + random.nextInt(8001));

  DogIdleBehavior nextBehavior() => random.nextDouble() < .68
      ? DogIdleBehavior.headTilt
      : DogIdleBehavior.tailSway;
}
