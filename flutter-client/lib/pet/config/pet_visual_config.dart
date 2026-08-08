import 'dart:ui';

import '../../models/pet_type.dart';

enum PetLayerKind {
  tail,
  body,
  leftPaw,
  rightPaw,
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
    required this.layers,
    required this.headPivot,
    required this.leftEarPivot,
    required this.rightEarPivot,
    required this.tailPivot,
    required this.leftPawPivot,
    required this.rightPawPivot,
    required this.independentPawsEnabled,
  });

  final PetType petType;
  final Map<PetLayerKind, String> layers;
  final Offset headPivot;
  final Offset leftEarPivot;
  final Offset rightEarPivot;
  final Offset tailPivot;
  final Offset leftPawPivot;
  final Offset rightPawPivot;
  final bool independentPawsEnabled;

  bool get hasSadMouth => layers.containsKey(PetLayerKind.sadMouth);
  bool get hasBrows => layers.containsKey(PetLayerKind.leftBrow);
  bool get hasIndependentPaws =>
      independentPawsEnabled && layers.containsKey(PetLayerKind.leftPaw);
  List<String> get assetPaths => layers.values.toList(growable: false);

  String asset(PetLayerKind layer) => layers[layer]!;
  String? optionalAsset(PetLayerKind layer) => layers[layer];
}
