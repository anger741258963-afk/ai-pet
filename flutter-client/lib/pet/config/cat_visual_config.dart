import 'dart:ui';

import 'pet_visual_config.dart';
import '../../models/pet_type.dart';

class CatVisualConfig extends PetVisualConfig {
  const CatVisualConfig._()
    : super(
        petType: PetType.cat,
        layers: const {
          PetLayerKind.tail: 'assets/pets/cat/tail.png',
          PetLayerKind.body: 'assets/pets/cat/body_base.png',
          PetLayerKind.leftPaw: 'assets/pets/cat/paw_front_left.png',
          PetLayerKind.rightPaw: 'assets/pets/cat/paw_front_right.png',
          PetLayerKind.leftEar: 'assets/pets/cat/ear_left.png',
          PetLayerKind.rightEar: 'assets/pets/cat/ear_right.png',
          PetLayerKind.head: 'assets/pets/cat/head_base.png',
          PetLayerKind.leftEye: 'assets/pets/cat/eye_left.png',
          PetLayerKind.rightEye: 'assets/pets/cat/eye_right.png',
          PetLayerKind.leftPupil: 'assets/pets/cat/pupil_left.png',
          PetLayerKind.rightPupil: 'assets/pets/cat/pupil_right.png',
          PetLayerKind.leftBrow: 'assets/pets/cat/brow_left.png',
          PetLayerKind.rightBrow: 'assets/pets/cat/brow_right.png',
          PetLayerKind.neutralMouth: 'assets/pets/cat/mouth_neutral.png',
          PetLayerKind.happyMouth: 'assets/pets/cat/mouth_happy.png',
          PetLayerKind.openMouth: 'assets/pets/cat/mouth_open.png',
          PetLayerKind.leftEyelid: 'assets/pets/cat/eyelid_left.png',
          PetLayerKind.rightEyelid: 'assets/pets/cat/eyelid_right.png',
        },
        headPivot: const Offset(.5, .43),
        leftEarPivot: const Offset(.335, .29),
        rightEarPivot: const Offset(.665, .29),
        tailPivot: const Offset(.69, .72),
        leftPawPivot: const Offset(.405, .82),
        rightPawPivot: const Offset(.595, .82),
        independentPawsEnabled: false,
      );

  static const instance = CatVisualConfig._();
}
