import 'dart:ui';

import '../../models/pet_type.dart';

enum PetLayerKind {
  tail,
  body,
  backLeftPaw,
  backRightPaw,
  leftPaw,
  rightPaw,
  bandana,
  leftEar,
  rightEar,
  head,
  leftEye,
  rightEye,
  leftPupil,
  rightPupil,
  leftBrow,
  rightBrow,
  neutralMouth,
  happyMouth,
  openMouth,
  sadMouth,
  leftEyelid,
  rightEyelid,
}

abstract class PetVisualConfig {
  const PetVisualConfig({
    required this.petType,
    required this.referenceAsset,
    required this.layers,
    required this.headPivot,
    required this.leftEarPivot,
    required this.rightEarPivot,
    required this.tailPivot,
    required this.leftPawPivot,
    required this.rightPawPivot,
    required this.independentPawsEnabled,
    this.thumbnailAsset,
    this.alignedLayerCanvas = true,
  });

  final PetType petType;
  final String referenceAsset;
  final String? thumbnailAsset;
  final Map<PetLayerKind, String> layers;
  final Offset headPivot;
  final Offset leftEarPivot;
  final Offset rightEarPivot;
  final Offset tailPivot;
  final Offset leftPawPivot;
  final Offset rightPawPivot;
  final bool independentPawsEnabled;
  final bool alignedLayerCanvas;

  bool get hasSadMouth => layers.containsKey(PetLayerKind.sadMouth);
  bool get hasBrows => layers.containsKey(PetLayerKind.leftBrow);
  bool get hasIndependentPaws =>
      independentPawsEnabled && layers.containsKey(PetLayerKind.leftPaw);
  List<String> get assetPaths => {
    referenceAsset,
    ?thumbnailAsset,
    ...layers.values,
  }.toList(growable: false);

  List<String> get renderAssetPaths => alignedLayerCanvas
      ? layers.values.toList(growable: false)
      : [referenceAsset];

  String asset(PetLayerKind layer) => layers[layer]!;
  String? optionalAsset(PetLayerKind layer) => layers[layer];
}
