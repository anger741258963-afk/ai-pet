import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/core/storage/app_storage.dart';
import 'package:virtual_ai_pet/features/auth/auth_state.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

void main() {
  test('token and user session persist and can be cleared', () async {
    final tokenStore = MemoryTokenStorage();
    final preferences = MemoryPreferences();
    final auth = AuthState(tokenStorage: tokenStore, preferences: preferences);
    await auth.setAuthenticated(
      const UserView(
        userNo: 'USR_1',
        nickname: '旅人',
        locale: 'zh-CN',
        timezone: 'Asia/Shanghai',
        newUser: false,
        accessToken: 'secret-token',
      ),
    );
    await auth.setPet('PET_1');

    final restored = AuthState(
      tokenStorage: tokenStore,
      preferences: preferences,
    );
    await restored.initialize();
    expect(restored.token, 'secret-token');
    expect(restored.userNo, 'USR_1');
    expect(restored.petNo, 'PET_1');

    await restored.clearAuthentication();
    expect(await tokenStore.read(), isNull);
    expect(restored.isAuthenticated, isFalse);
    expect(restored.petNo, isNull);
  });
}
