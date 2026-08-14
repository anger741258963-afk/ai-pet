import 'dart:ui';

import 'pet_visual_config.dart';
import '../../models/pet_type.dart';

class CatVisualConfig extends PetVisualConfig {
  const CatVisualConfig._()
    : super(
        petType: PetType.cat,
        referenceAsset: 'assets/pets/cat_v2/reference_full_character.png',
        thumbnailAsset: 'assets/pets/cat_v2/expression_neutral.png',
        layers: const {},
        headPivot: const Offset(.5, .43),
        leftEarPivot: const Offset(.335, .29),
        rightEarPivot: const Offset(.665, .29),
        tailPivot: const Offset(.69, .72),
        leftPawPivot: const Offset(.405, .82),
        rightPawPivot: const Offset(.595, .82),
        independentPawsEnabled: false,
        alignedLayerCanvas: false,
      );

  static const instance = CatVisualConfig._();
}
