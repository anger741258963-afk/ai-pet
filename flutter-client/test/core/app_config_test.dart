import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/config/app_config.dart';

void main() {
  test('normalizes host-only, trailing and duplicated API prefixes', () {
    expect(
      AppConfig.normalizeApiBaseUrl('http://127.0.0.1:8080'),
      'http://127.0.0.1:8080/api',
    );
    expect(
      AppConfig.normalizeApiBaseUrl('http://127.0.0.1:8080/api/'),
      'http://127.0.0.1:8080/api',
    );
    expect(
      AppConfig.normalizeApiBaseUrl('http://127.0.0.1:8080/api/api'),
      'http://127.0.0.1:8080/api',
    );
  });

  test('accepts local HTTP configuration', () {
    const config = AppConfig(
      environment: 'local',
      apiBaseUrl: 'http://127.0.0.1:8080/api',
    );

    expect(config.validateForStartup, returnsNormally);
  });

  test('production requires a non-loopback HTTPS API URL', () {
    const valid = AppConfig(
      environment: 'production',
      apiBaseUrl: 'https://api.virtualaipet.example/api',
    );
    const insecure = AppConfig(
      environment: 'production',
      apiBaseUrl: 'http://api.virtualaipet.example/api',
    );
    const loopback = AppConfig(
      environment: 'production',
      apiBaseUrl: 'https://127.0.0.1:8080/api',
    );

    expect(valid.validateForStartup, returnsNormally);
    expect(insecure.validateForStartup, throwsStateError);
    expect(loopback.validateForStartup, throwsStateError);
  });

  test('rejects unsupported environments and malformed URLs', () {
    const unsupported = AppConfig(
      environment: 'prod',
      apiBaseUrl: 'https://api.virtualaipet.example/api',
    );
    const malformed = AppConfig(
      environment: 'production',
      apiBaseUrl: 'not-a-url',
    );

    expect(unsupported.validateForStartup, throwsStateError);
    expect(malformed.validateForStartup, throwsStateError);
  });
}
