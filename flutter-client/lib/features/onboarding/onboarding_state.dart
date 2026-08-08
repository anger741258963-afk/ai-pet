import 'package:flutter/foundation.dart';

import '../../core/storage/app_storage.dart';
import '../../models/pet_type.dart';

enum PetPersonalityChoice {
  clingy('CLINGY', '黏人', '喜欢靠近你', '更常主动表达想念和依恋'),
  independent('INDEPENDENT', '独立', '有自己的生活节奏', '喜欢探索，也珍惜安静陪伴'),
  gentle('GENTLE', '温柔', '细心感受你的情绪', '回应更柔和，也更愿意倾听');

  const PetPersonalityChoice(
    this.apiValue,
    this.label,
    this.description,
    this.behavior,
  );

  final String apiValue;
  final String label;
  final String description;
  final String behavior;
}

enum OnboardingStep { pet, profile, firstChat, firstMemory, complete }

class OnboardingState extends ChangeNotifier {
  OnboardingState(this.preferences);

  static const _stepKey = 'commercial_onboarding_step';
  static const _personalityKey = 'commercial_onboarding_personality';
  static const _petTypeKey = 'commercial_onboarding_pet_type';

  final AppPreferences preferences;
  String? _userScope;

  bool initialized = false;
  OnboardingStep step = OnboardingStep.pet;
  PetPersonalityChoice personality = PetPersonalityChoice.gentle;
  PetType? petType;

  bool get completed => step == OnboardingStep.complete;

  Future<void> initialize({required bool hasPet, String? userNo}) async {
    _userScope = userNo?.trim().isEmpty == false ? userNo!.trim() : null;
    final rawStep = await preferences.getString(_scoped(_stepKey));
    final rawPersonality = await preferences.getString(
      _scoped(_personalityKey),
    );
    final rawPetType = await preferences.getString(_scoped(_petTypeKey));
    if (hasPet) {
      step = OnboardingStep.complete;
      await preferences.setString(_scoped(_stepKey), step.name);
    } else {
      final restored = OnboardingStep.values.firstWhere(
        (value) => value.name == rawStep,
        orElse: () => OnboardingStep.pet,
      );
      step = restored == OnboardingStep.complete
          ? OnboardingStep.pet
          : restored;
      if (restored == OnboardingStep.complete) {
        await preferences.setString(_scoped(_stepKey), step.name);
      }
    }
    personality = PetPersonalityChoice.values.firstWhere(
      (value) => value.apiValue == rawPersonality,
      orElse: () => PetPersonalityChoice.gentle,
    );
    petType = rawPetType == null ? null : PetType.fromApiValue(rawPetType);
    initialized = true;
    notifyListeners();
  }

  Future<void> choosePersonality(PetPersonalityChoice value) async {
    personality = value;
    await preferences.setString(_scoped(_personalityKey), value.apiValue);
    notifyListeners();
  }

  Future<void> choosePetType(PetType value) async {
    petType = value;
    notifyListeners();
    await preferences.setString(_scoped(_petTypeKey), value.apiValue);
  }

  Future<void> moveTo(OnboardingStep value) async {
    step = value;
    await preferences.setString(_scoped(_stepKey), value.name);
    notifyListeners();
  }

  Future<void> reset() async {
    step = OnboardingStep.pet;
    personality = PetPersonalityChoice.gentle;
    petType = null;
    await preferences.remove(_scoped(_stepKey));
    await preferences.remove(_scoped(_personalityKey));
    await preferences.remove(_scoped(_petTypeKey));
    notifyListeners();
  }

  String _scoped(String base) =>
      _userScope == null ? base : '${base}_${_userScope!.toLowerCase()}';
}
