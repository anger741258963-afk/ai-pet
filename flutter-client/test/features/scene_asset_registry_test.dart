import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/home/scene_asset_registry.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('all twelve server scene combinations resolve local webp assets', () {
    for (final family in SceneFamily.values) {
      for (final period in SceneTimePeriod.values) {
        final spec = SceneAssetRegistry.resolve(
          family: family,
          timePeriod: period,
        );
        expect(spec.assetPath, endsWith('.webp'));
        expect(spec.assetPath, contains('assets/backgrounds/scenes/'));
        expect(spec.petWidthFactor, greaterThan(0));
        expect(spec.petVisualScale, greaterThan(0));
        expect(spec.dogVisibleHeightFactor, inInclusiveRange(.43, .57));
      }
    }
  });

  test('all twelve registered WebP resources are bundled', () async {
    for (final family in SceneFamily.values) {
      for (final period in SceneTimePeriod.values) {
        final spec = SceneAssetRegistry.resolve(
          family: family,
          timePeriod: period,
        );
        final bytes = await rootBundle.load(spec.assetPath);
        expect(bytes.lengthInBytes, greaterThan(0));
      }
    }
  });

  test('unknown protocol values use stable lake-house day fallback', () {
    expect(SceneAssetRegistry.family('FUTURE_SCENE'), SceneFamily.lakeHouse);
    expect(SceneAssetRegistry.timePeriod('DAWNISH'), SceneTimePeriod.day);
  });

  test('unknown protocol version has a stable lake-house day fallback', () {
    final spec = SceneAssetRegistry.resolveProtocol(
      family: 'MIST_FOREST',
      timePeriod: 'NIGHT',
      version: 2,
    );
    expect(spec.assetPath, endsWith('lake_house_day.webp'));
  });

  test('sleep and forest retain independent visual anchors', () {
    final forest = SceneAssetRegistry.resolve(
      family: SceneFamily.mistForest,
      timePeriod: SceneTimePeriod.night,
    );
    final sleep = SceneAssetRegistry.resolve(
      family: SceneFamily.sleepCorner,
      timePeriod: SceneTimePeriod.night,
    );
    expect(forest.petAnchor, isNot(sleep.petAnchor));
    expect(forest.speechBubbleAnchor, isNot(sleep.speechBubbleAnchor));
  });
}
