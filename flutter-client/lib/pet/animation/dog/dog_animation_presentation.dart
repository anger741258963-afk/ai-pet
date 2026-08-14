import '../../visual/dog_visual_state.dart';
import 'dog_animation_random_source.dart';

/// Fully resolved presentation input. The layered renderer never reads server
/// behavior/status/mood/story values and never guesses them from text.
class DogAnimationPresentation {
  const DogAnimationPresentation({
    required this.visualState,
    required this.intensity,
    required this.talking,
    required this.ambientTone,
    required this.persistentProgress,
    required this.blinkProgress,
    required this.talkingProgress,
    required this.tapProgress,
    this.entryProgress = 1,
    this.idleBehavior = DogIdleBehavior.none,
    this.idleBehaviorProgress = 0,
  });

  final DogVisualState visualState;
  final DogReactionIntensity intensity;
  final bool talking;
  final DogAmbientTone ambientTone;
  final double persistentProgress;
  final double blinkProgress;
  final double talkingProgress;
  final double tapProgress;
  final double entryProgress;
  final DogIdleBehavior idleBehavior;
  final double idleBehaviorProgress;
}
