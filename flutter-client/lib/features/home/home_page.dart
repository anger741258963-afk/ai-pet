import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/formatters/app_date_formatter.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';
import '../../models/pet_type.dart';
import '../../services/app_services.dart';
import '../../pet/visual/dog_visual_state.dart';
import '../../pet/visual/cat_visual_state.dart';
import '../../pet/visual/care_presentation_result.dart';
import '../auth/auth_state.dart';
import '../chat/chat_policy_state.dart';
import '../chat/chat_state.dart';
import 'event_presentation.dart';
import 'home_content_resolver.dart';
import 'home_state.dart';
import 'scene_asset_registry.dart';

bool _isOuting(String status) => switch (status.trim().toUpperCase()) {
  'OUTING' || 'EXPLORING' || 'NORMAL_OUTING' => true,
  _ => false,
};

bool _canTouch(PetStateView petState, CareStateView? care) {
  if (care == null || !care.careAvailable || _isOuting(petState.status)) {
    return false;
  }
  return care.availableActions.contains('TOUCH_HEAD') ||
      care.availableActions.contains('TOUCH_CHEEK');
}

class HomePage extends StatefulWidget {
  const HomePage({super.key});

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> with WidgetsBindingObserver {
  static const _resolver = HomeContentResolver();
  _HomeChatFeedback? _chatFeedback;
  Timer? _replyRevealTimer;
  Timer? _careBubbleTimer;
  Timer? _careCooldownTimer;
  Timer? _homeSpeechTimer;
  int _homeSpeechGeneration = 0;
  String? _lastPresentedBubbleKey;
  int _visibleReplyLength = 0;
  String? _preloadedScene;
  String? _careSubmittingAction;
  CareVisualFeedback? _careFeedback;
  _HomePetBubble? _careBubble;
  final Map<String, DateTime> _careCooldowns = {};
  final Set<int> _seenInsightRequests = {};
  late final PetAnimationController _petVisual;
  GoRouter? _router;
  bool _homeRouteVisible = false;
  bool _routeRefreshScheduled = false;

  @override
  void initState() {
    super.initState();
    _petVisual = context.read<PetAnimationController>();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final router = GoRouter.of(context);
    if (_router != router) {
      _router?.routeInformationProvider.removeListener(_routeChanged);
      _router = router;
      _router!.routeInformationProvider.addListener(_routeChanged);
    }
    _routeChanged();
  }

  void _routeChanged() {
    if (!mounted || _router == null) return;
    final visible = _router!.routeInformationProvider.value.uri.path == '/home';
    if (!visible) {
      _homeRouteVisible = false;
      return;
    }
    if (_homeRouteVisible || _routeRefreshScheduled) return;
    _homeRouteVisible = true;
    _routeRefreshScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      _routeRefreshScheduled = false;
      if (mounted && _homeRouteVisible) await refresh();
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.addPostFrameCallback((_) => _stopReplyReveal());
    WidgetsBinding.instance.removeObserver(this);
    _router?.routeInformationProvider.removeListener(_routeChanged);
    _replyRevealTimer?.cancel();
    _careBubbleTimer?.cancel();
    _careCooldownTimer?.cancel();
    _homeSpeechTimer?.cancel();
    super.dispose();
  }

  @override
  void didChangeMetrics() {
    if (mounted) setState(() {});
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      refresh();
    } else {
      _completeReplyReveal();
    }
  }

