import 'package:flutter/material.dart';

/// Client-only resource and visual placement for the server scene protocol.
enum SceneFamily { lakeHouse, mistForest, sleepCorner }

enum SceneTimePeriod { morning, day, sunset, night }

class SceneSpec {
  const SceneSpec({
    required this.assetPath,
    required this.petAnchor,
    required this.petWidthFactor,
    required this.dogVisibleHeightFactor,
    required this.catVisibleHeightFactor,
    required this.speechBubbleAnchor,
    required this.statusAnchor,
    this.backgroundAlignment = Alignment.center,
    this.petVisualScale = 1,
    this.petVisualOffset = Offset.zero,
  });

  final String assetPath;
  final Alignment backgroundAlignment;
  final Alignment petAnchor;
  final double petWidthFactor;

  /// Visible pet height as a fraction of the 3:2 scene stage height. Bounds
  /// are species-specific because both V2 references retain transparent edges.
  final double dogVisibleHeightFactor;
  final double catVisibleHeightFactor;
  final Alignment speechBubbleAnchor;
  final Alignment statusAnchor;

  /// Audited correction for the fixed Catbot artboard's transparent bounds.
  final double petVisualScale;
  final Offset petVisualOffset;
}

abstract final class SceneAssetRegistry {
  /// Maps the server protocol only. Location codes must never reach this layer.
  static SceneFamily family(String? value) => switch (value) {
    'MIST_FOREST' => SceneFamily.mistForest,
    'SLEEP_CORNER' => SceneFamily.sleepCorner,
    _ => SceneFamily.lakeHouse,
  };

  static SceneTimePeriod timePeriod(String? value) => switch (value) {
    'MORNING' => SceneTimePeriod.morning,
    'SUNSET' => SceneTimePeriod.sunset,
    'NIGHT' => SceneTimePeriod.night,
    _ => SceneTimePeriod.day,
  };

  static SceneSpec resolve({
    required SceneFamily family,
    required SceneTimePeriod timePeriod,
  }) {
    return _specs[(family, timePeriod)] ??
        _specs[(SceneFamily.lakeHouse, SceneTimePeriod.day)]!;
  }

  /// Decodes the complete server-owned scene protocol. New protocol versions
  /// deliberately render a stable local fallback until the client supports
  /// them, instead of guessing a different world fact or crashing.
  static SceneSpec resolveProtocol({
    String? family,
    String? timePeriod,
    int? version,
  }) {
    if (version != 1) {
      return resolve(
        family: SceneFamily.lakeHouse,
        timePeriod: SceneTimePeriod.day,
      );
    }
    return resolve(
      family: SceneAssetRegistry.family(family),
      timePeriod: SceneAssetRegistry.timePeriod(timePeriod),
    );
  }

  /// Uses one stable resized-cache key for the rendered scene width. Source
  /// files remain 1536 px wide; callers never request a larger decode.
  static ImageProvider<Object> imageProvider(
    SceneSpec spec, {
    required int cacheWidth,
  }) =>
      ResizeImage(AssetImage(spec.assetPath), width: cacheWidth.clamp(1, 1536));

