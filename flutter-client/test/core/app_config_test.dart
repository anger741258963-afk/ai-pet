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
}
