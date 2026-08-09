import 'package:flutter/foundation.dart';

class AppConfig {
  const AppConfig({
    required this.environment,
    required this.apiBaseUrl,
    this.appVersion = '1.0.0+1',
  });

  factory AppConfig.fromEnvironment() {
    const rawApiBaseUrl = String.fromEnvironment(
      'API_BASE_URL',
      defaultValue: 'http://127.0.0.1:8080/api',
    );
    return AppConfig(
      environment: const String.fromEnvironment(
        'APP_ENV',
        defaultValue: 'local',
      ),
      apiBaseUrl: normalizeApiBaseUrl(rawApiBaseUrl),
      appVersion: const String.fromEnvironment(
        'APP_VERSION',
        defaultValue: '1.0.0+1',
      ),
    );
  }

  final String environment;
  final String apiBaseUrl;
  final String appVersion;

  bool get isDevelopment =>
      environment == 'local' || environment == 'dev' || environment == 'test';

  void validateForStartup() {
    const supportedEnvironments = {'local', 'dev', 'test', 'production'};
    if (!supportedEnvironments.contains(environment)) {
      throw StateError('Unsupported APP_ENV: $environment');
    }

    final uri = Uri.tryParse(apiBaseUrl);
    if (uri == null || !uri.hasScheme || uri.host.isEmpty) {
      throw StateError('API_BASE_URL must be an absolute URL.');
    }
    if (environment != 'production') return;

    final host = uri.host.toLowerCase();
    final isLoopback =
        host == 'localhost' ||
        host == '127.0.0.1' ||
        host == '::1' ||
        host == '10.0.2.2';
    if (uri.scheme != 'https' || isLoopback) {
      throw StateError(
        'production requires a non-loopback HTTPS API_BASE_URL.',
      );
    }
  }

  /// Keeps exactly one `/api` prefix for all HTTP clients.
  static String normalizeApiBaseUrl(String rawValue) {
    final raw = rawValue.trim();
    final uri = Uri.tryParse(raw);
    if (uri == null || !uri.hasScheme || uri.host.isEmpty) return raw;

    var path = uri.path.replaceAll(RegExp(r'/+'), '/');
    path = path.replaceFirst(RegExp(r'/$'), '');
    if (path.isEmpty) path = '/api';
    while (path.endsWith('/api/api')) {
      path = path.substring(0, path.length - '/api'.length);
    }
    if (!path.endsWith('/api')) path = '$path/api';
    return uri.replace(path: path, query: null, fragment: null).toString();
  }

  void logDebugConfiguration() {
    if (!kDebugMode) return;
    debugPrint('[Startup] APP_ENV=$environment');
    debugPrint('[Startup] API_BASE_URL=$apiBaseUrl');
  }
}
