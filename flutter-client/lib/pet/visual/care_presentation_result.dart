/// Single presentation truth for whether a Care result may show positive
/// motion or overlays. Server `effective` and stable refusal codes agree here.
abstract final class CarePresentationResult {
  static bool accepted({
    required bool effective,
    String? reactionCode,
    String? repeatStage,
  }) =>
      effective &&
      !refusalCodes.contains(reactionCode?.trim().toUpperCase()) &&
      repeatStage?.trim().toUpperCase() != 'SATURATED';

  static const refusalCodes = <String>{
    'SATURATED',
    'ALREADY_SATISFIED',
    'TIRED',
    'SLEEPY',
    'SENSITIVE',
    'REFUSED',
  };
}
