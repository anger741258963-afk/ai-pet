import 'package:flutter/foundation.dart';
import 'package:uuid/uuid.dart';

import '../../core/api/pet_gateway.dart';
import '../../core/api/api_failure.dart';
import '../../models/api_models.dart';
import 'chat_policy_state.dart';

class ChatSafetyNotice {
  const ChatSafetyNotice({
    required this.safetyAuditId,
    required this.requestId,
    required this.localMessageId,
    required this.decision,
    required this.message,
    required this.createdAt,
    this.category,
    this.reasonCode,
    this.feedbackReported = false,
  });
  final String safetyAuditId;
  final String requestId;
  final String localMessageId;
  final String decision;
  final String message;
  final DateTime createdAt;
  final String? category;
  final String? reasonCode;
  final bool feedbackReported;

  bool get isCrisis => decision == 'CRISIS_SUPPORT';
}

class ChatSendFailure {
  const ChatSendFailure({required this.type, required this.message, this.code});

  final ChatMessageFailureType type;
  final String message;
  final String? code;

  bool get retryable => type == ChatMessageFailureType.retryable;
  bool get retainsInput => const {
    ChatMessageFailureType.contentInvalid,
    ChatMessageFailureType.nonRetryable,
  }.contains(type);
}

class ChatState extends ChangeNotifier {
  static const historyPageSize = 20;
  ChatState(
    this.gateway, {
    ChatPolicyState? policy,
    Uuid? uuid,
    this.onConfirmedMemoryCreated,
  }) : policy = policy ?? ChatPolicyState(gateway),
       _uuid = uuid ?? const Uuid();
  final PetGateway gateway;
  final ChatPolicyState policy;
  final Uuid _uuid;
  final VoidCallback? onConfirmedMemoryCreated;

  List<ChatMessageView> messages = const [];
  ReplyView? latestReply;
  bool loading = false;
  bool loadingOlder = false;
  bool hasOlderMessages = false;
  bool sending = false;
  String? error;
  String? errorCode;
  ChatSafetyNotice? safetyNotice;
  bool reportingSafetyFeedback = false;
  ChatSendFailure? lastSendFailure;
  String? sendingRequestId;
  String? streamingReplyRequestId;
  String? latestReplyRequestId;
  String? pendingGenderCandidate;
  final Set<String> dismissedSafetyAuditIds = <String>{};
  String? safetyFeedbackMessage;
  String? safetyFeedbackError;
  int _requestVersion = 0;

  int? get remainingReplies => policy.dailyRemaining;

  ChatSendCommand buildCommand(
    String petNo,
    String rawMessage, {
    String? requestId,
    String? source,
    int? eventRecordId,
    int? notificationId,
    int? openTopicId,
    int? memoryId,
    String? optionCode,
  }) => ChatSendCommand(
    petNo: petNo,
    content: rawMessage.trim(),
    clientRequestId: requestId ?? _uuid.v4().replaceAll('-', ''),
    source: source,
    eventRecordId: eventRecordId,
    notificationId: notificationId,
    openTopicId: openTopicId,
    memoryId: memoryId,
    optionCode: optionCode,
  );

  Future<void> load(String petNo) async {
    final version = ++_requestVersion;
    loading = true;
    error = null;
    notifyListeners();
    try {
      final value = await gateway.chatHistory(petNo, limit: historyPageSize);
      if (version != _requestVersion) return;
      final localPending = messages.where(
        (message) =>
            message.isUser &&
            message.localOnly &&
            message.deliveryStatus != ChatMessageDeliveryStatus.sent,
      );
      messages = deduplicateMessages([...value.messages, ...localPending]);
      hasOlderMessages = value.messages.length == historyPageSize;
      streamingReplyRequestId = null;
    } catch (failure) {
      if (version != _requestVersion) return;
      error = failure.toString();
      errorCode = failure is ApiFailure ? failure.code : null;
    } finally {
      if (version == _requestVersion) {
        loading = false;
        notifyListeners();
      }
    }
  }

