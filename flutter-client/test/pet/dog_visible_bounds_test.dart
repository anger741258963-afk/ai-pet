import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/home/scene_asset_registry.dart';
import 'package:virtual_ai_pet/pet/animation/dog/dog_visible_bounds.dart';

void main() {
  test(
    'audited DOG V2 alpha bounds preserve the locked reference geometry',
    () {
      expect(DogVisibleBounds.content.left, closeTo(284 / 1024, 1e-9));
      expect(DogVisibleBounds.content.top, closeTo(175 / 1024, 1e-9));
      expect(DogVisibleBounds.content.right, closeTo(767 / 1024, 1e-9));
      expect(DogVisibleBounds.content.bottom, closeTo(875 / 1024, 1e-9));
      expect(DogVisibleBounds.baseline, closeTo(875 / 1024, 1e-9));
    },
  );

  test('adoption normalization keeps DOG and CAT visible heights matched', () {
    final dogVisibleHeight =
        DogVisibleBounds.visibleHeight * DogVisibleBounds.adoptionScale;
    final catVisibleHeight =
        DogVisibleBounds.adoptionComparisonCatVisibleHeight;
    final mismatch =
        (dogVisibleHeight - catVisibleHeight).abs() / catVisibleHeight;

    expect(mismatch, lessThanOrEqualTo(.08));
  });

  test('all commercial scenes use family-specific visible-height targets', () {
    for (final period in SceneTimePeriod.values) {
      final lake = SceneAssetRegistry.resolve(
        family: SceneFamily.lakeHouse,
        timePeriod: period,
      );
      final forest = SceneAssetRegistry.resolve(
        family: SceneFamily.mistForest,
        timePeriod: period,
      );
      final sleep = SceneAssetRegistry.resolve(
        family: SceneFamily.sleepCorner,
        timePeriod: period,
      );

      expect(lake.dogVisibleHeightFactor, inInclusiveRange(.50, .56));
      expect(forest.dogVisibleHeightFactor, inInclusiveRange(.48, .57));
      expect(sleep.dogVisibleHeightFactor, inInclusiveRange(.43, .51));
      expect(
        DogVisibleBounds.canvasExtentForVisibleHeight(
          lake.dogVisibleHeightFactor,
        ),
        greaterThan(lake.dogVisibleHeightFactor),
      );
    }
  });
}
