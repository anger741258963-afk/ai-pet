import 'package:flutter/foundation.dart';

import '../../core/storage/app_storage.dart';
import '../../models/api_models.dart';

class AuthState extends ChangeNotifier {
  AuthState({required this.tokenStorage, required this.preferences});

  static const _userNoKey = 'virtual_pet_user_no';
  static const _petNoKey = 'virtual_pet_pet_no';
  static const _deviceIdKey = 'virtual_pet_device_id';
  static const _mockAccountKey = 'virtual_pet_mock_account';
  static const _draftNameKey = 'virtual_pet_draft_name';
  static const _nicknameKey = 'virtual_pet_nickname';

  final TokenStorage tokenStorage;
  final AppPreferences preferences;

  bool initialized = false;
  String? token;
  String? userNo;
  String? petNo;
  String? mockAccount;
  String? nickname;

  bool get isAuthenticated =>
      token != null &&
      token!.isNotEmpty &&
      userNo != null &&
      userNo!.isNotEmpty;
  bool get hasPet => petNo != null && petNo!.isNotEmpty;

  Future<void> initialize() async {
    token = await tokenStorage.read();
    userNo = await preferences.getString(_userNoKey);
    petNo = await preferences.getString(_petNoKey);
    mockAccount = await preferences.getString(_mockAccountKey);
    nickname = await preferences.getString(_nicknameKey);
    if ((token?.isEmpty ?? true) || (userNo?.isEmpty ?? true)) {
      token = null;
      userNo = null;
      petNo = null;
      await tokenStorage.delete();
      await preferences.remove(_userNoKey);
      await preferences.remove(_petNoKey);
    }
    initialized = true;
    notifyListeners();
  }

  Future<String?> deviceId() => preferences.getString(_deviceIdKey);
  Future<void> saveDeviceId(String value) =>
      preferences.setString(_deviceIdKey, value);
  Future<String?> adoptionDraft() => preferences.getString(_draftNameKey);
  Future<void> saveAdoptionDraft(String value) =>
      preferences.setString(_draftNameKey, value);

  Future<void> setAuthenticated(UserView user, {String? account}) async {
    final accountChanged =
        account != null &&
        mockAccount != null &&
        account.toLowerCase() != mockAccount!.toLowerCase();
    if (accountChanged || (userNo != null && userNo != user.userNo)) {
      await clearPet();
    }
    token = user.accessToken;
    userNo = user.userNo;
    nickname = user.nickname;
    await tokenStorage.write(user.accessToken);
    await preferences.setString(_userNoKey, user.userNo);
    await preferences.setString(_nicknameKey, user.nickname);
    if (account != null) {
      mockAccount = account;
      await preferences.setString(_mockAccountKey, account);
    }
    notifyListeners();
  }

  Future<void> setPet(String value) async {
    petNo = value;
    await preferences.setString(_petNoKey, value);
    await preferences.remove(_draftNameKey);
    notifyListeners();
  }

  Future<void> clearPet() async {
    petNo = null;
    await preferences.remove(_petNoKey);
    notifyListeners();
  }

  Future<void> clearAuthentication() async {
    token = null;
    userNo = null;
    petNo = null;
    mockAccount = null;
    nickname = null;
    await tokenStorage.delete();
    await preferences.remove(_userNoKey);
    await preferences.remove(_petNoKey);
    await preferences.remove(_mockAccountKey);
    await preferences.remove(_draftNameKey);
    await preferences.remove(_nicknameKey);
    notifyListeners();
  }
}
