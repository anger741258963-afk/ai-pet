import 'package:flutter/foundation.dart';

import '../../core/api/pet_gateway.dart';
import '../../models/api_models.dart';

class RelationshipState extends ChangeNotifier {
  RelationshipState(this._gateway);
  final PetGateway _gateway;

  List<RelationshipMemoryView> memories = const [];
  TouchProfileView? touchProfile;
  bool loadingMemories = false;
  bool loadingTouchProfile = false;
  String? memoryError;
  String? touchError;
  final Set<int> _busyMemories = <int>{};

  bool isMemoryBusy(int id) => _busyMemories.contains(id);

  Future<void> loadMemories(String petNo) async {
    loadingMemories = true;
    memoryError = null;
    notifyListeners();
    try {
      memories = (await _gateway.relationshipMemories(petNo)).items;
    } catch (_) {
      memoryError = '它记得的事暂时没有同步成功。';
    } finally {
      loadingMemories = false;
      notifyListeners();
    }
  }

  Future<void> loadTouchProfile(String petNo) async {
    loadingTouchProfile = true;
    touchError = null;
    notifyListeners();
    try {
      touchProfile = await _gateway.touchProfile(petNo);
    } catch (_) {
      touchError = '互动偏好暂时没有同步成功。';
    } finally {
      loadingTouchProfile = false;
      notifyListeners();
    }
  }

  Future<TouchReactionView> touch(
    String petNo, {
    required String region,
    required String gesture,
    required int durationMs,
  }) => _gateway.touch(
    petNo,
    requestId: 'TOUCH_${DateTime.now().microsecondsSinceEpoch}_$region',
    region: region,
    gesture: gesture,
    durationMs: durationMs,
  );

  Future<RelationshipMemoryView?> confirm(String petNo, int id) =>
      _replace(id, () => _gateway.confirmRelationshipMemory(petNo, id));

  Future<RelationshipMemoryView?> update(
    String petNo,
    RelationshipMemoryView memory,
    String content,
  ) => _replace(
    memory.memoryId,
    () => _gateway.updateRelationshipMemory(
      petNo,
      memory.memoryId,
      content: content,
      version: memory.version,
    ),
  );

  Future<void> forget(String petNo, int id) async {
    _busyMemories.add(id);
    memoryError = null;
    notifyListeners();
    try {
      await _gateway.forgetRelationshipMemory(petNo, id);
      memories = memories.where((item) => item.memoryId != id).toList();
    } catch (_) {
      // Keep the card untouched so the user can retry or keep editing it.
      memoryError = '这次操作没有保存成功，请再试一次。';
    } finally {
      _busyMemories.remove(id);
      notifyListeners();
    }
  }

  Future<RelationshipMemoryView?> important(String petNo, int id, bool value) =>
      _replace(
        id,
        () => _gateway.setRelationshipMemoryImportant(petNo, id, value),
      );

  Future<RelationshipMemoryView?> _replace(
    int id,
    Future<RelationshipMemoryView> Function() action,
  ) async {
    _busyMemories.add(id);
    memoryError = null;
    notifyListeners();
    try {
      final value = await action();
      memories = [
        for (final current in memories)
          current.memoryId == id ? value : current,
      ];
      return value;
    } catch (_) {
      memoryError = '这次修改没有保存成功，请再试一次。';
      return null;
    } finally {
      _busyMemories.remove(id);
      notifyListeners();
    }
  }

  void reset() {
    memories = const [];
    touchProfile = null;
    loadingMemories = false;
    loadingTouchProfile = false;
    memoryError = null;
    touchError = null;
    _busyMemories.clear();
    notifyListeners();
  }
}