  Future<void> refresh() async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo == null) return;
    await Future.wait([
      context.read<HomeState>().refresh(petNo),
      context.read<ChatState>().load(petNo),
      context.read<ChatPolicyState>().refresh(petNo),
    ]);
  }

  Future<bool> send(String value, {QuickQuestionPresentation? question}) async {
    final text = value.trim();
    final petNo = context.read<AuthState>().petNo;
    final chat = context.read<ChatState>();
    if (text.isEmpty || petNo == null || chat.sending) return false;
    _showChatFeedback(
      const _HomeChatFeedback(
        phase: _HomeChatFeedbackPhase.thinking,
        message: '我正在认真想怎么回答你…',
      ),
    );
    context.read<PetAnimationController>().showThinking();
    final success = await chat.send(
      petNo,
      text,
      source: question?.sourceType,
      eventRecordId: question?.eventRecordId,
    );
    if (!mounted) return success;
    if (success) {
      if (chat.safetyNotice case final notice?) {
        context.read<PetAnimationController>().showIdle();
        _showChatFeedback(
          _HomeChatFeedback(
            phase: _HomeChatFeedbackPhase.safety,
            message: notice.message,
          ),
        );
        return true;
      }
      final reply = chat.latestReply?.reply.trim() ?? '';
      _startReplyReveal(
        reply: reply.isEmpty ? '我已经收到你的话了。' : reply,
        identity: chat.latestReplyRequestId,
      );
      final result = chat.latestReply;
      final action = result?.suggestedAction?.trim().toUpperCase();
      final domainChanged =
          question?.eventRecordId != null ||
          result?.memoryCreated == true ||
          (action != null &&
              action.isNotEmpty &&
              action != 'IDLE' &&
              !action.startsWith('PROFILE_GENDER_CONFIRM:'));
      if (domainChanged) await context.read<HomeState>().refresh(petNo);
      return true;
    }
    context.read<PetAnimationController>().showSad();
    _showChatFeedback(
      _HomeChatFeedback(
        phase: _HomeChatFeedbackPhase.failed,
        message: chat.lastSendFailure?.message ?? '这句话暂时没有送达。',
      ),
    );
    return false;
  }

  void _showChatFeedback(_HomeChatFeedback feedback) {
    _replyRevealTimer?.cancel();
    if (feedback.phase != _HomeChatFeedbackPhase.reply) _stopReplyReveal();
    if (mounted) {
      setState(() {
        _chatFeedback = feedback;
        _visibleReplyLength = 0;
      });
    }
  }

  void _startReplyReveal({required String reply, String? identity}) {
    _replyRevealTimer?.cancel();
    _cancelHomeSpeech();
    if (!mounted) return;
    setState(() {
      _chatFeedback = _HomeChatFeedback(
        phase: _HomeChatFeedbackPhase.reply,
        message: reply,
        identity: identity,
      );
      _visibleReplyLength = reply.length.clamp(0, 2);
    });
    if (_speechCanReveal()) {
      context.read<PetAnimationController>().beginReplyReveal();
    }
    _replyRevealTimer = Timer.periodic(AppMotion.streamingStep, (_) {
      if (!mounted) return;
      final complete = _visibleReplyLength >= reply.length;
      if (complete) {
        _completeReplyReveal();
        return;
      }
      setState(
        () => _visibleReplyLength = (_visibleReplyLength + 2).clamp(
          0,
          reply.length,
        ),
      );
    });
  }

  void _completeReplyReveal() {
    final feedback = _chatFeedback;
    if (feedback?.phase != _HomeChatFeedbackPhase.reply) return;
    _replyRevealTimer?.cancel();
    if (!mounted) return;
    setState(() => _visibleReplyLength = feedback!.message.length);
    _restorePetVisual();
  }

  bool _speechCanReveal() {
    final source = context.read<HomeState>().snapshot?.source;
    if (source == null || _isOuting(source.status)) return false;
    final action = source.action.trim().toUpperCase();
    final status = source.status.trim().toUpperCase();
    return action != 'SLEEP' && status != 'SLEEPING';
  }

  void _stopReplyReveal() {
    _petVisual.endReplyReveal();
  }

  void _restorePetVisual() {
    final visual = context.read<PetAnimationController>();
    final source = context.read<HomeState>().snapshot?.source;
    final status = source?.status.trim().toUpperCase();
    if (source?.action.trim().toUpperCase() == 'SLEEP' ||
        status == 'SLEEPING') {
      visual.showSleeping();
    } else if (source != null && _isOuting(source.status)) {
      visual.showOuting();
    } else {
      visual.showIdle();
    }
  }

  void _openSpeech(HomePetSpeech speech) {
    final eventRecordId = speech.eventRecordId;
    if (eventRecordId == null) {
      context.go('/chat');
      return;
    }
    final sourceType = speech.sourceType == HomeSpeechSourceType.pendingAdvice
        ? 'EVENT_ADVICE'
        : 'EVENT_QUICK_QUESTION';
    context.go(
      Uri(
        path: '/chat',
        queryParameters: {
          'sourceType': sourceType,
          'eventRecordId': '$eventRecordId',
        },
      ).toString(),
    );
  }

  void _openQuestion(QuickQuestionPresentation question) {
    context.go(
      Uri(
        path: '/chat',
        queryParameters: {
          'draft': question.label,
          'sourceType': question.sourceType,
          'sourceId': ?question.sourceId,
          if (question.eventRecordId case final eventRecordId?)
            'eventRecordId': '$eventRecordId',
        },
      ).toString(),
    );
  }

  void _openInsight(HomeInsightView insight) {
    switch (insight.targetType) {
      case 'PET_PREFERENCES':
        context.push('/profile/pet/preferences');
      case 'RELATIONSHIP_GROWTH':
        context.push('/growth');
    }
  }

  void _markInsightSeen(String petNo, HomeInsightView insight) {
    if (!_seenInsightRequests.add(insight.id)) return;
    unawaited(
      context
          .read<HomeState>()
          .gateway
          .markInsightSeen(petNo, insight.id)
          .catchError((Object _) {
            _seenInsightRequests.remove(insight.id);
            return insight;
          }),
    );
  }

  Future<void> _openCareAction(String action) async {
    final petNo = context.read<AuthState>().petNo;
    final care = context.read<HomeState>().care;
    if (petNo == null ||
        care == null ||
        !care.careAvailable ||
        _careSubmittingAction != null) {
      return;
    }
    if (action == 'TOUCH') {
      final region = await showModalBottomSheet<String>(
        context: context,
        showDragHandle: true,
        builder: (_) => const _TouchRegionSheet(),
      );
      if (region == null || !mounted) return;
      await _submitCareAction(
        petNo: petNo,
        buttonAction: 'TOUCH',
        requestId: 'care-touch-${DateTime.now().microsecondsSinceEpoch}',
        actionType: 'TOUCH_$region',
      );
      return;
    }
    await _submitCareAction(
      petNo: petNo,
      buttonAction: action,
      requestId: 'care-${DateTime.now().microsecondsSinceEpoch}',
      actionType: action,
    );
  }

  Future<void> _submitCareAction({
    required String petNo,
    required String buttonAction,
    required String requestId,
    required String actionType,
  }) async {
    if (!mounted || _careSubmittingAction != null) return;
    setState(() => _careSubmittingAction = buttonAction);
    try {
      final result = await context.read<HomeState>().gateway.careAction(
        petNo,
        requestId: requestId,
        actionType: actionType,
      );
      if (!mounted) return;
      _rememberCareCooldown(buttonAction, result.cooldownUntil);
      await _playCareFeedback(result, petNo: petNo);
      if (!mounted) return;
      _showCareBubble(result.responseText);
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(const SnackBar(content: Text('这次互动暂时没有完成，请稍后再试。')));
      }
    } finally {
      if (mounted) setState(() => _careSubmittingAction = null);
    }
  }

  void _rememberCareCooldown(String action, DateTime? cooldownUntil) {
    if (cooldownUntil == null || !cooldownUntil.isAfter(DateTime.now())) return;
    setState(() => _careCooldowns[action] = cooldownUntil);
    _scheduleCareCooldownRefresh();
  }

  void _scheduleCareCooldownRefresh() {
    _careCooldownTimer?.cancel();
    final now = DateTime.now();
    _careCooldowns.removeWhere((_, until) => !until.isAfter(now));
    if (_careCooldowns.isEmpty) return;
    final next = _careCooldowns.values.reduce(
      (left, right) => left.isBefore(right) ? left : right,
    );
    _careCooldownTimer = Timer(next.difference(now), () {
      if (!mounted) return;
      setState(() {});
      _scheduleCareCooldownRefresh();
    });
  }

  Future<void> _playCareFeedback(
    CareActionView result, {
    required String petNo,
  }) async {
    final feedback = CareVisualFeedback.fromResult(result);
    setState(() => _careFeedback = feedback);
    if (feedback.isSoft) {
      unawaited(HapticFeedback.selectionClick());
    } else {
      unawaited(HapticFeedback.mediumImpact());
    }
    await Future.wait<void>([
      Future<void>.delayed(feedback.duration),
      _refreshAfterCare(petNo),
    ]);
    if (mounted && identical(_careFeedback, feedback)) {
      setState(() => _careFeedback = null);
    }
  }

  Future<void> _refreshAfterCare(String petNo) async {
    try {
      await context
          .read<HomeState>()
          .refresh(petNo)
          .timeout(const Duration(seconds: 4));
    } catch (_) {
      // The current snapshot remains the safe fallback if refresh fails.
    }
  }

  void _showCareBubble(String text) {
    final message = text.trim();
    if (message.isEmpty || !mounted) return;
    _careBubbleTimer?.cancel();
    final bubble = _HomePetBubble(
      source: PetBubbleSource.careFeedback,
      text: message,
      identity: DateTime.now().microsecondsSinceEpoch,
    );
    setState(() => _careBubble = bubble);
    _careBubbleTimer = Timer(const Duration(seconds: 4), () {
      if (!mounted || _careBubble?.identity != bubble.identity) return;
      setState(() => _careBubble = null);
    });
  }

  _HomePetBubble _bubbleFor(HomePetSpeech ambient) =>
      (ambient.sourceType == HomeSpeechSourceType.pendingAdvice ||
              ambient.sourceType == HomeSpeechSourceType.eventResult ||
              ambient.sourceType == HomeSpeechSourceType.proactiveMessage
          ? null
          : _careBubble) ??
      _HomePetBubble(
        source: switch (ambient.sourceType) {
          HomeSpeechSourceType.pendingAdvice ||
          HomeSpeechSourceType.eventResult ||
          HomeSpeechSourceType.proactiveMessage ||
          HomeSpeechSourceType.todayThought => PetBubbleSource.importantMessage,
          _ => PetBubbleSource.ambientStatus,
        },
        text: ambient.text,
      );

  void _queueAmbientSpeech(HomePetSpeech speech) {
    final key = speech.presentationKey;
    if (key == null ||
        key == _lastPresentedBubbleKey ||
        speech.sourceType == HomeSpeechSourceType.chatReply ||
        speech.sourceType == HomeSpeechSourceType.status) {
      return;
    }
    _lastPresentedBubbleKey = key;
    final generation = ++_homeSpeechGeneration;
    _homeSpeechTimer?.cancel();
    if (!_speechCanReveal()) return;
    _petVisual.beginReplyReveal();
    final codePoints = speech.text.runes.length;
    final duration = Duration(
      milliseconds: (900 + codePoints * 28).clamp(900, 2200),
    );
    _homeSpeechTimer = Timer(duration, () {
      if (!mounted || generation != _homeSpeechGeneration) return;
      _petVisual.endReplyReveal();
    });
  }

  void _cancelHomeSpeech() {
    _homeSpeechGeneration++;
    _homeSpeechTimer?.cancel();
    _homeSpeechTimer = null;
    _petVisual.endReplyReveal();
  }

  HomePetSpeech? _chatSpeech() {
    final feedback = _chatFeedback;
    if (feedback == null) return null;
    return switch (feedback.phase) {
      _HomeChatFeedbackPhase.thinking => HomePetSpeech(
        sourceType: HomeSpeechSourceType.status,
        text: feedback.message,
      ),
      _HomeChatFeedbackPhase.reply => HomePetSpeech(
        sourceType: HomeSpeechSourceType.chatReply,
        sourceId: feedback.identity,
        text: feedback.message.substring(0, _visibleReplyLength),
      ),
      _ => null,
    };
  }

  @override
  Widget build(BuildContext context) {
    final home = context.watch<HomeState>();
    final chat = context.watch<ChatState>();
    final policy = context.watch<ChatPolicyState>();
    final snapshot = home.snapshot;
    if (snapshot == null && home.error == null) {
      return const AppScaffold(body: LoadingState(message: '正在等它从门口跑来…'));
    }
    if (snapshot == null) {
      return AppScaffold(
        body: ErrorState(message: home.error ?? '首页暂时没有准备好', onRetry: refresh),
      );
    }
    final model = _resolver.resolve(
      snapshot,
      now: DateTime.now(),
      latestChatReply: _chatSpeech(),
      care: home.care,
    );
    final bubble = _bubbleFor(model.petSpeech);
    final insight = snapshot.source.latestInsight;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _queueAmbientSpeech(model.petSpeech);
    });
    final scene = SceneAssetRegistry.resolveProtocol(
      family: snapshot.source.scene?.family,
      timePeriod: snapshot.source.scene?.timePeriod,
      version: snapshot.source.scene?.version,
    );
    final petType = context.read<AppServices>().pet.pet?.petType ?? PetType.dog;
    final inlineError = switch (_chatFeedback?.phase) {
      _HomeChatFeedbackPhase.failed ||
      _HomeChatFeedbackPhase.safety => _chatFeedback?.message,
      _ => null,
    };
    _precacheNextScene(scene);

    return AppScaffold(
      bottomNavigationBar: _HomeChatDock(
        petName: snapshot.petName,
        questions: model.questionItems,
        // The nested home scaffold removes view insets from its body while it
        // reflows the fixed dock. Read the platform view directly so the
        // question rail still disappears whenever the software keyboard opens.
        keyboardOpen: View.of(context).viewInsets.bottom > 0,
        sending: chat.sending,
        maxMessageCodePoints: policy.maxMessageCodePoints,
        canSend: policy.canSend,
        showQuestions: model.questionItems.isNotEmpty,
        onQuestionTap: _openQuestion,
        disabledMessage:
            inlineError ??
            (policy.policy == null
                ? '聊天额度正在同步，请稍后再试。'
                : !policy.policy!.canSend
                ? '今天的聊天次数已经用完，明天再来和它聊聊吧。'
                : null),
        onSend: (text, [question]) => send(text, question: question),
      ),
      body: RefreshIndicator(
        onRefresh: refresh,
        child: _HomeExperienceBody(
          greeting: model.greeting,
          headline: model.headline,
          speech: bubble.text,
          environmentSummary: model.environmentSummary,
          onPetTap: () => _openCareAction('TOUCH'),
          petTapEnabled: _canTouch(snapshot.source, home.care),
          onSpeechTap: () => _openSpeech(model.petSpeech),
          scene: scene,
          petType: petType,
          petName: snapshot.petName,
          petState: snapshot.source,
          care: home.care,
          careSubmittingAction: _careSubmittingAction,
          careCooldowns: _careCooldowns,
          onCareAction: _openCareAction,
          careFeedback: _careFeedback,
          insight: insight,
          onInsightTap: insight == null ? null : () => _openInsight(insight),
          onInsightPresented: insight == null
              ? null
              : () => _markInsightSeen(snapshot.petNo, insight),
        ),
      ),
    );
  }

  void _precacheNextScene(SceneSpec current) {
    if (_preloadedScene == current.assetPath) return;
    _preloadedScene = current.assetPath;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final source = context.read<HomeState>().snapshot?.source.scene;
      if (source?.version != 1) return;
      final family = SceneAssetRegistry.family(source?.family);
      final period = SceneAssetRegistry.timePeriod(source?.timePeriod);
      final next = SceneAssetRegistry.resolve(
        family: family,
        timePeriod: SceneAssetRegistry.next(period),
      );
      final logicalWidth =
          (MediaQuery.sizeOf(context).width - AppSpacing.page * 2).clamp(
            1.0,
            720.0,
          );
      final cacheWidth = (logicalWidth * MediaQuery.devicePixelRatioOf(context))
          .round()
          .clamp(1, 1536)
          .toInt();
      precacheImage(
        SceneAssetRegistry.imageProvider(next, cacheWidth: cacheWidth),
        context,
      );
    });
  }
}

