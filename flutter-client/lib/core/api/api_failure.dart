import 'package:dio/dio.dart';

class ApiFailure implements Exception {
  const ApiFailure(
    this.message, {
    this.statusCode,
    this.code,
    this.cause,
    this.retryable,
  });

  factory ApiFailure.fromDio(DioException error) {
    final status = error.response?.statusCode;
    final data = error.response?.data;
    final serverMessage = data is Map<String, dynamic>
        ? data['message'] as String?
        : null;
    final code = data is Map<String, dynamic> ? data['code'] as String? : null;
    final retryable = data is Map<String, dynamic>
        ? switch (data['retryable']) {
            true => true,
            false => false,
            _ => null,
          }
        : null;
    if (error.type == DioExceptionType.connectionTimeout ||
        error.type == DioExceptionType.sendTimeout ||
        error.type == DioExceptionType.receiveTimeout) {
      return ApiFailure('连接超时，请检查网络后重试', cause: error, retryable: true);
    }
    if (error.type == DioExceptionType.connectionError) {
      return ApiFailure('无法连接湖边小屋，请确认网络后重试', cause: error, retryable: true);
    }
    final message = switch (status) {
      400 => serverMessage ?? '请求内容不正确，请检查后重试',
      401 => '登录已失效，请重新开始',
      403 => serverMessage ?? '当前账号无权访问这只宠物',
      404 => serverMessage ?? '没有找到需要的内容',
      409 => serverMessage ?? '当前状态已发生变化，请刷新后重试',
      429 => serverMessage ?? '今天的陪伴聊天次数已经用完了',
      int value when value >= 500 => '湖边小屋暂时忙不过来，请稍后重试',
      _ => serverMessage ?? '网络请求失败，请稍后重试',
    };
    return ApiFailure(
      message,
      statusCode: status,
      code: code,
      cause: error,
      retryable: retryable,
    );
  }

  final String message;
  final int? statusCode;
  final String? code;
  final Object? cause;
  final bool? retryable;

  @override
  String toString() => message;
}
