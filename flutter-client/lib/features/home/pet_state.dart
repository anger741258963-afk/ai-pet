import 'package:flutter/foundation.dart';

import '../../core/api/pet_gateway.dart';
import '../../models/api_models.dart';
import '../../models/pet_type.dart';

class PetState extends ChangeNotifier {
  PetState(this.gateway);
  final PetGateway gateway;

  PetView? pet;
  bool loading = false;
  String? error;
  int _requestVersion = 0;

  Future<bool> load(String petNo) async {
    final version = ++_requestVersion;
    loading = true;
    error = null;
    notifyListeners();
    try {
      final value = await gateway.pet(petNo);
      if (version != _requestVersion) return false;
      pet = value;
      loading = false;
      notifyListeners();
      return true;
    } catch (failure) {
      if (version != _requestVersion) return false;
      error = failure.toString();
      loading = false;
      notifyListeners();
      rethrow;
    }
  }

  Future<PetView> adopt({
    required String userNo,
    required PetType petType,
    required String name,
    String? personality,
  }) async {
    if (loading) throw StateError('领养请求正在进行');
    loading = true;
    error = null;
    notifyListeners();
    try {
      final value = await gateway.adopt(
        userNo: userNo,
        petType: petType,
        name: name,
        personality: personality,
      );
      pet = value;
      return value;
    } catch (failure) {
      error = failure.toString();
      rethrow;
    } finally {
      loading = false;
      notifyListeners();
    }
  }

  Future<bool> rename(String petNo, String rawName) async {
    final name = rawName.trim();
    if (loading || name.isEmpty || name.length > 16) return false;
    loading = true;
    error = null;
    notifyListeners();
    try {
      pet = await gateway.renamePet(petNo, name);
      return true;
    } catch (failure) {
      error = failure.toString();
      return false;
    } finally {
      loading = false;
      notifyListeners();
    }
  }

  void reset() {
    _requestVersion++;
    pet = null;
    loading = false;
    error = null;
    notifyListeners();
  }
}