class _HomeHeader extends StatelessWidget {
  const _HomeHeader({required this.greeting, required this.headline});

  final String greeting;
  final String headline;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Text(greeting, style: Theme.of(context).textTheme.bodyMedium),
      const SizedBox(height: AppSpacing.xxs),
      Text(
        headline,
        key: const Key('home-headline'),
        maxLines: 2,
        overflow: TextOverflow.ellipsis,
        style: Theme.of(context).textTheme.headlineMedium,
      ),
    ],
  );
}

class _HomeExperienceBody extends StatelessWidget {
  const _HomeExperienceBody({
    required this.greeting,
    required this.headline,
    required this.speech,
    required this.environmentSummary,
    required this.onPetTap,
    required this.petTapEnabled,
    required this.onSpeechTap,
    required this.scene,
    required this.petType,
    required this.petName,
    required this.petState,
    required this.care,
    required this.careSubmittingAction,
    required this.careCooldowns,
    required this.onCareAction,
    required this.careFeedback,
    required this.insight,
    required this.onInsightTap,
    required this.onInsightPresented,
  });

  final String greeting;
  final String headline;
  final String speech;
  final String environmentSummary;
  final VoidCallback onPetTap;
  final bool petTapEnabled;
  final VoidCallback onSpeechTap;
  final SceneSpec scene;
  final PetType petType;
  final String petName;
  final PetStateView petState;
  final CareStateView? care;
  final String? careSubmittingAction;
  final Map<String, DateTime> careCooldowns;
  final ValueChanged<String> onCareAction;
  final CareVisualFeedback? careFeedback;
  final HomeInsightView? insight;
  final VoidCallback? onInsightTap;
  final VoidCallback? onInsightPresented;

