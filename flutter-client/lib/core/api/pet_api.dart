import '../../models/api_models.dart';
import '../../models/pet_type.dart';
import 'api_client.dart';
import 'pet_gateway.dart';

class PetApi implements PetGateway {
  PetApi(this.client);
  final ApiClient client;

  @override
  Future<UserView> deviceLogin({
    required String deviceId,
    required String nickname,
  }) async => UserView.fromJson(
    await client.post(
      '/auth/device',
      body: {'deviceId': deviceId, 'nickname': nickname},
    ),
  );

  @override
  Future<UserView> mockPasswordLogin({
    required String account,
    required String password,
    String? nickname,
    required bool register,
  }) async => UserView.fromJson(
    await client.post(
      '/dev/mock-auth/${register ? 'register' : 'login'}',
      body: {'account': account, 'password': password, 'nickname': nickname},
    ),
  );

  @override
  Future<PetView> adopt({
    required String userNo,
    required PetType petType,
    required String name,
    String? personality,
  }) async {
    final body = <String, dynamic>{
      'userNo': userNo,
      'petType': petType.apiValue,
      'name': name,
    };
    if (personality != null) body['personality'] = personality;
    return PetView.fromJson(await client.post('/pets/adopt', body: body));
  }

  @override
  Future<PetView> pet(String petNo) async =>
      PetView.fromJson(await client.get('/pets/$petNo'));

  @override
  Future<CurrentPetView> currentAccountPet() async =>
      CurrentPetView.fromJson(await client.get('/users/me/pet'));

  @override
  Future<ChatPolicyView> chatPolicy(String petNo) async =>
      ChatPolicyView.fromJson(await client.get('/pets/$petNo/chat-policy'));

  @override
  Future<PetView> renamePet(String petNo, String name) async =>
      PetView.fromJson(
        await client.patch('/pets/$petNo', body: {'name': name}),
      );

  @override
  Future<PetStateView> state(String petNo) async =>
      PetStateView.fromJson(await client.get('/pets/$petNo/state'));

  @override
  Future<HomeInsightView> markInsightSeen(String petNo, int insightId) async =>
      HomeInsightView.fromJson(
        await client.post('/pets/$petNo/insights/$insightId/seen'),
      );
  @override
  Future<CareStateView> careState(String petNo) async =>
      CareStateView.fromJson(await client.get('/pets/$petNo/care-state'));
  @override
  Future<CareActionView> careAction(
    String petNo, {
    required String requestId,
    required String actionType,
  }) async => CareActionView.fromJson(
    await client.post(
      '/pets/$petNo/care-actions',
      body: {'requestId': requestId, 'actionType': actionType},
    ),
  );

  @override
  Future<ProgressView> progress(String petNo) async =>
      ProgressView.fromJson(await client.get('/pets/$petNo/progress'));

  @override
  Future<ProfileOverviewView> profileOverview(String petNo) async =>
      ProfileOverviewView.fromJson(
        await client.get('/pets/$petNo/profile-overview'),
      );

  @override
  Future<RelationshipMemoryListView> relationshipMemories(String petNo) async =>
      RelationshipMemoryListView.fromJson(
        await client.get('/pets/$petNo/relationship-memories'),
      );

  @override
  Future<RelationshipMemoryView> confirmRelationshipMemory(
    String petNo,
    int memoryId,
  ) async => RelationshipMemoryView.fromJson(
    await client.post('/pets/$petNo/relationship-memories/$memoryId/confirm'),
  );

  @override
  Future<RelationshipMemoryView> updateRelationshipMemory(
    String petNo,
    int memoryId, {
    required String content,
    required int version,
  }) async => RelationshipMemoryView.fromJson(
    await client.patch(
      '/pets/$petNo/relationship-memories/$memoryId',
      body: {'content': content, 'version': version},
    ),
  );

  @override
  Future<void> forgetRelationshipMemory(String petNo, int memoryId) async {
    await client.delete('/pets/$petNo/relationship-memories/$memoryId');
  }

  @override
  Future<RelationshipMemoryView> setRelationshipMemoryImportant(
    String petNo,
    int memoryId,
    bool important,
  ) async => RelationshipMemoryView.fromJson(
    important
        ? await client.post(
            '/pets/$petNo/relationship-memories/$memoryId/important',
          )
        : await client.delete(
            '/pets/$petNo/relationship-memories/$memoryId/important',
          ),
  );

  @override
  Future<TouchProfileView> touchProfile(String petNo) async =>
      TouchProfileView.fromJson(
        await client.get('/pets/$petNo/interactions/touch-profile'),
      );

  @override
  Future<TouchReactionView> touch(
    String petNo, {
    required String requestId,
    required String region,
    required String gesture,
    required int durationMs,
  }) async => TouchReactionView.fromJson(
    await client.post(
      '/pets/$petNo/interactions/touch',
      body: {
        'requestId': requestId,
        'region': region,
        'gesture': gesture,
        'durationMs': durationMs,
      },
    ),
  );

  @override
  Future<EventView> todayEvent(String petNo) async =>
      EventView.fromJson(await client.get('/pets/$petNo/events/today'));

  @override
  Future<EventView> event(String petNo, int eventRecordId) async =>
      EventView.fromJson(
        await client.get('/pets/$petNo/events/$eventRecordId'),
      );