  static final Map<(SceneFamily, SceneTimePeriod), SceneSpec> _specs = {
    (SceneFamily.lakeHouse, SceneTimePeriod.morning): _scene(
      'lake_house_morning',
      const Alignment(-.02, .18),
      const Alignment(.98, -.90),
      dogVisibleHeightFactor: .56,
      catVisibleHeightFactor: .55,
      petVisualOffset: const Offset(0, .01),
    ),
    (SceneFamily.lakeHouse, SceneTimePeriod.day): _scene(
      'lake_house_day',
      const Alignment(.00, .20),
      const Alignment(.98, -.90),
      dogVisibleHeightFactor: .56,
      catVisibleHeightFactor: .55,
      petVisualOffset: const Offset(0, .01),
    ),
    (SceneFamily.lakeHouse, SceneTimePeriod.sunset): _scene(
      'lake_house_sunset',
      const Alignment(.04, .21),
      const Alignment(.98, -.90),
      dogVisibleHeightFactor: .55,
      catVisibleHeightFactor: .54,
      petVisualOffset: const Offset(0, .01),
    ),
    (SceneFamily.lakeHouse, SceneTimePeriod.night): _scene(
      'lake_house_night',
      const Alignment(.02, .21),
      const Alignment(.98, -.90),
      dogVisibleHeightFactor: .55,
      catVisibleHeightFactor: .54,
      petVisualOffset: const Offset(0, .01),
    ),
    (SceneFamily.mistForest, SceneTimePeriod.morning): _scene(
      'mist_forest_morning',
      const Alignment(-.08, .22),
      const Alignment(.98, -.90),
      dogVisibleHeightFactor: .56,
      catVisibleHeightFactor: .54,
      petWidthFactor: .516,
      petVisualScale: .98,
      petVisualOffset: const Offset(0, .015),
    ),
    (SceneFamily.mistForest, SceneTimePeriod.day): _scene(
      'mist_forest_day',
      const Alignment(-.06, .23),
      const Alignment(.98, -.90),
      dogVisibleHeightFactor: .56,
      catVisibleHeightFactor: .54,
      petWidthFactor: .516,
      petVisualScale: .98,
      petVisualOffset: const Offset(0, .015),
    ),
    (SceneFamily.mistForest, SceneTimePeriod.sunset): _scene(
      'mist_forest_sunset',
      const Alignment(-.04, .24),
      const Alignment(.98, -.90),
      dogVisibleHeightFactor: .57,
      catVisibleHeightFactor: .55,
      petWidthFactor: .516,
      petVisualScale: .98,
      petVisualOffset: const Offset(0, .015),
    ),
    (SceneFamily.mistForest, SceneTimePeriod.night): _scene(
      'mist_forest_night',
      const Alignment(-.05, .24),
      const Alignment(.98, -.90),
      dogVisibleHeightFactor: .56,
      catVisibleHeightFactor: .54,
      petWidthFactor: .516,
      petVisualScale: .98,
      petVisualOffset: const Offset(0, .015),
    ),
    (SceneFamily.sleepCorner, SceneTimePeriod.morning): _scene(
      'sleep_corner_morning',
      const Alignment(.08, .30),
      const Alignment(-.90, -.82),
      dogVisibleHeightFactor: .50,
      catVisibleHeightFactor: .48,
      petWidthFactor: .451,
      petVisualScale: .94,
      petVisualOffset: const Offset(0, .04),
    ),
    (SceneFamily.sleepCorner, SceneTimePeriod.day): _scene(
      'sleep_corner_day',
      const Alignment(.08, .30),
      const Alignment(-.90, -.82),
      dogVisibleHeightFactor: .50,
      catVisibleHeightFactor: .48,
      petWidthFactor: .451,
      petVisualScale: .94,
      petVisualOffset: const Offset(0, .04),
    ),
    (SceneFamily.sleepCorner, SceneTimePeriod.sunset): _scene(
      'sleep_corner_sunset',
      const Alignment(.08, .30),
      const Alignment(-.90, -.82),
      dogVisibleHeightFactor: .50,
      catVisibleHeightFactor: .48,
      petWidthFactor: .451,
      petVisualScale: .94,
      petVisualOffset: const Offset(0, .04),
    ),
    (SceneFamily.sleepCorner, SceneTimePeriod.night): _scene(
      'sleep_corner_night',
      const Alignment(.08, .31),
      const Alignment(-.90, -.82),
      dogVisibleHeightFactor: .51,
      catVisibleHeightFactor: .49,
      petWidthFactor: .451,
      petVisualScale: .94,
      petVisualOffset: const Offset(0, .04),
    ),
  };

  static SceneSpec _scene(
    String name,
    Alignment pet,
    Alignment speech, {
    double petWidthFactor = .548,
    double dogVisibleHeightFactor = .54,
    double catVisibleHeightFactor = .53,
    double petVisualScale = 1,
    Offset petVisualOffset = Offset.zero,
  }) => SceneSpec(
    assetPath: 'assets/backgrounds/scenes/$name.webp',
    petAnchor: pet,
    petWidthFactor: petWidthFactor,
    dogVisibleHeightFactor: dogVisibleHeightFactor,
    catVisibleHeightFactor: catVisibleHeightFactor,
    speechBubbleAnchor: speech,
    statusAnchor: const Alignment(0, .96),
    petVisualScale: petVisualScale,
    petVisualOffset: petVisualOffset,
  );

  static SceneTimePeriod next(SceneTimePeriod value) => switch (value) {
    SceneTimePeriod.morning => SceneTimePeriod.day,
    SceneTimePeriod.day => SceneTimePeriod.sunset,
    SceneTimePeriod.sunset || SceneTimePeriod.night => SceneTimePeriod.night,
  };
}
