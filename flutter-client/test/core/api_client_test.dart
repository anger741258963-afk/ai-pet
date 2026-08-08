import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/config/app_config.dart';
import 'package:virtual_ai_pet/core/api/api_client.dart';
import 'package:virtual_ai_pet/core/api/api_failure.dart';
import 'package:virtual_ai_pet/core/storage/app_storage.dart';
import 'package:virtual_ai_pet/features/auth/auth_state.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

void main() {
  late AuthState auth;

  setUp(() async {
    auth = AuthState(
      tokenStorage: MemoryTokenStorage(),
      preferences: MemoryPreferences(),
    );
    await auth.setAuthenticated(
      const UserView(
        userNo: 'USR_1',
        nickname: '旅人',
        locale: 'zh-CN',
        timezone: 'Asia/Shanghai',
        newUser: false,
        accessToken: 'bearer-value',
      ),
    );
  });

  test('authenticated requests include Authorization header', () async {
    late RequestOptions captured;
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost/api'));
    dio.httpClientAdapter = _Adapter((options) {
      captured = options;
      return ResponseBody.fromString(
        '{}',
        200,
        headers: {
          Headers.contentTypeHeader: ['application/json'],
        },
      );
    });
    final client = ApiClient(
      const AppConfig(environment: 'test', apiBaseUrl: 'http://localhost/api'),
      auth,
      dio: dio,
    );

    await client.get('/health');
    expect(captured.headers['Authorization'], 'Bearer bearer-value');
    expect(captured.uri.toString(), 'http://localhost/api/health');
  });

  test('401 response clears authentication', () async {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost/api'));
    dio.httpClientAdapter = _Adapter(
      (_) => ResponseBody.fromString(
        '{"status":401,"message":"expired"}',
        401,
        headers: {
          Headers.contentTypeHeader: ['application/json'],
        },
      ),
    );
    final client = ApiClient(
      const AppConfig(environment: 'test', apiBaseUrl: 'http://localhost/api'),
      auth,
      dio: dio,
    );

    await expectLater(client.get('/pets/PET_1'), throwsException);
    await Future<void>.delayed(Duration.zero);
    expect(auth.isAuthenticated, isFalse);
    expect(auth.token, isNull);
  });

  test('business retryable flag is preserved on API failures', () async {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost/api'));
    dio.httpClientAdapter = _Adapter(
      (_) => ResponseBody.fromString(
        '{"status":503,"code":"CHAT_PROVIDER_UNAVAILABLE",'
        '"message":"temporary","retryable":true}',
        503,
        headers: {
          Headers.contentTypeHeader: ['application/json'],
        },
      ),
    );
    final client = ApiClient(
      const AppConfig(environment: 'test', apiBaseUrl: 'http://localhost/api'),
      auth,
      dio: dio,
    );

    try {
      await client.post('/pets/PET_1/replies');
      fail('Expected ApiFailure');
    } on ApiFailure catch (failure) {
      expect(failure.code, 'CHAT_PROVIDER_UNAVAILABLE');
      expect(failure.retryable, isTrue);
    }
  });
}

class _Adapter implements HttpClientAdapter {
  _Adapter(this.response);
  final ResponseBody Function(RequestOptions options) response;

  @override
  void close({bool force = false}) {}

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async => response(options);
}
