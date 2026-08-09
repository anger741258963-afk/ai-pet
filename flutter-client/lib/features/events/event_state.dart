import 'package:flutter/foundation.dart';
import 'package:uuid/uuid.dart';

import '../../core/api/pet_gateway.dart';
import '../../models/api_models.dart';

class EventState extends ChangeNotifier {
  EventState(this.gateway, {Uuid? uuid}) : _uuid = uuid ?? const Uuid();
  final PetGateway gateway;
  final Uuid _uuid;

  EventView? event;
  bool loading = false;
  bool submitting = false;
  String? error;
  String? readSyncError;
  int? _pendingReadRecordId;
  bool _automaticReadRetryUsed = false;
  String? selectedOptionId;
  String? submittedOptionText;
  EventAdviceCommand? _failedCommand;
  int _loadVersion = 0;

  Future<EventView?> load(String petNo, {int? eventRecordId}) async {
    final version = ++_loadVersion;
    loading = true;
    error = null;
    notifyListeners();
    try {
      final value = eventRecordId == null
          ? await gateway.todayEvent(petNo)
          : await gateway.event(petNo, eventRecordId);
      if (version != _loadVersion) return null;
      event = value;
      if (_pendingReadRecordId != null &&
          _pendingReadRecordId != value.recordId) {
        _pendingReadRecordId = null;
        readSyncError = null;
        _automaticReadRetryUsed = false;
      }
      if (value.isCompleted) selectedOptionId = null;
      return value;
    } catch (failure) {
      if (version != _loadVersion) return null;
      error = failure.toString();
      return null;
    } finally {
      if (version == _loadVersion) {
        loading = false;
        notifyListeners();
      }
    }
  }

  /// Read state is server-owned. The action is intentionally idempotent so a
  /// second detail-page visit never creates a second read record.
  Future<bool> markCompletedResultRead(String petNo) async {
    final current = event;
    if (current == null || !current.isCompleted || current.isResultRead) {
      return false;
    }
    try {
      event = await gateway.markEventResultRead(petNo, current.recordId);
      _pendingReadRecordId = null;
      readSyncError = null;
      _automaticReadRetryUsed = false;
      notifyListeners();
      return true;
    } catch (_) {
      _pendingReadRecordId = current.recordId;
      readSyncError = '已打开内容，但同步阅读状态失败';
      notifyListeners();
      return false;
    }
  }

  Future<bool> retryPendingReadOnce(String petNo) async {
    final recordId = _pendingReadRecordId;
    if (recordId == null || _automaticReadRetryUsed) return false;
    _automaticReadRetryUsed = true;
    try {
      event = await gateway.markEventResultRead(petNo, recordId);
      _pendingReadRecordId = null;
      readSyncError = null;
      notifyListeners();
      return true;
    } catch (_) {
      readSyncError = '阅读状态仍未同步，下次打开时会继续保持未读';
      notifyListeners();
      return false;
    }
  }

  Future<PetStateView?> choose(String petNo, String optionId) async {
    final current = event;
    final option = current?.options
        .where((item) => item.optionId == optionId)
        .firstOrNull;
    if (current == null ||
        !current.canSubmitAdvice ||
        submitting ||
        option == null ||
        !option.enabled) {
      return null;
    }
    final command = _failedCommand?.adviceCode == optionId
        ? _failedCommand!
        : EventAdviceCommand(
            petNo: petNo,
            eventRecordId: current.recordId,
            adviceCode: optionId,
            clientRequestId: _uuid.v4().replaceAll('-', ''),
          );
    _loadVersion++;
    loading = false;
    submitting = true;
    error = null;
    readSyncError = null;
    _pendingReadRecordId = null;
    _automaticReadRetryUsed = false;
    selectedOptionId = optionId;
    notifyListeners();
    try {
      final result = await gateway.choose(command);
      event = result.event;
      submittedOptionText = option.text;
      _failedCommand = null;
      return result.state;
    } catch (failure) {
      error = failure.toString();
      _failedCommand = command;
      return null;
    } finally {
      submitting = false;
      notifyListeners();
    }
  }

  void reset() {
    _loadVersion++;
    event = null;
    loading = false;
    submitting = false;
    error = null;
    selectedOptionId = null;
    submittedOptionText = null;
    _failedCommand = null;
    notifyListeners();
  }
}
