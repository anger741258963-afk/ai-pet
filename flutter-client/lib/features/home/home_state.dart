import 'package:flutter/foundation.dart';

import '../../core/api/pet_gateway.dart';
import '../../models/api_models.dart';

class PetSnapshot {
  const PetSnapshot({
    required this.source,
    required this.petName,
    required this.updatedAt,
    required this.revision,
  });

  final PetStateView source;
  final String petName;
  final DateTime updatedAt;
  final int revision;

  String get petNo => source.petNo;
  String get location => source.naturalLocation;
  String get activity => source.naturalAction;
  String get mood => source.naturalMood;
  String get outingStatus => source.status;
  PendingDecisionView? get currentEvent => source.pendingDecision;

  PetSnapshot copyWith({String? petName}) => PetSnapshot(
    source: source,
    petName: petName ?? this.petName,
    updatedAt: updatedAt,
    revision: revision,
  );
}

class PetSnapshotController extends ChangeNotifier {
  PetSnapshotController(this.gateway);
  final PetGateway gateway;

  PetSnapshot? snapshot;
  ProgressView? progress;
  AiStatusView? aiStatus;
  CareStateView? care;
  bool loading = false;
  String? error;
  List<String> partialErrors = const [];
  int _requestVersion = 0;
  int _revision = 0;
  String _petName = '它';

  PetStateView? get state => snapshot?.source;

  void setPetIdentity(PetView value) {
    _petName = value.name;
    final current = snapshot;
    if (current == null || current.petName == value.name) return;
    snapshot = current.copyWith(petName: value.name);
    notifyListeners();
  }

  Future<void> refresh(String petNo) async {
    final version = ++_requestVersion;
    loading = true;
    error = null;
    partialErrors = const [];
    notifyListeners();
    PetStateView? nextState;
    ProgressView? nextProgress;
    AiStatusView? nextAiStatus;
    CareStateView? nextCare;
    Object? stateFailure;
    Object? progressFailure;
    Object? aiStatusFailure;

    await Future.wait([
      () async {
        try {
          nextState = await gateway.state(petNo);
        } catch (failure) {
          stateFailure = failure;
        }
      }(),
      () async {
        try {
          nextCare = await gateway.careState(petNo);
        } catch (_) {}
      }(),
      () async {
        try {
          nextProgress = await gateway.progress(petNo);
        } catch (failure) {
          progressFailure = failure;
        }
      }(),
      () async {
        try {
          nextAiStatus = await gateway.aiStatus();
        } catch (failure) {
          aiStatusFailure = failure;
        }
      }(),
    ]);
    if (version != _requestVersion) return;
    if (nextState != null) {
      snapshot = PetSnapshot(
        source: nextState!,
        petName: _petName,
        updatedAt: DateTime.now(),
        revision: ++_revision,
      );
    }
    if (nextProgress != null) progress = nextProgress;
    if (nextAiStatus != null) aiStatus = nextAiStatus;
    if (nextCare != null) care = nextCare;
    if (stateFailure != null && state == null) {
      error = '宠物状态暂时没有同步成功，请重试';
    }
    partialErrors = [
      if (stateFailure != null && state != null) '宠物状态暂未更新',
      if (progressFailure != null) '成长进度暂未更新',
      if (aiStatusFailure != null) '聊天额度暂未更新',
    ];
    loading = false;
    notifyListeners();
  }

  void useState(PetStateView value) {
    _requestVersion++;
    snapshot = PetSnapshot(
      source: value,
      petName: _petName,
      updatedAt: DateTime.now(),
      revision: ++_revision,
    );
    notifyListeners();
  }

  Future<bool> recallNormalOuting(String petNo) async {
    try {
      useState(await gateway.recallNormalOuting(petNo));
      try {
        care = await gateway.careState(petNo);
        notifyListeners();
      } catch (_) {
        // The returned state is authoritative; the next refresh can retry care.
      }
      return true;
    } catch (failure) {
      error = failure.toString();
      notifyListeners();
      return false;
    }
  }

  void reset() {
    _requestVersion++;
    snapshot = null;
    progress = null;
    aiStatus = null;
    care = null;
    loading = false;
    error = null;
    partialErrors = const [];
    notifyListeners();
  }
}

typedef HomeState = PetSnapshotController;
