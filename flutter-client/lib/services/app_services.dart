import '../config/app_config.dart';
import '../core/api/api_client.dart';
import '../core/api/pet_api.dart';
import '../core/api/pet_gateway.dart';
import '../core/storage/app_storage.dart';
import '../features/auth/auth_state.dart';
import '../features/bootstrap/bootstrap_state.dart';
import '../features/chat/chat_state.dart';
import '../features/chat/chat_policy_state.dart';
import '../features/diary/diary_state.dart';
import '../features/events/event_state.dart';
import '../features/home/home_state.dart';
import '../features/home/pet_state.dart';
import '../features/onboarding/onboarding_state.dart';
import '../features/profile/profile_overview_state.dart';
import '../features/relationship/relationship_state.dart';
import '../features/timeline/timeline_state.dart';
import '../pet/animation/pet_animation_controller.dart';

class AppServices {
  AppServices.production(this.config, {this.renderAnimatedPet = true})
    : tokenStorage = SecureTokenStorage(),
      preferences = SharedPreferencesStore() {
    _buildGateway(null);
  }

  AppServices.testing({
    required this.config,
    required PetGateway gateway,
    TokenStorage? tokenStorage,
    AppPreferences? preferences,
    this.renderAnimatedPet = false,
  }) : tokenStorage = tokenStorage ?? MemoryTokenStorage(),
       preferences = preferences ?? MemoryPreferences() {
    _buildGateway(gateway);
  }

  final AppConfig config;
  final TokenStorage tokenStorage;
  final AppPreferences preferences;
  final bool renderAnimatedPet;
  late final AuthState auth;
  late final PetGateway gateway;
  late final PetState pet;
  late final HomeState home;
  late final ChatState chat;
  late final ChatPolicyState chatPolicy;
  late final DiaryState diary;
  late final TimelineState timeline;
  late final EventState event;
  late final ProfileOverviewState profileOverview;
  late final RelationshipState relationship;
  late final BootstrapState bootstrap;
  late final OnboardingState onboarding;
  late final PetAnimationController petVisual;

  String? _knownUserNo;

  void _buildGateway(PetGateway? override) {
    petVisual = PetAnimationController();
    onboarding = OnboardingState(preferences);
    auth = AuthState(tokenStorage: tokenStorage, preferences: preferences);
    gateway = override ?? PetApi(ApiClient(config, auth));
    pet = PetState(gateway);
    home = HomeState(gateway);
    pet.addListener(_syncPetIdentity);
    chatPolicy = ChatPolicyState(gateway);
    profileOverview = ProfileOverviewState(gateway);
    relationship = RelationshipState(gateway);
    chat = ChatState(
      gateway,
      policy: chatPolicy,
      onConfirmedMemoryCreated: _refreshProfileOverview,
    );
    diary = DiaryState(gateway);
    timeline = TimelineState(gateway);
    event = EventState(gateway);
    bootstrap = BootstrapState(
      gateway: gateway,
      auth: auth,
      pet: pet,
      home: home,
      chat: chat,
      chatPolicy: chatPolicy,
      diary: diary,
      onboarding: onboarding,
    );
    auth.addListener(_clearUserScopedState);
  }

  void _clearUserScopedState() {
    final current = auth.userNo;
    if (_knownUserNo == current) return;
    if (_knownUserNo != null) {
      pet.reset();
      home.reset();
      chat.reset();
      chatPolicy.reset();
      diary.reset();
      timeline.reset();
      event.reset();
      profileOverview.reset();
      relationship.reset();
    }
    _knownUserNo = current;
  }

  void _syncPetIdentity() {
    final value = pet.pet;
    if (value != null) home.setPetIdentity(value);
  }

  void _refreshProfileOverview() {
    final petNo = auth.petNo;
    if (petNo != null) profileOverview.load(petNo);
  }

  void dispose() {
    auth.removeListener(_clearUserScopedState);
    pet.removeListener(_syncPetIdentity);
    auth.dispose();
    pet.dispose();
    home.dispose();
    chat.dispose();
    chatPolicy.dispose();
    diary.dispose();
    timeline.dispose();
    event.dispose();
    profileOverview.dispose();
    relationship.dispose();
    bootstrap.dispose();
    onboarding.dispose();
    petVisual.dispose();
  }
}