  @override
  Widget build(BuildContext context) => CustomScrollView(
    key: const Key('home-scroll'),
    keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
    slivers: [
      SliverPadding(
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.page,
          AppSpacing.lg,
          AppSpacing.page,
          0,
        ),
        sliver: SliverToBoxAdapter(
          child: _HomeHeader(greeting: greeting, headline: headline),
        ),
      ),
      SliverPadding(
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.page,
          AppSpacing.md,
          AppSpacing.page,
          AppSpacing.xs,
        ),
        sliver: SliverToBoxAdapter(
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 720),
              child: PetHeroCard(
                key: const Key('pet-hero-card'),
                speech: speech,
                environmentSummary: environmentSummary,
                onPetTap: onPetTap,
                petTapEnabled: petTapEnabled,
                onSpeechTap: onSpeechTap,
                backgroundAssetPath: scene.assetPath,
                backgroundAlignment: scene.backgroundAlignment,
                petAnchor: scene.petAnchor,
                petWidthFactor: scene.petWidthFactor,
                dogVisibleHeightFactor: scene.dogVisibleHeightFactor,
                catVisibleHeightFactor: scene.catVisibleHeightFactor,
                petType: petType,
                speechBubbleAnchor: scene.speechBubbleAnchor,
                statusAnchor: scene.statusAnchor,
                petVisualScale: scene.petVisualScale,
                petVisualOffset: scene.petVisualOffset,
                petFeedbackScale: careFeedback?.petScale ?? 1,
                petFeedbackOffset: careFeedback?.petOffset ?? Offset.zero,
                dogVisualState: DogVisualStateResolver.resolve(
                  behavior: petState.action,
                  status: petState.status,
                  mood: petState.mood,
                  reactionAction: careFeedback?.actionType,
                  reactionCode: careFeedback?.reactionCode,
                  repeatStage: careFeedback?.repeatStage,
                  reactionEffective: careFeedback?.accepted ?? true,
                ),
                dogReactionIntensity:
                    careFeedback?.reactionIntensity ??
                    DogReactionIntensity.fresh,
                dogAmbientTone: switch (SceneAssetRegistry.timePeriod(
                  petState.scene?.timePeriod,
                )) {
                  SceneTimePeriod.morning => DogAmbientTone.morning,
                  SceneTimePeriod.day => DogAmbientTone.day,
                  SceneTimePeriod.sunset => DogAmbientTone.sunset,
                  SceneTimePeriod.night => DogAmbientTone.night,
                },
                catVisualState: CatVisualStateResolver.resolve(
                  behavior: petState.action,
                  status: petState.status,
                  mood: petState.mood,
                  reactionAction: careFeedback?.actionType,
                  reactionCode: careFeedback?.reactionCode,
                  repeatStage: careFeedback?.repeatStage,
                  reactionEffective: careFeedback?.accepted ?? true,
                ),
                catReactionIntensity: careFeedback?.repeatStage == 'SATURATED'
                    ? CatReactionIntensity.saturated
                    : careFeedback?.repeatStage == 'FAMILIAR'
                    ? CatReactionIntensity.familiar
                    : CatReactionIntensity.fresh,
                catAmbientTone: switch (SceneAssetRegistry.timePeriod(
                  petState.scene?.timePeriod,
                )) {
                  SceneTimePeriod.morning => CatAmbientTone.morning,
                  SceneTimePeriod.day => CatAmbientTone.day,
                  SceneTimePeriod.sunset => CatAmbientTone.sunset,
                  SceneTimePeriod.night => CatAmbientTone.night,
                },
                sceneOverlay: careFeedback == null
                    ? null
                    : CareSceneOverlay(
                        key: ValueKey(careFeedback),
                        feedback: careFeedback!,
                        petAnchor: scene.petAnchor,
                      ),
                hidePet: _isOuting(petState.status),
              ),
            ),
          ),
        ),
      ),
      SliverPadding(
        padding: const EdgeInsets.symmetric(horizontal: AppSpacing.page),
        sliver: SliverToBoxAdapter(
          child: _CarePanel(
            petName: petName,
            petState: petState,
            care: care,
            submittingAction: careSubmittingAction,
            cooldowns: careCooldowns,
            onAction: onCareAction,
          ),
        ),
      ),
      if (insight case final value?)
        SliverPadding(
          padding: const EdgeInsets.fromLTRB(
            AppSpacing.page,
            AppSpacing.md,
            AppSpacing.page,
            AppSpacing.sm,
          ),
          sliver: SliverToBoxAdapter(
            child: _HomeInsightRow(
              insight: value,
              onTap: onInsightTap,
              onPresented: onInsightPresented,
            ),
          ),
        ),
    ],
  );
}

