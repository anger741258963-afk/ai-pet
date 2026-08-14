import 'pet_visual_config.dart';
import '../visual/dog_visual_state.dart';

/// Single source of truth for the formal DOG V2 art package.
///
/// The production package keeps cropped transparent layers for the future
/// calibrated/Rive rig. Its manifest does not provide each crop's canvas
/// position, so the current Flutter runtime renders the locked full-character
/// reference instead of guessing a composition.
abstract final class DogAssetRegistry {
  static const root = 'assets/pets/dog_v2';
  static const manifest = '$root/manifest.json';
  static const animationSpec = '$root/animation_spec.json';
  static const reference = '$root/reference_full_character.png';
  static const thumbnail = '$root/expression_neutral.png';
  static const expressionNeutral = '$root/expression_neutral.png';
  static const expressionHappy = '$root/expression_happy.png';
  static const expressionSad = '$root/expression_sad.png';
  static const expressionWorried = '$root/expression_worried.png';
  static const expressionSleepy = '$root/expression_sleepy.png';
  static const expressionCurious = '$root/expression_curious.png';
  static const expressionExcited = '$root/expression_excited.png';
  static const expressionOpen = '$root/expression_open.png';

  static String avatarAsset(DogVisualState state) => switch (state) {
    DogVisualState.happy ||
    DogVisualState.headTouch ||
    DogVisualState.cheekTouch => expressionHappy,
    DogVisualState.excited || DogVisualState.playing => expressionExcited,
    DogVisualState.sleepy ||
    DogVisualState.sleeping ||
    DogVisualState.keepCompany ||
    DogVisualState.eating => expressionSleepy,
    DogVisualState.worried => expressionWorried,
    DogVisualState.sad => expressionSad,
    DogVisualState.curious || DogVisualState.walking => expressionCurious,
    DogVisualState.neutral => expressionNeutral,
  };

  static const expressionAssets = <String>{
    expressionNeutral,
    expressionHappy,
    expressionSad,
    expressionWorried,
    expressionSleepy,
    expressionCurious,
    expressionExcited,
    expressionOpen,
  };

  static const layers = <PetLayerKind, String>{
    PetLayerKind.tail: '$root/tail.png',
    PetLayerKind.body: '$root/body.png',
    PetLayerKind.backLeftPaw: '$root/paw_back_left.png',
    PetLayerKind.backRightPaw: '$root/paw_back_right.png',
    PetLayerKind.leftPaw: '$root/paw_front_left.png',
    PetLayerKind.rightPaw: '$root/paw_front_right.png',
    PetLayerKind.bandana: '$root/bandana.png',
    PetLayerKind.leftEar: '$root/ear_left.png',
    PetLayerKind.rightEar: '$root/ear_right.png',
    PetLayerKind.head: '$root/head.png',
    PetLayerKind.leftEye: '$root/eye_left.png',
    PetLayerKind.rightEye: '$root/eye_right.png',
    PetLayerKind.leftPupil: '$root/pupil_left.png',
    PetLayerKind.rightPupil: '$root/pupil_right.png',
    PetLayerKind.leftBrow: '$root/eyebrow_left.png',
    PetLayerKind.rightBrow: '$root/eyebrow_right.png',
    PetLayerKind.leftEyelid: '$root/eyelid_left.png',
    PetLayerKind.rightEyelid: '$root/eyelid_right.png',
    PetLayerKind.neutralMouth: '$root/mouth_neutral.png',
    PetLayerKind.happyMouth: '$root/mouth_happy.png',
    PetLayerKind.openMouth: '$root/mouth_open.png',
    PetLayerKind.sadMouth: '$root/mouth_sad.png',
  };

  static Set<String> get rigAssets => <String>{
    manifest,
    animationSpec,
    reference,
    thumbnail,
    ...expressionAssets,
    ...layers.values,
  };
}
