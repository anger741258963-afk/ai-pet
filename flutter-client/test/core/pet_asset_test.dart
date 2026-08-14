import 'dart:convert';
import 'dart:ui' as ui;

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/pet/animation/dog/dog_asset_registry_v2.dart';
import 'package:virtual_ai_pet/pet/animation/cat/cat_asset_registry_v2.dart';
import 'package:virtual_ai_pet/pet/config/cat_visual_config.dart';
import 'package:virtual_ai_pet/pet/config/dog_asset_registry.dart';
import 'package:virtual_ai_pet/pet/config/dog_visual_config.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test(
    'dog v2 formal previews and Flutter runtime layers are bundled',
    () async {
      expect(
        DogVisualConfig.instance.referenceAsset,
        DogAssetRegistry.reference,
      );
      expect(
        DogVisualConfig.instance.thumbnailAsset,
        DogAssetRegistry.thumbnail,
      );
      expect(DogVisualConfig.instance.alignedLayerCanvas, isFalse);
      expect(DogAssetRegistry.layers, hasLength(22));

      final bundled = <String>{
        DogAssetRegistry.reference,
        ...DogAssetRegistry.expressionAssets,
        ...DogAssetRegistryV2.runtimeAssets,
      };
      for (final path in bundled) {
        final data = await rootBundle.load(path);
        expect(data.lengthInBytes, greaterThan(0), reason: path);
      }

      final manifest =
          jsonDecode(await rootBundle.loadString(DogAssetRegistryV2.manifest))
              as Map<String, dynamic>;
      expect(manifest['character'], 'DOG_V2');
      expect(manifest['status'], 'candidate_for_flutter_layered_renderer');
      expect(
        manifest['identityLock'],
        contains('one upright ear + one folded ear'),
      );
    },
  );

  test(
    'dog v2 reference contains real transparent and visible pixels',
    () async {
      final data = await rootBundle.load(DogAssetRegistry.reference);
      final codec = await ui.instantiateImageCodec(
        data.buffer.asUint8List(data.offsetInBytes, data.lengthInBytes),
      );
      final frame = await codec.getNextFrame();
      final pixels = await frame.image.toByteData(
        format: ui.ImageByteFormat.rawRgba,
      );
      expect(pixels, isNotNull);

      var hasTransparentPixel = false;
      var hasVisiblePixel = false;
      for (var offset = 3; offset < pixels!.lengthInBytes; offset += 4) {
        final alpha = pixels.getUint8(offset);
        hasTransparentPixel |= alpha == 0;
        hasVisiblePixel |= alpha > 0;
        if (hasTransparentPixel && hasVisiblePixel) break;
      }
      expect(hasTransparentPixel, isTrue);
      expect(hasVisiblePixel, isTrue);
      frame.image.dispose();
      codec.dispose();
    },
  );

  test(
    'cat v2 formal previews and Flutter runtime layers are bundled',
    () async {
      expect(CatVisualConfig.instance.alignedLayerCanvas, isFalse);
      expect(CatVisualConfig.instance.hasSadMouth, isFalse);
      expect(CatVisualConfig.instance.independentPawsEnabled, isFalse);
      expect(
        CatVisualConfig.instance.referenceAsset,
        CatAssetRegistryV2.reference,
      );
      for (final path in CatAssetRegistryV2.runtimeAssets) {
        final data = await rootBundle.load(path);
        expect(data.lengthInBytes, greaterThan(0), reason: path);
      }
      final manifest =
          jsonDecode(await rootBundle.loadString(CatAssetRegistryV2.manifest))
              as Map<String, dynamic>;
      expect(manifest['character'], 'CAT_V2');
    },
  );
}