class _HomeInsightRow extends StatelessWidget {
  const _HomeInsightRow({
    required this.insight,
    required this.onTap,
    required this.onPresented,
  });

  final HomeInsightView insight;
  final VoidCallback? onTap;
  final VoidCallback? onPresented;

  @override
  Widget build(BuildContext context) {
    WidgetsBinding.instance.addPostFrameCallback((_) => onPresented?.call());
    return Semantics(
      button: true,
      label: '${insight.title}，${insight.text}',
      child: InkWell(
        key: const Key('home-latest-insight'),
        onTap: onTap,
        borderRadius: BorderRadius.circular(AppRadii.medium),
        child: Padding(
          padding: const EdgeInsets.symmetric(
            horizontal: AppSpacing.xs,
            vertical: AppSpacing.sm,
          ),
          child: Row(
            children: [
              Icon(
                insight.type == 'PET_PREFERENCE' ||
                        insight.type == 'INTERACTION_HABIT'
                    ? Icons.auto_awesome_rounded
                    : Icons.favorite_outline_rounded,
                size: 20,
                color: AppColors.lavenderDark,
              ),
              const SizedBox(width: AppSpacing.sm),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      insight.title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    const SizedBox(height: AppSpacing.xxs),
                    Text(
                      insight.text,
                      key: const Key('home-latest-insight-text'),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                  ],
                ),
              ),
              const Icon(Icons.chevron_right_rounded, size: 20),
            ],
          ),
        ),
      ),
    );
  }
}

class _CarePanel extends StatelessWidget {
  const _CarePanel({
    required this.petName,
    required this.petState,
    required this.care,
    required this.submittingAction,
    required this.cooldowns,
    required this.onAction,
  });
  final String petName;
  final PetStateView petState;
  final CareStateView? care;
  final String? submittingAction;
  final Map<String, DateTime> cooldowns;
  final ValueChanged<String> onAction;

