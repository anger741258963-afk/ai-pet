import 'package:flutter/foundation.dart';

import '../../core/api/pet_gateway.dart';
import '../../models/api_models.dart';

class ProfileOverviewState extends ChangeNotifier {
  ProfileOverviewState(this._gateway);

  final PetGateway _gateway;
  ProfileOverviewView? overview;
  bool loading = false;
  String? error;
  int _request = 0;

  Future<void> load(String petNo) async {
    final request = ++_request;
    loading = true;
    error = null;
    notifyListeners();
    try {
      final value = await _gateway.profileOverview(petNo);
      if (request != _request) return;
      overview = value;
    } catch (_) {
      if (request != _request) return;
      error = '资料暂时没有加载成功';
    } finally {
      if (request == _request) {
        loading = false;
        notifyListeners();
      }
    }
  }

  void reset() {
    _request++;
    overview = null;
    loading = false;
    error = null;
    notifyListeners();
  }
}
