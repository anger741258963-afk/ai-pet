import 'dart:ui';

import '../../models/pet_type.dart';
import 'dog_asset_registry.dart';
import 'pet_visual_config.dart';

class DogVisualConfig extends PetVisualConfig {
  const DogVisualConfig._()
    : super(
        petType: PetType.dog,
        referenceAsset: DogAssetRegistry.reference,
        thumbnailAsset: DogAssetRegistry.thumbnail,
        layers: DogAssetRegistry.layers,
        // DOG V2 layers are cropped local assets. These pivots are retained as
        // normalized rig metadata but are not used to guess canvas placement.
        headPivot: const Offset(.5, .78),
        leftEarPivot: const Offset(.52, .92),
        rightEarPivot: const Offset(.48, .9),
        tailPivot: const Offset(.18, .78),
        leftPawPivot: const Offset(.5, .12),
        rightPawPivot: const Offset(.5, .12),
        independentPawsEnabled: false,
        alignedLayerCanvas: false,
      );

  static const instance = DogVisualConfig._();
}
