import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import 'app/router/app_route_guard.dart';
import 'core/theme/app_theme.dart';
import 'models/api_models.dart';
import 'features/auth/auth_state.dart';
import 'features/auth/login_page.dart';
import 'features/bootstrap/bootstrap_page.dart';
import 'features/bootstrap/bootstrap_state.dart';
import 'features/chat/chat_page.dart';
import 'features/chat/chat_policy_state.dart';
import 'features/chat/chat_state.dart';
import 'features/diary/diary_pages.dart';
import 'features/timeline/timeline_state.dart';
import 'features/diary/diary_state.dart';
import 'features/events/event_pages.dart';
import 'features/events/event_state.dart';
import 'features/events/today_event_page.dart';
import 'features/timeline/timeline_growth_detail_page.dart';
import 'features/home/home_page.dart';
import 'features/home/dog_animation_showcase_page.dart';
import 'features/home/cat_animation_showcase_page.dart';
import 'features/home/home_state.dart';
import 'features/home/scene_preview_page.dart';
import 'features/home/pet_state.dart';
import 'features/interaction/interaction_page.dart';
import 'features/onboarding/onboarding_pages.dart';
import 'features/onboarding/onboarding_state.dart';
import 'features/profile/profile_page.dart';
import 'features/profile/profile_overview_state.dart';
import 'features/profile/profile_secondary_pages.dart';
import 'features/relationship/relationship_memory_page.dart';
import 'features/relationship/relationship_state.dart';
import 'features/settings/settings_page.dart';
import 'features/shell/main_shell.dart';
import 'services/app_services.dart';
import 'pet/animation/pet_animation_controller.dart';

final _rootNavigatorKey = GlobalKey<NavigatorState>(debugLabel: 'root');
const _debugInitialRoute = String.fromEnvironment('DEBUG_INITIAL_ROUTE');

class VirtualPetApp extends StatefulWidget {
  const VirtualPetApp({super.key, required this.services});
  final AppServices services;

  @override
  State<VirtualPetApp> createState() => _VirtualPetAppState();
}

