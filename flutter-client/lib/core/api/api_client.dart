import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';

import '../../config/app_config.dart';
import '../../features/auth/auth_state.dart';
import 'api_failure.dart';

class AuthHeaderInterceptor extends Interceptor {
  AuthHeaderInterceptor(this.authState);

  final AuthState authState;

  @override
  void onRequest(RequestOptions options, RequestInterceptorHandler handler) {
    final token = authState.token;
    if (token != null && token.isNotEmpty) {
      options.headers['Authorization'] = 'Bearer $token';
    }
    handler.next(options);
  }

  @override
  void onError(DioException err, ErrorInterceptorHandler handler) {
    if (err.response?.statusCode == 401) {
      unawaited(authState.clearAuthentication());
    }
    handler.next(err);
  }
}

/// Debug-only transport diagnostics. Request headers and response bodies are
/// deliberately omitted so an access token can never enter the console.
class DebugApiLogInterceptor extends Interceptor {
  @override
  void onRequest(RequestOptions options, RequestInterceptorHandler handler) {
    debugPrint('[API] request ${options.method} ${options.uri}');
    handler.next(options);
  }

  @override
  void onResponse(
    Response<Object?> response,
    ResponseInterceptorHandler handler,
  ) {
    debugPrint(
      '[API] response ${response.statusCode} ${response.requestOptions.uri}',
    );
    handler.next(response);
  }

  @override
  void onError(DioException err, ErrorInterceptorHandler handler) {
    final status = err.response?.statusCode;
    final detail = _redact(err.message ?? err.error?.toString() ?? '');
    debugPrint(
      '[API] failure ${err.requestOptions.method} ${err.requestOptions.uri} '
      'type=${err.type} status=${status ?? 'none'} message=$detail',
    );
    handler.next(err);
  }

  String _redact(String value) => value.replaceAll(
    RegExp(r'Bearer\s+[^\s,}]+', caseSensitive: false),
    'Bearer <redacted>',
  );
}

class ApiClient {
  ApiClient(AppConfig config, AuthState authState, {Dio? dio})
    : dio =
          dio ??
          Dio(
            BaseOptions(
              baseUrl: config.apiBaseUrl,
              connectTimeout: const Duration(seconds: 10),
              receiveTimeout: const Duration(seconds: 20),
              sendTimeout: const Duration(seconds: 10),
              headers: const {'Content-Type': 'application/json'},
            ),
          ) {
    if (kDebugMode) this.dio.interceptors.add(DebugApiLogInterceptor());
    this.dio.interceptors.add(AuthHeaderInterceptor(authState));
  }

  final Dio dio;

  Future<Map<String, dynamic>> get(
    String path, {
    Map<String, dynamic>? query,
  }) async {
    try {
      final response = await dio.get<Object?>(path, queryParameters: query);
      return _map(response.data);
    } on DioException catch (error) {
      throw ApiFailure.fromDio(error);
    } on FormatException catch (error) {
      throw ApiFailure('返回数据无法解析，请稍后重试', cause: error);
    }
  }

  Future<Map<String, dynamic>> post(
    String path, {
    Object? body,
    Map<String, dynamic>? query,
  }) async {
    try {
      final response = await dio.post<Object?>(
        path,
        data: body,
        queryParameters: query,
      );
      return _map(response.data);
    } on DioException catch (error) {
      throw ApiFailure.fromDio(error);
    } on FormatException catch (error) {
      throw ApiFailure('返回数据无法解析，请稍后重试', cause: error);
    }
  }

  Future<Map<String, dynamic>> patch(String path, {Object? body}) async {
    try {
      final response = await dio.patch<Object?>(path, data: body);
      return _map(response.data);
    } on DioException catch (error) {
      throw ApiFailure.fromDio(error);
    } on FormatException catch (error) {
      throw ApiFailure('返回数据无法解析，请稍后重试', cause: error);
    }
  }

  Future<Map<String, dynamic>> put(String path, {Object? body}) async {
    try {
      final response = await dio.put<Object?>(path, data: body);
      return _map(response.data);
    } on DioException catch (error) {
      throw ApiFailure.fromDio(error);
    } on FormatException catch (error) {
      throw ApiFailure('返回数据无法解析，请稍后重试', cause: error);
    }
  }

  Future<Map<String, dynamic>> delete(String path) async {
    try {
      final response = await dio.delete<Object?>(path);
      return _map(response.data);
    } on DioException catch (error) {
      throw ApiFailure.fromDio(error);
    } on FormatException catch (error) {
      throw ApiFailure('返回数据无法解析，请稍后重试', cause: error);
    }
  }

  Map<String, dynamic> _map(Object? data) {
    if (data is Map<String, dynamic>) return data;
    if (data is Map) return Map<String, dynamic>.from(data);
    throw const FormatException('Expected JSON object');
  }
}
