import '../../visual/cat_visual_state.dart';

class CatAnimationPresentation {
  const CatAnimationPresentation({
    required this.visualState,
    required this.intensity,
    required this.talking,
    required this.ambientTone,
    required this.persistentProgress,
    required this.blinkProgress,
    required this.talkingProgress,
    required this.tapProgress,
    this.entryProgress = 1,
    this.slowBlink = false,
  });
  final CatVisualState visualState;
  final CatReactionIntensity intensity;
  final bool talking;
  final CatAmbientTone ambientTone;
  final double persistentProgress;
  final double blinkProgress;
  final double talkingProgress;
  final double tapProgress;
  final double entryProgress;
  final bool slowBlink;
}
