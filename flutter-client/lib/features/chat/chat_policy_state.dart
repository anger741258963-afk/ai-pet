import 'package:flutter/foundation.dart';

import '../../core/api/pet_gateway.dart';
import '../../models/api_models.dart';

class ChatPolicyState extends ChangeNotifier {
  ChatPolicyState(this.gateway);

  final PetGateway gateway;
  ChatPolicyView? policy;
  bool loading = false;
  String? error;
  int _requestVersion = 0;

  int? get maxMessageCodePoints => policy?.maxMessageCodePoints;
  int? get dailyRemaining => policy?.dailyRemaining;
  bool get canSend => policy?.canSend == true;

  Future<bool> refresh(String petNo) async {
    final version = ++_requestVersion;
    loading = true;
    error = null;
    notifyListeners();
    try {
      final value = await gateway.chatPolicy(petNo);
      if (version != _requestVersion) return false;
      policy = value;
      return true;
    } catch (failure) {
      if (version != _requestVersion) return false;
      error = failure.toString();
      return false;
    } finally {
      if (version == _requestVersion) {
        loading = false;
        notifyListeners();
      }
    }
  }

  Future<bool> ensure(String petNo) async =>
      policy != null ? true : refresh(petNo);

  void use(ChatPolicyView value) {
    _requestVersion++;
    policy = value;
    loading = false;
    error = null;
    notifyListeners();
  }

  void reset() {
    _requestVersion++;
    policy = null;
    loading = false;
    error = null;
    notifyListeners();
  }
}
