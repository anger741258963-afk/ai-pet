import 'dart:math' as math;

abstract interface class CatAnimationRandomSource {
  double nextDouble();
  int nextInt(int max);
}

class SystemCatAnimationRandomSource implements CatAnimationRandomSource {
  SystemCatAnimationRandomSource([math.Random? random])
    : _random = random ?? math.Random();
  final math.Random _random;
  @override
  double nextDouble() => _random.nextDouble();
  @override
  int nextInt(int max) => _random.nextInt(max);
}

class SeededCatAnimationRandomSource extends SystemCatAnimationRandomSource {
  SeededCatAnimationRandomSource(int seed) : super(math.Random(seed));
}