class _VirtualPetAppState extends State<VirtualPetApp>
    with WidgetsBindingObserver {
  late final GoRouter router = GoRouter(
    navigatorKey: _rootNavigatorKey,
    initialLocation: kDebugMode && _debugInitialRoute.isNotEmpty
        ? _debugInitialRoute
        : '/splash',
    refreshListenable: Listenable.merge([
      widget.services.auth,
      widget.services.bootstrap,
      widget.services.onboarding,
    ]),
    redirect: (context, state) {
      if (kDebugMode &&
          (state.uri.path == '/dev/scene-preview' ||
              state.uri.path == '/dev/dog-animation' ||
              state.uri.path == '/dev/cat-animation')) {
        return null;
      }
      final query = state.uri.queryParameters;
      return appRouteRedirect(
        path: state.uri.path,
        bootstrapCompleted: widget.services.bootstrap.completed,
        authenticated: widget.services.auth.isAuthenticated,
        hasPet: widget.services.auth.hasPet,
        onboardingStep: widget.services.onboarding.step,
        requestedTarget: query['target'] ?? query['from'],
      );
    },
    routes: [
      GoRoute(path: '/', redirect: (_, _) => '/splash'),
      GoRoute(path: '/splash', builder: (_, _) => const BootstrapPage()),
      GoRoute(
        path: '/auth',
        builder: (_, _) => const LoginPage(),
        routes: [
          GoRoute(path: 'local', builder: (_, _) => const MockLoginPage()),
        ],
      ),
      GoRoute(
        path: '/login',
        redirect: (_, state) =>
            '/auth${_querySuffix(state.uri.queryParameters)}',
      ),
      GoRoute(path: '/login/mock', redirect: (_, _) => '/auth/local'),
      GoRoute(
        path: '/legal/privacy',
        builder: (_, _) => const LegalPage(
          title: '隐私政策',
          paragraphs: [
            'VirtualAIPet 仅保存维持登录、宠物关系与共同经历所必需的数据。',
            '登录凭证由系统安全存储保管；宠物关系和共同经历会妥善保存。',
            '如需咨询个人信息相关事项，请通过应用支持渠道联系我们。',
          ],
        ),
      ),
      GoRoute(
        path: '/legal/terms',
        builder: (_, _) => const LegalPage(
          title: '用户协议',
          paragraphs: [
            '规则和数据库决定世界事实，AI 只改善表达。',
            '客户端不会伪造宠物状态、共同经历或账号操作结果。',
            '如有疑问，请通过应用支持渠道联系我们。',
          ],
        ),
      ),
      for (final step in OnboardingStep.values.where(
        (value) => value != OnboardingStep.complete,
      ))
        GoRoute(
          path: onboardingPath(step),
          builder: (_, state) => OnboardingPage(
            step: step,
            target: state.uri.queryParameters['from'],
          ),
        ),
      GoRoute(path: '/adoption', redirect: (_, _) => '/onboarding/pet'),
      StatefulShellRoute.indexedStack(
        builder: (_, _, shell) => MainShell(navigationShell: shell),
        branches: [
          StatefulShellBranch(
            routes: [
              GoRoute(path: '/home', builder: (_, _) => const HomePage()),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/chat',
                builder: (_, state) => ChatPage(
                  entrySourceType: state.uri.queryParameters['sourceType'],
                  entrySourceId: state.uri.queryParameters['sourceId'],
                  entryEventRecordId: int.tryParse(
                    state.uri.queryParameters['eventRecordId'] ?? '',
                  ),
                  initialDraft: state.uri.queryParameters['draft'],
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(path: '/profile', builder: (_, _) => const ProfilePage()),
            ],
          ),
        ],
      ),
      GoRoute(
        path: '/memories',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, state) =>
            DiaryListPage(initialFilter: state.uri.queryParameters['filter']),
      ),
      GoRoute(path: '/diary', redirect: (_, _) => '/memories'),
      GoRoute(path: '/diaries', redirect: (_, _) => '/memories'),
      GoRoute(
        path: '/memories/:date',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, state) =>
            DiaryDetailPage(date: state.pathParameters['date']!),
      ),
      GoRoute(
        path: '/diary/:date',
        redirect: (_, state) => '/memories/${state.pathParameters['date']}',
      ),
      GoRoute(
        path: '/profile/favorites',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, _) => const FavoriteDiariesPage(),
      ),
      GoRoute(
        path: '/profile/pet/edit',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, _) => const EditPetPage(),
      ),
      GoRoute(
        path: '/profile/pet/preferences',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, _) => const PetPreferencesPage(),
      ),
      GoRoute(
        path: '/profile/remembered',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, _) => const RelationshipMemoryPage(),
      ),
      GoRoute(path: '/profile/memories', redirect: (_, _) => '/memories'),
      GoRoute(
        path: '/profile/privacy',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, _) => const PrivacyDataPage(),
      ),
      GoRoute(
        path: '/profile/account',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, _) => const AccountSettingsPage(),
      ),
      GoRoute(
        path: '/profile/about',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, _) => const AboutPetPage(),
      ),
      GoRoute(
        path: '/diaries/:date',
        redirect: (_, state) => '/memories/${state.pathParameters['date']}',
      ),
      GoRoute(path: '/growth', redirect: (_, _) => '/memories?filter=growth'),
      GoRoute(
        path: '/timeline/growth/:id',
        parentNavigatorKey: _rootNavigatorKey,
        builder: (_, state) => TimelineGrowthDetailPage(
          item: state.extra is TimelineItemView
              ? state.extra as TimelineItemView
              : null,
        ),
      ),
      GoRoute(
        path: '/interaction',
        builder: (_, state) =>
            InteractionPage(careMode: state.uri.queryParameters['care'] == '1'),
      ),
      GoRoute(
        path: '/events/notification/:id',
        builder: (_, state) =>
            EventNotificationPage(eventId: state.pathParameters['id']!),
      ),
      GoRoute(
        path: '/events/:id',
        builder: (_, state) =>
            EventDetailPage(eventId: state.pathParameters['id']!),
      ),
      GoRoute(path: '/today', builder: (_, _) => const TodayEventPage()),
      if (kDebugMode)
        GoRoute(
          path: '/dev/scene-preview',
          builder: (_, state) =>
              ScenePreviewPage.fromQuery(state.uri.queryParameters),
        ),
      if (kDebugMode)
        GoRoute(
          path: '/dev/dog-animation',
          builder: (_, state) =>
              DogAnimationShowcasePage.fromQuery(state.uri.queryParameters),
        ),
      if (kDebugMode)
        GoRoute(
          path: '/dev/cat-animation',
          builder: (_, state) =>
              CatAnimationShowcasePage.fromQuery(state.uri.queryParameters),
        ),
      GoRoute(path: '/settings', builder: (_, _) => const SettingsPage()),
    ],
  );

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    SystemChrome.setPreferredOrientations([DeviceOrientation.portraitUp]);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state != AppLifecycleState.resumed) return;
    final petNo = widget.services.auth.petNo;
    if (petNo != null) {
      widget.services.home.refresh(petNo);
      widget.services.chatPolicy.refresh(petNo);
      widget.services.profileOverview.load(petNo);
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    router.dispose();
    SystemChrome.setPreferredOrientations(DeviceOrientation.values);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => MultiProvider(
    providers: [
      Provider.value(value: widget.services),
      ChangeNotifierProvider<AuthState>.value(value: widget.services.auth),
      ChangeNotifierProvider<BootstrapState>.value(
        value: widget.services.bootstrap,
      ),
      ChangeNotifierProvider<PetState>.value(value: widget.services.pet),
      ChangeNotifierProvider<HomeState>.value(value: widget.services.home),
      ChangeNotifierProvider<ChatState>.value(value: widget.services.chat),
      ChangeNotifierProvider<ChatPolicyState>.value(
        value: widget.services.chatPolicy,
      ),
      ChangeNotifierProvider<DiaryState>.value(value: widget.services.diary),
      ChangeNotifierProvider<TimelineState>.value(
        value: widget.services.timeline,
      ),
      ChangeNotifierProvider<EventState>.value(value: widget.services.event),
      ChangeNotifierProvider<ProfileOverviewState>.value(
        value: widget.services.profileOverview,
      ),
      ChangeNotifierProvider<RelationshipState>.value(
        value: widget.services.relationship,
      ),
      ChangeNotifierProvider<OnboardingState>.value(
        value: widget.services.onboarding,
      ),
      ChangeNotifierProvider<PetAnimationController>.value(
        value: widget.services.petVisual,
      ),
    ],
    child: MaterialApp.router(
      title: 'VirtualAIPet',
      debugShowCheckedModeBanner: false,
      theme: buildAppTheme(),
      routerConfig: router,
    ),
  );
}

String _querySuffix(Map<String, String> query) {
  if (query.isEmpty) return '';
  return '?${Uri(queryParameters: query).query}';
}