  static const _actions = [
    _CareActionSpec('FEED', '喂食', Icons.restaurant_rounded),
    _CareActionSpec('TOUCH', '摸摸', Icons.back_hand_rounded),
    _CareActionSpec('PLAY', '陪玩', Icons.sports_baseball_rounded),
    _CareActionSpec('KEEP_COMPANY', '陪它休息', Icons.bedtime_rounded),
  ];

  bool _enabled(_CareActionSpec action) {
    final value = care;
    if (value == null || !value.careAvailable || submittingAction != null) {
      return false;
    }
    if (cooldowns[action.type]?.isAfter(DateTime.now()) ?? false) return false;
    final available = value.availableActions;
    return action.type == 'TOUCH'
        ? available.contains('TOUCH_HEAD') || available.contains('TOUCH_CHEEK')
        : available.contains(action.type);
  }

  bool _recommended(_CareActionSpec action) {
    final recommended = care?.recommendedActions ?? const <String>[];
    return _enabled(action) &&
        (action.type == 'TOUCH'
            ? recommended.any((value) => value.startsWith('TOUCH_'))
            : recommended.contains(action.type));
  }

  String? get _statusMessage {
    if (!_isOuting(petState.status)) return null;
    final expected =
        care?.expectedReturnWallTime ?? petState.stateExpectedEndAt;
    if (expected == null) return '它正在外出，回来后就可以继续陪它了。';
    return '它正在外出，${AppDateFormatter.expectedReturn(expected, now: care?.expectedReturnReferenceTime)}。';
  }

  @override
  Widget build(BuildContext context) {
    return Semantics(
      container: true,
      label: '陪伴$petName的互动',
      child: Column(
        key: const Key('home-care-actions'),
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('想陪它做点什么？', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: AppSpacing.sm),
          GridView.count(
            key: const Key('home-care-grid'),
            shrinkWrap: true,
            physics: const NeverScrollableScrollPhysics(),
            crossAxisCount: 2,
            mainAxisSpacing: AppSpacing.xs,
            crossAxisSpacing: AppSpacing.xs,
            mainAxisExtent: 52,
            children: [
              for (final action in _actions)
                _CareActionButton(
                  action: action,
                  enabled: _enabled(action),
                  recommended: _recommended(action),
                  loading: submittingAction == action.type,
                  onPressed: () => onAction(action.type),
                ),
            ],
          ),
          if (_statusMessage case final message?) ...[
            const SizedBox(height: AppSpacing.xs),
            Text(
              message,
              key: const Key('home-care-status-message'),
              style: Theme.of(
                context,
              ).textTheme.bodySmall?.copyWith(color: AppColors.textSecondary),
            ),
          ],
        ],
      ),
    );
  }
}

class _CareActionSpec {
  const _CareActionSpec(this.type, this.label, this.icon);
  final String type;
  final String label;
  final IconData icon;
}

class _CareActionButton extends StatelessWidget {
  const _CareActionButton({
    required this.action,
    required this.enabled,
    required this.recommended,
    required this.loading,
    required this.onPressed,
  });

  final _CareActionSpec action;
  final bool enabled;
  final bool recommended;
  final bool loading;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) => Semantics(
    button: true,
    enabled: enabled,
    label: recommended ? '${action.label}，推荐' : action.label,
    child: OutlinedButton(
      key: Key('home-care-action-${action.type}'),
      onPressed: enabled ? onPressed : null,
      style: OutlinedButton.styleFrom(
        padding: const EdgeInsets.symmetric(horizontal: AppSpacing.sm),
        backgroundColor: recommended ? AppColors.lilac : AppColors.surface,
        side: BorderSide(
          color: recommended ? AppColors.lavender : AppColors.border,
        ),
      ),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          if (loading)
            SizedBox.square(
              key: Key('home-care-loading-${action.type}'),
              dimension: 16,
              child: const CircularProgressIndicator(strokeWidth: 2),
            )
          else
            Icon(action.icon, size: 18),
          const SizedBox(width: AppSpacing.xs),
          Flexible(
            child: Text(
              action.label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
            ),
          ),
          if (recommended) ...[
            const SizedBox(width: AppSpacing.xxs),
            Container(
              key: Key('home-care-recommended-${action.type}'),
              padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
              decoration: BoxDecoration(
                color: AppColors.lilacStrong,
                borderRadius: BorderRadius.circular(AppRadii.pill),
              ),
              child: Text(
                '推荐',
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: AppColors.lavenderDark,
                  fontSize: 9,
                ),
              ),
            ),
          ],
        ],
      ),
    ),
  );
}

class _TouchRegionSheet extends StatelessWidget {
  const _TouchRegionSheet();
  @override
  Widget build(BuildContext context) => SafeArea(
    child: Padding(
      padding: const EdgeInsets.all(AppSpacing.page),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('想摸哪里？', style: Theme.of(context).textTheme.titleLarge),
          const SizedBox(height: AppSpacing.md),
          ListTile(
            key: const Key('care-touch-head'),
            leading: const Icon(Icons.back_hand_outlined),
            title: const Text('摸摸头顶'),
            onTap: () => Navigator.pop(context, 'HEAD'),
          ),
          ListTile(
            key: const Key('care-touch-cheek'),
            leading: const Icon(Icons.favorite_outline),
            title: const Text('轻碰脸颊'),
            onTap: () => Navigator.pop(context, 'CHEEK'),
          ),
        ],
      ),
    ),
  );
}

/// Presentation-only mapping of stable care semantics to local Flutter effects.
class CareVisualFeedback {
  const CareVisualFeedback({
    required this.actionType,
    required this.reactionCode,
    required this.repeatStage,
    required this.duration,
    required this.petScale,
    required this.petOffset,
    required this.accepted,
  });