  Future<bool> loadOlder(String petNo) async {
    if (loadingOlder || !hasOlderMessages || messages.isEmpty) return false;
    final beforeId = messages
        .map((message) => message.messageId)
        .whereType<int>()
        .fold<int?>(
          null,
          (lowest, id) => lowest == null || id < lowest ? id : lowest,
        );
    if (beforeId == null) {
      hasOlderMessages = false;
      notifyListeners();
      return false;
    }
    loadingOlder = true;
    notifyListeners();
    try {
      final value = await gateway.chatHistory(
        petNo,
        limit: historyPageSize,
        beforeMessageId: beforeId,
      );
      messages = deduplicateMessages([...value.messages, ...messages]);
      hasOlderMessages = value.messages.length == historyPageSize;
      return value.messages.isNotEmpty;
    } catch (failure) {
      error = failure.toString();
      errorCode = failure is ApiFailure ? failure.code : null;
      return false;
    } finally {
      loadingOlder = false;
      notifyListeners();
    }
  }

  Future<bool> send(
    String petNo,
    String rawMessage, {
    String? source,
    int? eventRecordId,
    int? notificationId,
    int? openTopicId,
    int? memoryId,
    String? optionCode,
  }) async {
    final message = rawMessage.trim();
    if (sending || message.isEmpty) return false;
    final version = ++_requestVersion;
    final command = buildCommand(
      petNo,
      message,
      source: source,
      eventRecordId: eventRecordId,
      notificationId: notificationId,
      openTopicId: openTopicId,
      memoryId: memoryId,
      optionCode: optionCode,
    );
    final requestId = command.clientRequestId;
    final localMessageId = 'local-$requestId';
    final localUser = ChatMessageView(
      requestId: requestId,
      localMessageId: localMessageId,
      role: ChatRole.user,
      content: message,
      messageType: 'NORMAL',
      createdAt: DateTime.now(),
      localOnly: true,
      deliveryStatus: ChatMessageDeliveryStatus.sending,
      source: source,
      eventRecordId: eventRecordId,
      notificationId: notificationId,
      openTopicId: openTopicId,
      memoryId: memoryId,
      optionCode: optionCode,
    );
    messages = deduplicateMessages([...messages, localUser]);
    _beginSend(requestId);
    return _performSend(
      petNo: petNo,
      message: localUser,
      command: command,
      version: version,
    );
  }

  Future<bool> retry(String petNo, String localMessageId) async {
    if (sending) return false;
    final index = messages.indexWhere(
      (message) =>
          message.localMessageId == localMessageId && message.retryableFailure,
    );
    if (index < 0) return false;
    final failed = messages[index];
    final requestId = failed.clientRequestId;
    if (requestId == null || requestId.isEmpty) return false;
    final version = ++_requestVersion;
    final sendingMessage = failed.withDelivery(
      ChatMessageDeliveryStatus.sending,
    );
    _replaceMessage(sendingMessage);
    final command = buildCommand(
      petNo,
      failed.content,
      requestId: requestId,
      source: failed.source,
      eventRecordId: failed.eventRecordId,
      notificationId: failed.notificationId,
      openTopicId: failed.openTopicId,
      memoryId: failed.memoryId,
      optionCode: failed.optionCode,
    );
    _beginSend(requestId);
    return _performSend(
      petNo: petNo,
      message: sendingMessage,
      command: command,
      version: version,
    );
  }

  void _beginSend(String requestId) {
    sendingRequestId = requestId;
    sending = true;
    error = null;
    errorCode = null;
    lastSendFailure = null;
    safetyNotice = null;
    safetyFeedbackMessage = null;
    safetyFeedbackError = null;
    notifyListeners();
  }

