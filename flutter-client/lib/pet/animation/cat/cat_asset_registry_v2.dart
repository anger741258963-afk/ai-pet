import '../../visual/cat_visual_state.dart';

/// Production whitelist for CAT V2. Source pose sheets and raw extraction
/// layers are intentionally not referenced by runtime code.
abstract final class CatAssetRegistryV2 {
  static const root = 'assets/pets/cat_v2';
  static const layersRoot = '$root/layers_v2';
  static const reference = '$root/reference_full_character.png';
  static const reference1024 = '$layersRoot/reference_full_character_1024.png';
  static const manifest = '$layersRoot/layout_manifest.json';
  static const eyelidLeft = '$layersRoot/eyelid_left.png';
  static const eyelidRight = '$layersRoot/eyelid_right.png';
  static const mouthOpen = '$layersRoot/mouth_open.png';
  static const headNeutral = '$layersRoot/head_state_neutral.png';
  static const headHappy = '$layersRoot/head_state_happy.png';
  static const headWorried = '$layersRoot/head_state_worried.png';
  static const headSleepy = '$layersRoot/head_state_sleepy.png';
  static const headSad = '$layersRoot/head_state_sad.png';
  static const headCurious = '$layersRoot/head_state_curious.png';
  static const headExcited = '$layersRoot/head_state_excited.png';
  static const headOpen = '$layersRoot/head_state_open.png';

  static const avatarNeutral = '$root/expression_neutral.png';
  static const avatarHappy = '$root/expression_happy.png';
  static const avatarSad = '$root/expression_sad.png';
  static const avatarWorried = '$root/expression_worried.png';
  static const avatarSleepy = '$root/expression_sleepy.png';
  static const avatarCurious = '$root/expression_curious.png';
  static const avatarExcited = '$root/expression_excited.png';
  static const avatarOpen = '$root/expression_open.png';

  static String headFor(CatVisualState state) => switch (state) {
    CatVisualState.happy ||
    CatVisualState.headTouch ||
    CatVisualState.cheekTouch => headHappy,
    CatVisualState.excited || CatVisualState.playing => headExcited,
    CatVisualState.worried => headWorried,
    CatVisualState.sad => headSad,
    CatVisualState.curious || CatVisualState.walking => headCurious,
    CatVisualState.sleepy ||
    CatVisualState.sleeping ||
    CatVisualState.keepCompany => headSleepy,
    CatVisualState.eating || CatVisualState.neutral => headNeutral,
  };

  static String avatarFor(CatVisualState state) => switch (state) {
    CatVisualState.happy ||
    CatVisualState.headTouch ||
    CatVisualState.cheekTouch => avatarHappy,
    CatVisualState.excited || CatVisualState.playing => avatarExcited,
    CatVisualState.worried => avatarWorried,
    CatVisualState.sad => avatarSad,
    CatVisualState.curious || CatVisualState.walking => avatarCurious,
    CatVisualState.sleepy ||
    CatVisualState.sleeping ||
    CatVisualState.keepCompany => avatarSleepy,
    CatVisualState.eating || CatVisualState.neutral => avatarNeutral,
  };

  static const runtimeAssets = <String>{
    reference,
    avatarNeutral,
    avatarHappy,
    avatarSad,
    avatarWorried,
    avatarSleepy,
    avatarCurious,
    avatarExcited,
    avatarOpen,
    reference1024,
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
