import '../../visual/dog_visual_state.dart';

/// Runtime-only DOG V2 layered assets. Art sheets and QA previews deliberately
/// stay outside this registry so production views never decode them.
abstract final class DogAssetRegistryV2 {
  static const root = 'assets/pets/dog_v2/layers_v2';
  static const reference = '$root/reference_full_character_1024.png';
  static const manifest = '$root/layout_manifest.json';
  static const body = '$root/body_base.png';
  static const tail = '$root/tail.png';
  static const eyelidLeft = '$root/eyelid_left.png';
  static const eyelidRight = '$root/eyelid_right.png';
  static const mouthOpen = '$root/mouth_open.png';
  static const headNeutral = '$root/head_state_neutral.png';
  static const headHappy = '$root/head_state_happy.png';
  static const headWorried = '$root/head_state_worried.png';
  static const headSleepy = '$root/head_state_sleepy.png';
  static const headSad = '$root/head_state_sad.png';
  static const headCurious = '$root/head_state_curious.png';
  static const headExcited = '$root/head_state_excited.png';
  static const headOpen = '$root/head_state_open.png';

  static String headFor(DogVisualState state) => switch (state) {
    DogVisualState.happy ||
    DogVisualState.headTouch ||
    DogVisualState.cheekTouch => headHappy,
    DogVisualState.excited || DogVisualState.playing => headExcited,
    DogVisualState.worried => headWorried,
    DogVisualState.sad => headSad,
    DogVisualState.curious || DogVisualState.walking => headCurious,
    DogVisualState.sleepy ||
    DogVisualState.sleeping ||
    DogVisualState.keepCompany => headSleepy,
    DogVisualState.eating || DogVisualState.neutral => headNeutral,
  };

  static const runtimeAssets = <String>{
    reference,
    manifest,
    eyelidLeft,
    eyelidRight,
    mouthOpen,
    headNeutral,
    headHappy,
    headWorried,
    headSleepy,
    headSad,
    headCurious,
    headExcited,
    headOpen,
  };
}