  Future<bool> _performSend({
    required String petNo,
    required ChatMessageView message,
    required ChatSendCommand command,
    required int version,
  }) async {
    final requestId = command.clientRequestId;
    try {
      if (!await policy.ensure(petNo)) {
        _markRetryableFailure(
          message,
          const ChatSendFailure(
            type: ChatMessageFailureType.retryable,
            code: 'CHAT_POLICY_UNAVAILABLE',
            message: '聊天额度暂时没有同步成功，请稍后重试。',
          ),
        );
        return false;
      }
      if (version != _requestVersion) return false;
      final currentPolicy = policy.policy!;
      if (!currentPolicy.canSend || currentPolicy.dailyRemaining <= 0) {
        _rejectNonRetryable(
          message,
          const ChatSendFailure(
            type: ChatMessageFailureType.quotaExhausted,
            code: 'CHAT_DAILY_LIMIT_REACHED',
            message: '今天的聊天次数已经用完，明天再来聊聊吧。',
          ),
        );
        return false;
      }
      if (message.content.runes.length > currentPolicy.maxMessageCodePoints) {
        _rejectNonRetryable(
          message,
          const ChatSendFailure(
            type: ChatMessageFailureType.contentInvalid,
            code: 'CHAT_MESSAGE_TOO_LONG',
            message: '这句话有点长，缩短一些再发送吧。',
          ),
        );
        return false;
      }
      final reply = await gateway.reply(command);
      if (version != _requestVersion) return false;
      latestReply = reply;
      latestReplyRequestId = requestId;
      final suggestedAction = reply.suggestedAction;
      if (suggestedAction != null &&
          suggestedAction.startsWith('PROFILE_GENDER_CONFIRM:')) {
        pendingGenderCandidate = suggestedAction.split(':').last;
      } else if (message.source == 'PROFILE_GENDER_CONFIRM' ||
          message.source == 'PROFILE_GENDER_CANCEL') {
        pendingGenderCandidate = null;
      }
      if (reply.chatPolicy != null) policy.use(reply.chatPolicy!);
      if (reply.interceptedBySafety) {
        messages = messages
            .where(
              (existing) => existing.requestId != requestId || !existing.isUser,
            )
            .toList();
        final auditId = reply.safetyAuditId ?? reply.safetyFeedbackToken;
        if (auditId != null && !dismissedSafetyAuditIds.contains(auditId)) {
          safetyNotice = ChatSafetyNotice(
            safetyAuditId: auditId,
            requestId: reply.requestId ?? requestId,
            localMessageId: requestId,
            decision: reply.safetyDecision!,
            message: reply.safetyMessage ?? '这段内容没有发送，请换一种表达。',
            category: reply.safetyCategory,
            reasonCode: reply.safetyReasonCode,
            createdAt: reply.safetyCreatedAt ?? DateTime.now(),
          );
        }
        streamingReplyRequestId = null;
        return true;
      }
      _replaceMessage(
        message.withDelivery(
          ChatMessageDeliveryStatus.sent,
          createdAt: reply.userCreatedAt ?? message.createdAt,
          localOnly: false,
        ),
      );
      final localReply = ChatMessageView(
        requestId: '$requestId:reply',
        role: ChatRole.pet,
        content: reply.reply,
        messageType: 'NORMAL',
        createdAt: reply.replyCreatedAt ?? DateTime.now(),
        localOnly: reply.replyCreatedAt == null,
      );
      streamingReplyRequestId = localReply.requestId;
      messages = deduplicateMessages([...messages, localReply]);
      if (reply.memoryCreated) onConfirmedMemoryCreated?.call();
      // Keep the confirmed local pair until the next explicit history refresh.
      // Replacing it immediately with history loses the request association and
      // prevents the newly arrived reply from playing its one-time typewriter.
      lastSendFailure = null;
      return true;
    } catch (failure) {
      if (version != _requestVersion) return false;
      final classified = _classifyFailure(failure);
      if (classified.retryable) {
        _markRetryableFailure(message, classified);
      } else {
        _rejectNonRetryable(message, classified);
        if (classified.type == ChatMessageFailureType.quotaExhausted) {
          await policy.refresh(petNo);
        }
      }
      return false;
    } finally {
      if (version == _requestVersion) {
        sending = false;
        sendingRequestId = null;
        notifyListeners();
      }
    }
  }

  void _replaceMessage(ChatMessageView replacement) {
    messages = messages
        .map(
          (existing) => existing.localMessageId == replacement.localMessageId
              ? replacement
              : existing,
        )
        .toList();
  }

  void _markRetryableFailure(ChatMessageView message, ChatSendFailure failure) {
    _replaceMessage(
      message.withDelivery(
        ChatMessageDeliveryStatus.failed,
        failureType: ChatMessageFailureType.retryable,
        failureCode: failure.code,
      ),
    );
    lastSendFailure = failure;
    errorCode = failure.code;
  }

  void _rejectNonRetryable(ChatMessageView message, ChatSendFailure failure) {
    messages = messages
        .where((existing) => existing.localMessageId != message.localMessageId)
        .toList();
    lastSendFailure = failure;
    errorCode = failure.code;
  }

