import 'dart:ui';

import 'pet_visual_config.dart';
import '../../models/pet_type.dart';

class DogVisualConfig extends PetVisualConfig {
  const DogVisualConfig._()
    : super(
        petType: PetType.dog,
        layers: const {
          PetLayerKind.tail: 'assets/pets/dog/tail.png',
          PetLayerKind.body: 'assets/pets/dog/body.png',
          PetLayerKind.leftPaw: 'assets/pets/dog/paw_front_left.png',
          PetLayerKind.rightPaw: 'assets/pets/dog/paw_front_right.png',
          PetLayerKind.leftEar: 'assets/pets/dog/ear_left.png',
          PetLayerKind.rightEar: 'assets/pets/dog/ear_right.png',
          PetLayerKind.head: 'assets/pets/dog/head.png',
          PetLayerKind.leftEye: 'assets/pets/dog/eye_left.png',
          PetLayerKind.rightEye: 'assets/pets/dog/eye_right.png',
          PetLayerKind.leftPupil: 'assets/pets/dog/pupil_left.png',
          PetLayerKind.rightPupil: 'assets/pets/dog/pupil_right.png',
          PetLayerKind.neutralMouth: 'assets/pets/dog/mouth_neutral.png',
          PetLayerKind.happyMouth: 'assets/pets/dog/mouth_happy.png',
          PetLayerKind.openMouth: 'assets/pets/dog/mouth_open.png',
          PetLayerKind.sadMouth: 'assets/pets/dog/mouth_sad.png',
          PetLayerKind.leftEyelid: 'assets/pets/dog/eyelid_left.png',
          PetLayerKind.rightEyelid: 'assets/pets/dog/eyelid_right.png',
        },
        headPivot: const Offset(.5, .35),
        leftEarPivot: const Offset(.32625, .2525),
        rightEarPivot: const Offset(.67375, .2525),
        tailPivot: const Offset(.6325, .7125),
        leftPawPivot: const Offset(.4, .55625),
        rightPawPivot: const Offset(.6, .55625),
        independentPawsEnabled: true,
      );

  static const instance = DogVisualConfig._();
}