  factory CareVisualFeedback.fromResult(CareActionView result) {
    final accepted = CarePresentationResult.accepted(
      effective: result.effective,
      reactionCode: result.reactionCode,
      repeatStage: result.repeatStage,
    );
    final rejected = !accepted;
    final action = result.actionType;
    final familiar = result.repeatStage == 'FAMILIAR';
    final double normalScale = switch (action) {
      'TOUCH_HEAD' => .97,
      'TOUCH_CHEEK' => 1.015,
      'PLAY' => 1.05,
      'FEED' || 'KEEP_COMPANY' => 1.025,
      _ => 1,
    };
    final normalOffset = switch (action) {
      'TOUCH_HEAD' => const Offset(0, .035),
      'TOUCH_CHEEK' => const Offset(.045, 0),
      'FEED' => const Offset(0, .025),
      'PLAY' => const Offset(.02, .01),
      'KEEP_COMPANY' => const Offset(0, .018),
      _ => Offset.zero,
    };
    return CareVisualFeedback(
      actionType: action,
      reactionCode: result.reactionCode,
      repeatStage: result.repeatStage,
      duration: switch (action) {
        'PLAY' || 'KEEP_COMPANY' => const Duration(milliseconds: 2200),
        'FEED' => const Duration(milliseconds: 1800),
        _ => const Duration(milliseconds: 1100),
      },
      petScale: rejected
          ? .98
          : familiar
          ? 1 + (normalScale - 1) * .5
          : normalScale,
      petOffset: rejected
          ? const Offset(-.035, 0)
          : familiar
          ? normalOffset * .5
          : normalOffset,
      accepted: accepted,
    );
  }

  final String actionType;
  final String reactionCode;
  final String repeatStage;
  final Duration duration;
  final double petScale;
  final Offset petOffset;
  final bool accepted;

  bool get isRefusal => !accepted;
  DogReactionIntensity get reactionIntensity =>
      DogVisualStateResolver.intensity(repeatStage);
  bool get isFreshTouch =>
      !isRefusal &&
      repeatStage == 'FRESH' &&
      (actionType == 'TOUCH_HEAD' || actionType == 'TOUCH_CHEEK');
  bool get isSoft => isRefusal || repeatStage == 'FAMILIAR';
  bool get isFamiliar => repeatStage == 'FAMILIAR';
  bool get isCompanionship => actionType == 'KEEP_COMPANY' && !isRefusal;
  String get processLabel => switch (actionType) {
    'FEED' when reactionCode == 'ALREADY_SATISFIED' => '它轻轻摇了摇头…',
    'FEED' => '正在喂它吃一点东西…',
    'TOUCH_HEAD' => '轻轻摸摸它的头…',
    'TOUCH_CHEEK' => '轻轻摸摸它的脸颊…',
    'PLAY' when isRefusal => '它想先休息一下…',
    'PLAY' => '正在陪它玩一会儿…',
    'KEEP_COMPANY' when isRefusal => '它想先按自己的节奏休息…',
    'KEEP_COMPANY' => '安静地陪着它…',
    _ => '它收到了你的心意…',
  };
}

class CareSceneOverlay extends StatefulWidget {
  const CareSceneOverlay({
    super.key,
    required this.feedback,
    required this.petAnchor,
  });
  final CareVisualFeedback feedback;
  final Alignment petAnchor;

  @override
  State<CareSceneOverlay> createState() => _CareSceneOverlayState();
}

