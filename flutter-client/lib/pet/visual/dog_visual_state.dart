import 'care_presentation_result.dart';

/// Product-facing DOG V2 visual states. These are presentation semantics only;
/// they never alter server-owned pet state or story progress.
enum DogVisualState {
  neutral,
  happy,
  sleepy,
  sleeping,
  worried,
  sad,
  curious,
  excited,
  playing,
  eating,
  walking,
  headTouch,
  cheekTouch,
  keepCompany,
}

enum DogReactionIntensity { fresh, familiar, saturated }

enum DogAmbientTone { morning, day, sunset, night }

/// Resolves only real pet and care facts. Story/event waiting state is
/// intentionally absent so it cannot override the dog's behavior.
abstract final class DogVisualStateResolver {
  static DogVisualState resolve({
    required String behavior,
    required String status,
    required int mood,
    String? reactionAction,
    String? reactionCode,
    String? repeatStage,
    bool reactionEffective = true,
  }) {
    final reaction = reactionAction?.trim().toUpperCase();
    final accepted = CarePresentationResult.accepted(
      effective: reactionEffective,
      reactionCode: reactionCode,
      repeatStage: repeatStage,
    );
    if (reaction != null && reaction.isNotEmpty && accepted) {
      final reactionState = switch (reaction) {
        'TOUCH_HEAD' => DogVisualState.headTouch,
        'TOUCH_CHEEK' => DogVisualState.cheekTouch,
        'PLAY' => DogVisualState.playing,
        'FEED' => DogVisualState.eating,
        'KEEP_COMPANY' => DogVisualState.keepCompany,
        _ => null,
      };
      if (reactionState != null) return reactionState;
    }

    final normalizedStatus = status.trim().toUpperCase();
    final normalizedBehavior = behavior.trim().toUpperCase();
    if (_sleeping.contains(normalizedStatus) ||
        _sleeping.contains(normalizedBehavior)) {
      return DogVisualState.sleeping;
    }
    if (_playing.contains(normalizedBehavior)) return DogVisualState.playing;
    if (_eating.contains(normalizedBehavior)) return DogVisualState.eating;
    if (_walking.contains(normalizedBehavior) ||
        _walking.contains(normalizedStatus)) {
      return DogVisualState.walking;
    }
    if (_resting.contains(normalizedBehavior) ||
        _resting.contains(normalizedStatus)) {
      return DogVisualState.sleepy;
    }
    if (_curious.contains(normalizedBehavior)) return DogVisualState.curious;

    if (mood >= 82) return DogVisualState.excited;
    if (mood >= 68) return DogVisualState.happy;
    if (mood < 25) return DogVisualState.sad;
    if (mood < 40) return DogVisualState.worried;
    return DogVisualState.neutral;
  }

  static DogReactionIntensity intensity(String? repeatStage) =>
      switch (repeatStage?.trim().toUpperCase()) {
        'SATURATED' => DogReactionIntensity.saturated,
        'FAMILIAR' => DogReactionIntensity.familiar,
        _ => DogReactionIntensity.fresh,
      };

  static const _sleeping = {'SLEEP', 'SLEEPING', 'ASLEEP'};
  static const _playing = {'PLAY', 'PLAYING'};
  static const _eating = {'FEED', 'EAT', 'EATING'};
  static const _walking = {
    'WALK',
    'WALKING',
    'OUTING',
    'EXPLORING',
    'NORMAL_OUTING',
  };
  static const _resting = {'REST', 'RESTING', 'KEEP_COMPANY'};
  static const _curious = {'OBSERVE', 'OBSERVING', 'CURIOUS'};
}
