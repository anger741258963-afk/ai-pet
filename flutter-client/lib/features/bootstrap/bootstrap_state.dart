import 'package:flutter/foundation.dart';
import 'package:uuid/uuid.dart';

import '../../core/api/api_failure.dart';
import '../../core/api/pet_gateway.dart';
import '../auth/auth_state.dart';
import '../chat/chat_state.dart';
import '../chat/chat_policy_state.dart';
import '../diary/diary_state.dart';
import '../home/home_state.dart';
import '../home/pet_state.dart';
import '../onboarding/onboarding_state.dart';

class BootstrapState extends ChangeNotifier {
  BootstrapState({
    required this.gateway,
    required this.auth,
    required this.pet,
    required this.home,
    required this.chat,
    required this.chatPolicy,
    required this.diary,
    required this.onboarding,
    Uuid? uuid,
  }) : _uuid = uuid ?? const Uuid();

  final PetGateway gateway;
  final AuthState auth;
  final PetState pet;
  final HomeState home;
  final ChatState chat;
  final ChatPolicyState chatPolicy;
  final DiaryState diary;
  final OnboardingState onboarding;
  final Uuid _uuid;

  bool completed = false;
  bool loading = false;
  String? error;

  /// Starts a fresh bootstrap pass. No Future is cached: every retry performs
  /// the account, pet, home, chat-policy and diary requests again.
  Future<void> initialize({bool forceRefresh = false}) async {
    if (loading) return;
    if (forceRefresh) {
      completed = false;
      error = null;
    }
    loading = true;
    completed = false;
    error = null;
    notifyListeners();
    try {
      if (!auth.initialized) await auth.initialize();
      if (auth.isAuthenticated) {
        await _restoreServerPet();
      } else {
        await onboarding.initialize(hasPet: false, userNo: auth.userNo);
      }
      completed = true;
    } catch (failure) {
      error = failure.toString();
    } finally {
      loading = false;
      notifyListeners();
    }
  }

  Future<void> retry() => initialize(forceRefresh: true);

  Future<void> loginWithDevice() async {
    loading = true;
    completed = false;
    error = null;
    notifyListeners();
    try {
      var deviceId = await auth.deviceId();
      if (deviceId == null || deviceId.isEmpty) {
        deviceId = _uuid.v4().replaceAll('-', '');
        await auth.saveDeviceId(deviceId);
      }
      final user = await gateway.deviceLogin(
        deviceId: deviceId,
        nickname: auth.nickname ?? '',
      );
      await auth.setAuthenticated(user);
      await _restoreServerPet();
      completed = true;
    } catch (failure) {
      error = failure.toString();
      completed = false;
      rethrow;
    } finally {
      loading = false;
      notifyListeners();
    }
  }

  Future<void> loginWithMock({
    required String account,
    required String password,
    String? nickname,
    required bool register,
  }) async {
    loading = true;
    completed = false;
    error = null;
    notifyListeners();
    try {
      final user = await gateway.mockPasswordLogin(
        account: account,
        password: password,
        nickname: nickname,
        register: register,
      );
      await auth.setAuthenticated(user, account: account);
      await _restoreServerPet();
      completed = true;
    } catch (failure) {
      error = failure.toString();
      completed = false;
      rethrow;
    } finally {
      loading = false;
      notifyListeners();
    }
  }

  Future<void> afterAdoption(String petNo) async {
    await auth.setPet(petNo);
    await onboarding.moveTo(OnboardingStep.firstChat);
    await Future.wait([
      home.refresh(petNo),
      chat.load(petNo),
      chatPolicy.refresh(petNo),
      diary.load(petNo),
    ]);
  }

  Future<void> _hydratePet() async {
    final petNo = auth.petNo!;
    try {
      await pet.load(petNo);
    } on ApiFailure catch (failure) {
      if (failure.statusCode == 403 || failure.statusCode == 404) {
        await auth.clearPet();
        pet.reset();
        return;
      }
      rethrow;
    }
    await Future.wait([
      home.refresh(petNo),
      chat.load(petNo),
      chatPolicy.refresh(petNo),
      diary.load(petNo),
    ]);
  }

  Future<void> _restoreServerPet() async {
    final current = await gateway.currentAccountPet();
    final serverPetNo = current.hasPet ? current.petNo?.trim() : null;
    if (serverPetNo != null && serverPetNo.isNotEmpty) {
      await auth.setPet(serverPetNo);
    } else {
      await auth.clearPet();
      pet.reset();
      home.reset();
      chat.reset();
      chatPolicy.reset();
      diary.reset();
    }
    await onboarding.initialize(
      hasPet: serverPetNo != null && serverPetNo.isNotEmpty,
      userNo: auth.userNo,
    );
    if (auth.hasPet) await _hydratePet();
  }
}
