import '../../visual/dog_visual_state.dart';

/// Separates a persistent loop from a temporary reaction contract. The Home
/// flow owns when a reaction ends and supplies the next server-resolved state.
class DogAnimationSequence {
  const DogAnimationSequence({
    required this.state,
    required this.duration,
    required this.loop,
    required this.temporaryReaction,
  });

  final DogVisualState state;
  final Duration duration;
  final bool loop;
  final bool temporaryReaction;

  static DogAnimationSequence forState(DogVisualState state) => switch (state) {
    DogVisualState.playing => const DogAnimationSequence(
      state: DogVisualState.playing,
      duration: Duration(milliseconds: 1800),
      loop: false,
      temporaryReaction: true,
    ),
    DogVisualState.eating => const DogAnimationSequence(
      state: DogVisualState.eating,
      duration: Duration(milliseconds: 1600),
      loop: false,
      temporaryReaction: true,
    ),
    DogVisualState.headTouch ||
    DogVisualState.cheekTouch => DogAnimationSequence(
      state: state,
      duration: const Duration(milliseconds: 900),
      loop: false,
      temporaryReaction: true,
    ),
    DogVisualState.keepCompany => const DogAnimationSequence(
      state: DogVisualState.keepCompany,
      duration: Duration(milliseconds: 2200),
      loop: false,
      temporaryReaction: true,
    ),
    DogVisualState.happy => const DogAnimationSequence(
      state: DogVisualState.happy,
      duration: Duration(milliseconds: 1600),
      loop: true,
      temporaryReaction: false,
    ),
    DogVisualState.excited => const DogAnimationSequence(
      state: DogVisualState.excited,
      duration: Duration(milliseconds: 1300),
      loop: true,
      temporaryReaction: false,
    ),
    DogVisualState.worried || DogVisualState.sad => DogAnimationSequence(
      state: state,
      duration: const Duration(milliseconds: 3200),
      loop: true,
      temporaryReaction: false,
    ),
    DogVisualState.sleepy || DogVisualState.sleeping => DogAnimationSequence(
      state: state,
      duration: const Duration(milliseconds: 5600),
      loop: true,
      temporaryReaction: false,
    ),
    _ => DogAnimationSequence(
      state: state,
      duration: const Duration(milliseconds: 4400),
      loop: true,
      temporaryReaction: false,
    ),
  };
}