  @override
  Future<EventView> markEventResultRead(
    String petNo,
    int eventRecordId,
  ) async => EventView.fromJson(
    await client.post('/pets/$petNo/events/$eventRecordId/read'),
  );

  @override
  Future<ChoiceResult> choose(EventAdviceCommand command) async =>
      ChoiceResult.fromJson(
        await client.post(
          '/pets/${command.petNo}/events/${command.eventRecordId}/choice',
          body: {
            'optionId': command.adviceCode,
            'requestId': command.clientRequestId,
          },
        ),
      );

  @override
  Future<ReplyView> reply(ChatSendCommand command) async => ReplyView.fromJson(
    await client.post(
      '/pets/${command.petNo}/replies',
      body: {
        'message': command.content,
        'requestId': command.clientRequestId,
        if (command.source != null) 'sourceType': command.source,
        if (command.eventRecordId != null)
          'eventRecordId': command.eventRecordId,
        if (command.notificationId != null)
          'notificationId': command.notificationId,
        if (command.openTopicId != null) 'openTopicId': command.openTopicId,
        if (command.memoryId != null) 'memoryId': command.memoryId,
        if (command.optionCode != null) 'optionCode': command.optionCode,
      },
    ),
  );

  @override
  Future<SafetyFeedbackView> reportSafetyFalsePositive(
    SafetyFeedbackCommand command,
  ) async => SafetyFeedbackView.fromJson(
    await client.post(
      '/chat-safety/feedback',
      body: {
        'safetyAuditId': command.safetyAuditId,
        'requestId': command.requestId,
        'feedbackType': command.feedbackType,
        'source': command.source,
        'userComment': command.userComment,
      },
    ),
  );

  @override
  Future<ChatHistoryView> chatHistory(
    String petNo, {
    int limit = 20,
    int? beforeMessageId,
  }) async => ChatHistoryView.fromJson(
    await client.get(
      '/pets/$petNo/chat/history',
      query: {'limit': limit, 'beforeMessageId': ?beforeMessageId},
    ),
  );

  @override
  Future<DiaryListView> diaries(
    String petNo, {
    int limit = 20,
    int? beforeDiaryId,
    String? beforeDate,
  }) async {
    return DiaryListView.fromJson(
      await client.get(
        '/pets/$petNo/memories',
        query: {'limit': limit, 'beforeMemoryId': ?beforeDiaryId},
      ),
    );
  }

  @override
  Future<DiaryDetailView> diary(String petNo, String date) async =>
      DiaryDetailView.fromJson(
        await client.get(
          date.contains('-')
              ? '/pets/$petNo/diaries/$date'
              : '/pets/$petNo/memories/$date',
        ),
      );

  @override
  Future<DiaryListView> favoriteDiaries(
    String petNo, {
    int limit = 20,
    int? beforeDiaryId,
    String? beforeDate,
  }) async {
    return DiaryListView.fromJson(
      await client.get(
        '/pets/$petNo/memories',
        query: {
          'limit': limit,
          'favoritesOnly': true,
          'beforeMemoryId': ?beforeDiaryId,
        },
      ),
    );
  }

  @override
  Future<DiaryFavoriteView> setDiaryFavorite(
    String petNo,
    String date,
    bool favorite,
  ) async => DiaryFavoriteView.fromJson(
    date.contains('-')
        ? (favorite
              ? await client.put('/pets/$petNo/diaries/$date/favorite')
              : await client.delete('/pets/$petNo/diaries/$date/favorite'))
        : (favorite
              ? await client.put('/pets/$petNo/memories/$date/favorite')
              : await client.delete('/pets/$petNo/memories/$date/favorite')),
  );

  @override
  Future<TimelineView> timeline(
    String petNo, {
    String type = 'ALL',
    bool favorite = false,
    int limit = 20,
    String? beforeCursor,
  }) async => TimelineView.fromJson(
    await client.get(
      '/pets/$petNo/timeline',
      query: {
        'type': type,
        'favorite': favorite,
        'limit': limit,
        'beforeCursor': ?beforeCursor,
      },
    ),
  );

  @override
  Future<AiStatusView> aiStatus() async =>
      AiStatusView.fromJson(await client.get('/ai/status'));

  @override
  Future<AiUsageView> aiUsage(String petNo) async =>
      AiUsageView.fromJson(await client.get('/pets/$petNo/ai-usage'));

  @override
  Future<HealthView> health() async =>
      HealthView.fromJson(await client.get('/health'));

  @override
  Future<PetStateView> startNormalOuting(String petNo) async =>
      PetStateView.fromJson(await client.post('/pets/$petNo/outing'));

  @override
  Future<PetStateView> recallNormalOuting(String petNo) async =>
      PetStateView.fromJson(await client.post('/pets/$petNo/outing/recall'));

  @override
  Future<PetStateView> advance(String petNo, {int minutes = 10}) async =>
      PetStateView.fromJson(
        await client.post('/pets/$petNo/advance', body: {'minutes': minutes}),
      );

  @override
  Future<String?> setDevClock(String isoDateTime) async => (await client.post(
    '/dev/clock',
    body: {'now': isoDateTime},
  ))['now']?.toString();

  @override
  Future<void> resetDevClock() async {
    await client.delete('/dev/clock');
  }

  @override
  Future<DiaryDetailView> generateDiary(String petNo, String date) async =>
      DiaryDetailView.fromJson(
        await client.post(
          '/dev/diaries/$petNo/generate',
          query: {'diaryDate': date},
        ),
      );
}