class _CareSceneOverlayState extends State<CareSceneOverlay>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller;

  @override
  void initState() {
    super.initState();
    _controller = AnimationController(
      vsync: this,
      duration: widget.feedback.duration,
    )..forward();
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => ExcludeSemantics(
    child: AnimatedBuilder(
      animation: _controller,
      builder: (context, _) {
        final progress = _controller.value;
        final pulse = math.sin(progress * math.pi).clamp(0.0, 1.0);
        final feedback = widget.feedback;
        final intensity = feedback.isFamiliar ? .55 : 1.0;
        return Stack(
          key: Key(
            'care-feedback-${feedback.actionType}-${feedback.reactionCode}',
          ),
          fit: StackFit.expand,
          children: [
            if (feedback.isCompanionship)
              ColoredBox(
                key: const Key('care-feedback-company-dim'),
                color: Colors.black.withValues(alpha: .16 * pulse * intensity),
              ),
            if (feedback.isCompanionship)
              Align(
                alignment: widget.petAnchor,
                child: Container(
                  key: const Key('care-feedback-company-glow'),
                  width: 120 + 36 * pulse * intensity,
                  height: 120 + 36 * pulse * intensity,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: AppColors.lilac.withValues(
                      alpha: .10 * pulse * intensity,
                    ),
                    boxShadow: [
                      BoxShadow(
                        color: AppColors.lilacStrong.withValues(
                          alpha: .42 * pulse * intensity,
                        ),
                        blurRadius: 28,
                        spreadRadius: 10,
                      ),
                    ],
                  ),
                ),
              ),
            if (feedback.actionType == 'FEED')
              _effectIcon(
                alignment: Alignment(
                  widget.petAnchor.x,
                  widget.petAnchor.y + .43,
                ),
                key: const Key('care-feedback-feed-icon'),
                icon: feedback.isRefusal
                    ? Icons.restaurant_outlined
                    : Icons.ramen_dining_outlined,
                color: feedback.isRefusal
                    ? AppColors.textSecondary
                    : AppColors.lilacStrong,
                offset: Offset(0, -12 * pulse * intensity),
                opacity: pulse,
                size: 32 * intensity,
              ),
            if (feedback.actionType == 'PLAY')
              _effectIcon(
                alignment: Alignment(
                  widget.petAnchor.x + .28,
                  widget.petAnchor.y,
                ),
                key: const Key('care-feedback-play-icon'),
                icon: feedback.isRefusal
                    ? Icons.bedtime_outlined
                    : Icons.sports_baseball_outlined,
                color: feedback.isRefusal
                    ? AppColors.textSecondary
                    : AppColors.lilacStrong,
                offset: Offset(
                  math.sin(progress * math.pi * 4) * 14 * intensity,
                  -10 * pulse * intensity,
                ),
                opacity: pulse,
                size: 32 * intensity,
              ),
            if (feedback.isFreshTouch) ...[
              _effectIcon(
                alignment: Alignment(
                  widget.petAnchor.x - .06,
                  widget.petAnchor.y - .33,
                ),
                key: const Key('care-feedback-heart-primary'),
                icon: Icons.favorite,
                color: Colors.pinkAccent,
                offset: Offset(-8 * pulse, -18 * pulse),
                opacity: pulse,
                size: 23,
              ),
              _effectIcon(
                alignment: Alignment(
                  widget.petAnchor.x + .14,
                  widget.petAnchor.y - .2,
                ),
                key: const Key('care-feedback-heart-secondary'),
                icon: Icons.favorite,
                color: Colors.pinkAccent,
                offset: Offset(10 * pulse, -28 * pulse),
                opacity: pulse * .84,
                size: 17,
              ),
            ],
            if (feedback.isRefusal &&
                (feedback.actionType == 'TOUCH_HEAD' ||
                    feedback.actionType == 'TOUCH_CHEEK' ||
                    feedback.actionType == 'KEEP_COMPANY'))
              _effectIcon(
                alignment: Alignment(
                  widget.petAnchor.x + .12,
                  widget.petAnchor.y - .23,
                ),
                key: const Key('care-feedback-rest-icon'),
                icon: Icons.nights_stay_outlined,
                color: AppColors.textSecondary,
                offset: Offset(8 * pulse, -8 * pulse),
                opacity: pulse,
                size: 22,
              ),
            Align(
              alignment: const Alignment(0, -.76),
              child: Opacity(
                opacity: pulse,
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    color: Colors.black.withValues(alpha: .46),
                    borderRadius: BorderRadius.circular(AppRadii.pill),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: AppSpacing.sm,
                      vertical: AppSpacing.xxs,
                    ),
                    child: Text(
                      feedback.processLabel,
                      style: Theme.of(
                        context,
                      ).textTheme.labelMedium?.copyWith(color: Colors.white),
                    ),
                  ),
                ),
              ),
            ),
          ],
        );
      },
    ),
  );

  Widget _effectIcon({
    required Alignment alignment,
    Key? key,
    required IconData icon,
    required Color color,
    required Offset offset,
    required double opacity,
    double size = 32,
  }) => Align(
    alignment: alignment,
    child: Opacity(
      key: key,
      opacity: opacity,
      child: Transform.translate(
        offset: offset,
        child: Icon(icon, color: color, size: size),
      ),
    ),
  );
}

class _HomeChatDock extends StatelessWidget {
  const _HomeChatDock({
    required this.petName,
    required this.questions,
    required this.keyboardOpen,
    required this.sending,
    required this.maxMessageCodePoints,
    required this.canSend,
    required this.showQuestions,
    required this.onQuestionTap,
    required this.onSend,
    this.disabledMessage,
  });
  final String petName;
  final List<QuickQuestionPresentation> questions;
  final bool keyboardOpen;
  final bool sending;
  final int? maxMessageCodePoints;
  final bool canSend;
  final bool showQuestions;
  final ValueChanged<QuickQuestionPresentation> onQuestionTap;
  final String? disabledMessage;
  final Future<bool> Function(
    String text, [
    QuickQuestionPresentation? question,
  ])
  onSend;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: const BoxDecoration(
        color: AppColors.surface,
        border: Border(top: BorderSide(color: AppColors.outline)),
      ),
      child: SafeArea(
        key: const Key('home-fixed-chat-dock'),
        top: false,
        bottom: false,
        minimum: const EdgeInsets.fromLTRB(
          AppSpacing.page,
          AppSpacing.xs,
          AppSpacing.page,
          AppSpacing.sm,
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (showQuestions && !keyboardOpen && questions.isNotEmpty) ...[
              SizedBox(
                height: AppSizes.quickQuestionRail,
                child: ListView.separated(
                  key: const Key('home-fixed-quick-questions'),
                  scrollDirection: Axis.horizontal,
                  itemCount: questions.take(2).length,
                  separatorBuilder: (_, _) =>
                      const SizedBox(width: AppSpacing.xs),
                  itemBuilder: (context, index) => QuickQuestionChip(
                    label: questions[index].label,
                    onTap: sending || !canSend
                        ? null
                        : () => onQuestionTap(questions[index]),
                  ),
                ),
              ),
              const SizedBox(height: AppSpacing.xs),
            ],
            CompactChatLauncher(
              key: const Key('home-fixed-chat-composer'),
              petName: petName,
              sending: sending,
              maxMessageCodePoints: maxMessageCodePoints,
              canSend: canSend,
              disabledMessage: disabledMessage,
              alwaysExpanded: true,
              onSend: (text) => onSend(text),
            ),
          ],
        ),
      ),
    );
  }
}

enum _HomeChatFeedbackPhase { thinking, reply, failed, safety }

enum PetBubbleSource { careFeedback, importantMessage, ambientStatus }

class _HomePetBubble {
  const _HomePetBubble({
    required this.source,
    required this.text,
    this.identity,
  });

  final PetBubbleSource source;
  final String text;
  final int? identity;
}

class _HomeChatFeedback {
  const _HomeChatFeedback({
    required this.phase,
    required this.message,
    this.identity,
  });
  final _HomeChatFeedbackPhase phase;
  final String message;
  final String? identity;
}