  ChatSendFailure _classifyFailure(Object failure) {
    if (failure is! ApiFailure) {
      return const ChatSendFailure(
        type: ChatMessageFailureType.retryable,
        message: '这句话暂时没有送达，请检查网络后重试。',
      );
    }
    final code = failure.code?.toUpperCase();
    if (failure.statusCode == 401 || code == 'AUTH_REQUIRED') {
      return ChatSendFailure(
        type: ChatMessageFailureType.authRequired,
        code: code,
        message: '登录已失效，请重新登录。',
      );
    }
    if (code == 'CHAT_DAILY_LIMIT_REACHED') {
      return const ChatSendFailure(
        type: ChatMessageFailureType.quotaExhausted,
        code: 'CHAT_DAILY_LIMIT_REACHED',
        message: '今天的聊天次数已经用完，明天再来聊聊吧。',
      );
    }
    if (const {
      'CHAT_MESSAGE_TOO_LONG',
      'CHAT_REQUEST_TOO_LARGE',
      'VALIDATION_FAILED',
    }.contains(code)) {
      return ChatSendFailure(
        type: ChatMessageFailureType.contentInvalid,
        code: code,
        message: code == 'CHAT_MESSAGE_TOO_LONG'
            ? '这句话有点长，缩短一些再发送吧。'
            : failure.message,
      );
    }
    if (const {'CHAT_SAFETY_BLOCKED', 'CHAT_CONTENT_BLOCKED'}.contains(code)) {
      return ChatSendFailure(
        type: ChatMessageFailureType.safetyBlocked,
        code: code,
        message: failure.message,
      );
    }
    if (failure.retryable == false) {
      return ChatSendFailure(
        type: ChatMessageFailureType.nonRetryable,
        code: code,
        message: failure.message,
      );
    }
    if (failure.retryable == true ||
        const {
          'CHAT_PROVIDER_UNAVAILABLE',
          'CHAT_SAFETY_SERVICE_UNAVAILABLE',
          'CHAT_REQUEST_IN_PROGRESS',
          'CHAT_RATE_LIMITED',
        }.contains(code) ||
        failure.statusCode == null ||
        (failure.statusCode != null && failure.statusCode! >= 500)) {
      return ChatSendFailure(
        type: ChatMessageFailureType.retryable,
        code: code,
        message: failure.message,
      );
    }
    return ChatSendFailure(
      type: ChatMessageFailureType.nonRetryable,
      code: code,
      message: failure.message,
    );
  }

  void completeStreaming(String? requestId) {
    if (requestId == null || streamingReplyRequestId != requestId) return;
    streamingReplyRequestId = null;
    notifyListeners();
  }

  Future<void> reportSafetyFalsePositive() async {
    final notice = safetyNotice;
    if (notice == null || reportingSafetyFeedback) return;
    reportingSafetyFeedback = true;
    safetyFeedbackMessage = null;
    safetyFeedbackError = null;
    notifyListeners();
    try {
      await gateway.reportSafetyFalsePositive(
        SafetyFeedbackCommand(
          safetyAuditId: notice.safetyAuditId,
          requestId: notice.requestId,
          feedbackType: 'FALSE_POSITIVE',
          source: 'CHAT',
        ),
      );
      safetyNotice = ChatSafetyNotice(
        safetyAuditId: notice.safetyAuditId,
        requestId: notice.requestId,
        localMessageId: notice.localMessageId,
        decision: notice.decision,
        message: notice.message,
        createdAt: notice.createdAt,
        category: notice.category,
        reasonCode: notice.reasonCode,
        feedbackReported: true,
      );
      safetyFeedbackMessage = '已经记录，谢谢你的反馈。';
    } catch (failure) {
      safetyFeedbackError = '反馈暂时没有提交成功，请稍后再试。';
    } finally {
      reportingSafetyFeedback = false;
      notifyListeners();
    }
  }

  void dismissSafetyNotice() {
    final notice = safetyNotice;
    if (notice == null) return;
    dismissedSafetyAuditIds.add(notice.safetyAuditId);
    safetyNotice = null;
    safetyFeedbackMessage = null;
    safetyFeedbackError = null;
    notifyListeners();
  }

  void reset() {
    _requestVersion++;
    messages = const [];
    latestReply = null;
    loading = false;
    loadingOlder = false;
    hasOlderMessages = false;
    sending = false;
    error = null;
    errorCode = null;
    safetyNotice = null;
    reportingSafetyFeedback = false;
    lastSendFailure = null;
    sendingRequestId = null;
    streamingReplyRequestId = null;
    latestReplyRequestId = null;
    pendingGenderCandidate = null;
    dismissedSafetyAuditIds.clear();
    safetyFeedbackMessage = null;
    safetyFeedbackError = null;
    notifyListeners();
  }
}
