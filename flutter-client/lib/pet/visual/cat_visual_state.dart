import 'care_presentation_result.dart';

/// Product-facing CAT V2 presentation states. They deliberately resolve from
/// pet/care facts only; story attention never changes the cat's pose.
enum CatVisualState {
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

enum CatReactionIntensity { fresh, familiar, saturated }

enum CatAmbientTone { morning, day, sunset, night }

abstract final class CatVisualStateResolver {
  static CatVisualState resolve({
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
    if (accepted && reaction != null) {
      final state = switch (reaction) {
        'TOUCH_HEAD' => CatVisualState.headTouch,
        'TOUCH_CHEEK' => CatVisualState.cheekTouch,
        'PLAY' => CatVisualState.playing,
        'FEED' => CatVisualState.eating,
        'KEEP_COMPANY' => CatVisualState.keepCompany,
        _ => null,
      };
      if (state != null) return state;
    }
    final normalizedStatus = status.trim().toUpperCase();
    final normalizedBehavior = behavior.trim().toUpperCase();
    if (_sleeping.contains(normalizedStatus) ||
        _sleeping.contains(normalizedBehavior)) {
      return CatVisualState.sleeping;
    }
    if (_playing.contains(normalizedBehavior)) return CatVisualState.playing;
    if (_eating.contains(normalizedBehavior)) return CatVisualState.eating;
    if (_walking.contains(normalizedBehavior) ||
        _walking.contains(normalizedStatus)) {
      return CatVisualState.walking;
    }
    if (_resting.contains(normalizedBehavior) ||
        _resting.contains(normalizedStatus)) {
      return CatVisualState.sleepy;
    }
    if (_curious.contains(normalizedBehavior)) return CatVisualState.curious;
    if (mood >= 82) return CatVisualState.excited;
    if (mood >= 68) return CatVisualState.happy;
    if (mood < 25) return CatVisualState.sad;
    if (mood < 40) return CatVisualState.worried;
    return CatVisualState.neutral;
  }

  static CatReactionIntensity intensity(String? repeatStage) =>
      switch (repeatStage?.trim().toUpperCase()) {
        'SATURATED' => CatReactionIntensity.saturated,
        'FAMILIAR' => CatReactionIntensity.familiar,
        _ => CatReactionIntensity.fresh,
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
