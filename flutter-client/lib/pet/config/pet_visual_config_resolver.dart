import 'cat_visual_config.dart';
import 'dog_visual_config.dart';
import '../../models/pet_type.dart';
import 'pet_visual_config.dart';

class PetVisualConfigResolver {
  const PetVisualConfigResolver._();

  static PetVisualConfig fromType(PetType petType) => switch (petType) {
    PetType.dog => DogVisualConfig.instance,
    PetType.cat => CatVisualConfig.instance,
  };
}
