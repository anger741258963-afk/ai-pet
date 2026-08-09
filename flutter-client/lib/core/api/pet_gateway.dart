import '../../models/api_models.dart';
import '../../models/pet_type.dart';

abstract interface class PetGateway {
  Future<UserView> deviceLogin({
    required String deviceId,
    required String nickname,
  });
  Future<UserView> mockPasswordLogin({
    required String account,
    required String password,
    String? nickname,
    required bool register,
  });
  Future<PetView> adopt({
    required String userNo,
    required PetType petType,
    required String name,
    String? personality,
  });
  Future<PetView> pet(String petNo);
  Future<CurrentPetView> currentAccountPet();
  Future<ChatPolicyView> chatPolicy(String petNo);
  Future<PetView> renamePet(String petNo, String name);
  Future<PetStateView> state(String petNo);
  Future<HomeInsightView> markInsightSeen(String petNo, int insightId);
  Future<CareStateView> careState(String petNo);
  Future<CareActionView> careAction(
    String petNo, {
    required String requestId,
    required String actionType,
  });
  Future<ProgressView> progress(String petNo);
  Future<ProfileOverviewView> profileOverview(String petNo);
  Future<RelationshipMemoryListView> relationshipMemories(String petNo);
  Future<RelationshipMemoryView> confirmRelationshipMemory(
    String petNo,
    int memoryId,
  );
  Future<RelationshipMemoryView> updateRelationshipMemory(
    String petNo,
    int memoryId, {
    required String content,
    required int version,
  });
  Future<void> forgetRelationshipMemory(String petNo, int memoryId);
  Future<RelationshipMemoryView> setRelationshipMemoryImportant(
    String petNo,
    int memoryId,
    bool important,
  );
  Future<TouchProfileView> touchProfile(String petNo);
  Future<TouchReactionView> touch(
    String petNo, {
    required String requestId,
    required String region,
    required String gesture,
    required int durationMs,
  });
  Future<EventView> todayEvent(String petNo);
  Future<EventView> event(String petNo, int eventRecordId);
  Future<EventView> markEventResultRead(String petNo, int eventRecordId);
  Future<ChoiceResult> choose(EventAdviceCommand command);
  Future<ReplyView> reply(ChatSendCommand command);
  Future<SafetyFeedbackView> reportSafetyFalsePositive(
    SafetyFeedbackCommand command,
  );
  Future<ChatHistoryView> chatHistory(
    String petNo, {
    int limit = 20,
    int? beforeMessageId,
  });
  Future<DiaryListView> diaries(
    String petNo, {
    int limit = 20,
    int? beforeDiaryId,
    String? beforeDate,
  });
  Future<DiaryListView> favoriteDiaries(
    String petNo, {
    int limit = 20,
    int? beforeDiaryId,
    String? beforeDate,
  });
  Future<DiaryDetailView> diary(String petNo, String date);
  Future<DiaryFavoriteView> setDiaryFavorite(
    String petNo,
    String date,
    bool favorite,
  );
  Future<TimelineView> timeline(
    String petNo, {
    String type = 'ALL',
    bool favorite = false,
    int limit = 20,
    String? beforeCursor,
  });
  Future<AiStatusView> aiStatus();
  Future<AiUsageView> aiUsage(String petNo);
  Future<HealthView> health();
  Future<PetStateView> startNormalOuting(String petNo);
  Future<PetStateView> recallNormalOuting(String petNo);
  Future<PetStateView> advance(String petNo, {int minutes = 10});
  Future<String?> setDevClock(String isoDateTime);
  Future<void> resetDevClock();
  Future<DiaryDetailView> generateDiary(String petNo, String date);
}
