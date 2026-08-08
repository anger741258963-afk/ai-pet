import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/pet/config/cat_visual_config.dart';
import 'package:virtual_ai_pet/pet/config/dog_visual_config.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('dog native layer assets are bundled', () async {
    for (final path in DogVisualConfig.instance.assetPaths) {
      final data = await rootBundle.load(path);
      expect(data.lengthInBytes, greaterThan(0), reason: path);
    }
  });

  test('cat native layer assets are bundled without a sad mouth', () async {
    expect(CatVisualConfig.instance.hasSadMouth, isFalse);
    expect(CatVisualConfig.instance.independentPawsEnabled, isFalse);
    for (final path in CatVisualConfig.instance.assetPaths) {
      final data = await rootBundle.load(path);
      expect(data.lengthInBytes, greaterThan(0), reason: path);
    }
  });
}
