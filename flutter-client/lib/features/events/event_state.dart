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
  String? selectedOptionId;
  String? submittedOptionText;
  EventAdviceCommand? _failedCommand;
  int _loadVersion = 0;

  Future<void> load(String petNo, {int? eventRecordId}) async {
    final version = ++_loadVersion;
    loading = true;
    error = null;
    notifyListeners();
    try {
      final value = eventRecordId == null
          ? await gateway.todayEvent(petNo)
          : await gateway.event(petNo, eventRecordId);
      if (version != _loadVersion) return;
      event = value;
      if (value.isCompleted) selectedOptionId = null;
    } catch (failure) {
      if (version != _loadVersion) return;
      error = failure.toString();
    } finally {
      if (version == _loadVersion) {
        loading = false;
        notifyListeners();
      }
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
