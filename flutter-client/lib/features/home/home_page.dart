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
import '../auth/auth_state.dart';
import '../chat/chat_policy_state.dart';
import '../chat/chat_state.dart';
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
  int _visibleReplyLength = 0;
  String? _preloadedScene;
  String? _careSubmittingAction;
  bool _recallingOuting = false;
  CareVisualFeedback? _careFeedback;
  _HomePetBubble? _careBubble;
  final Map<String, DateTime> _careCooldowns = {};

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _replyRevealTimer?.cancel();
    _careBubbleTimer?.cancel();
    _careCooldownTimer?.cancel();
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

  Future<void> _recallNormalOuting() async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo == null || _recallingOuting) return;
    setState(() => _recallingOuting = true);
    final restored = await context.read<HomeState>().recallNormalOuting(petNo);
    if (!mounted) return;
    setState(() => _recallingOuting = false);
    if (!restored) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(const SnackBar(content: Text('暂时没能叫它回家，请再试一次。')));
      return;
    }
    context.read<PetAnimationController>().showHappy();
    await Future.wait([
      context.read<ChatPolicyState>().refresh(petNo),
      context.read<ChatState>().load(petNo),
    ]);
  }

  Future<bool> send(String value) async {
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
    final success = await chat.send(petNo, text);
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
      context.read<PetAnimationController>().showTalking();
      final reply = chat.latestReply?.reply.trim() ?? '';
      _startReplyReveal(
        reply: reply.isEmpty ? '我已经收到你的话了。' : reply,
        identity: chat.latestReplyRequestId,
      );
      await context.read<HomeState>().refresh(petNo);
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
    if (mounted) {
      setState(() {
        _chatFeedback = feedback;
        _visibleReplyLength = 0;
      });
    }
  }

  void _startReplyReveal({required String reply, String? identity}) {
    _replyRevealTimer?.cancel();
    if (!mounted) return;
    setState(() {
      _chatFeedback = _HomeChatFeedback(
        phase: _HomeChatFeedbackPhase.reply,
        message: reply,
        identity: identity,
      );
      _visibleReplyLength = reply.length.clamp(0, 2);
    });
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
    context.read<PetAnimationController>().showHappy();
  }

  void _openPrimary(HomePrimaryContent primary) {
    switch (primary.kind) {
      case HomePrimaryKind.pendingAdvice:
        final eventId = primary.eventRecordId;
        context.push(eventId == null ? '/today' : '/events/$eventId');
      case HomePrimaryKind.eventResult || HomePrimaryKind.proactiveMessage:
        if (primary.actionLabel == '去互动') {
          context.push('/interaction');
        } else if (primary.sharedMemoryId case final memoryId?) {
          context.push('/memories/$memoryId');
        } else {
          context.go('/chat');
        }
    }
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
      await _playCareFeedback(result);
      if (!mounted) return;
      _showCareBubble(result.responseText);
      await context.read<HomeState>().refresh(petNo);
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

  Future<void> _playCareFeedback(CareActionView result) async {
    final feedback = CareVisualFeedback.fromResult(result);
    setState(() => _careFeedback = feedback);
    if (feedback.isSoft) {
      unawaited(HapticFeedback.selectionClick());
    } else {
      unawaited(HapticFeedback.mediumImpact());
    }
    await Future<void>.delayed(feedback.duration);
    if (mounted && identical(_careFeedback, feedback)) {
      setState(() => _careFeedback = null);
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
      _careBubble ??
      _HomePetBubble(
        source: switch (ambient.sourceType) {
          HomeSpeechSourceType.pendingAdvice ||
          HomeSpeechSourceType.proactiveMessage ||
          HomeSpeechSourceType.todayThought => PetBubbleSource.importantMessage,
          _ => PetBubbleSource.ambientStatus,
        },
        text: ambient.text,
      );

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
    final primary = model.primary;
    final bubble = _bubbleFor(model.petSpeech);
    final scene = SceneAssetRegistry.resolveProtocol(
      family: snapshot.source.scene?.family,
      timePeriod: snapshot.source.scene?.timePeriod,
      version: snapshot.source.scene?.version,
    );
    final inlineError = switch (_chatFeedback?.phase) {
      _HomeChatFeedbackPhase.failed ||
      _HomeChatFeedbackPhase.safety => _chatFeedback?.message,
      _ => null,
    };
    _precacheNextScene(scene);

    return AppScaffold(
      bottomNavigationBar: _HomeChatDock(
        petName: snapshot.petName,
        questions: model.questions,
        // The nested home scaffold removes view insets from its body while it
        // reflows the fixed dock. Read the platform view directly so the
        // question rail still disappears whenever the software keyboard opens.
        keyboardOpen: View.of(context).viewInsets.bottom > 0,
        sending: chat.sending,
        maxMessageCodePoints: policy.maxMessageCodePoints,
        canSend: policy.canSend,
        showQuestions: primary != null,
        disabledMessage:
            inlineError ??
            (policy.policy == null
                ? '聊天额度正在同步，请稍后再试。'
                : !policy.policy!.canSend
                ? '今天的聊天次数已经用完，明天再来和它聊聊吧。'
                : null),
        onSend: send,
      ),
      body: RefreshIndicator(
        onRefresh: refresh,
        child: primary == null
            ? _QuietHomeBody(
                greeting: model.greeting,
                headline: model.headline,
                speech: bubble.text,
                environmentSummary: model.environmentSummary,
                onPetTap: () => _openCareAction('TOUCH'),
                petTapEnabled: _canTouch(snapshot.source, home.care),
                onSpeechTap: () => context.go('/chat'),
                scene: scene,
                petName: snapshot.petName,
                petState: snapshot.source,
                care: home.care,
                careSubmittingAction: _careSubmittingAction,
                careCooldowns: _careCooldowns,
                onCareAction: _openCareAction,
                careFeedback: _careFeedback,
                recallingOuting: _recallingOuting,
                onRecallOuting: _recallNormalOuting,
                onReturnDue: refresh,
              )
            : ListView(
                key: const Key('home-scroll'),
                keyboardDismissBehavior:
                    ScrollViewKeyboardDismissBehavior.onDrag,
                padding: const EdgeInsets.fromLTRB(
                  AppSpacing.page,
                  AppSpacing.lg,
                  AppSpacing.page,
                  AppSpacing.xl,
                ),
                children: [
                  _HomeHeader(
                    greeting: model.greeting,
                    headline: model.headline,
                  ),
                  const SizedBox(height: AppSpacing.md),
                  Center(
                    child: ConstrainedBox(
                      constraints: const BoxConstraints(maxWidth: 720),
                      child: PetHeroCard(
                        key: const Key('pet-hero-card'),
                        speech: bubble.text,
                        environmentSummary: model.environmentSummary,
                        onPetTap: () => _openCareAction('TOUCH'),
                        petTapEnabled: _canTouch(snapshot.source, home.care),
                        onSpeechTap: () => context.go('/chat'),
                        backgroundAssetPath: scene.assetPath,
                        backgroundAlignment: scene.backgroundAlignment,
                        petAnchor: scene.petAnchor,
                        petWidthFactor: scene.petWidthFactor,
                        speechBubbleAnchor: scene.speechBubbleAnchor,
                        statusAnchor: scene.statusAnchor,
                        petVisualScale: scene.petVisualScale,
                        petVisualOffset: scene.petVisualOffset,
                        petFeedbackScale: _careFeedback?.petScale ?? 1,
                        petFeedbackOffset:
                            _careFeedback?.petOffset ?? Offset.zero,
                        sceneOverlay: _careFeedback == null
                            ? null
                            : CareSceneOverlay(
                                key: ValueKey(_careFeedback),
                                feedback: _careFeedback!,
                                petAnchor: scene.petAnchor,
                              ),
                        hidePet: _isOuting(snapshot.source.status),
                      ),
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  _PrimaryHomeContent(
                    primary: primary,
                    onTap: () => _openPrimary(primary),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  _CarePanel(
                    petName: snapshot.petName,
                    petState: snapshot.source,
                    care: home.care,
                    submittingAction: _careSubmittingAction,
                    cooldowns: _careCooldowns,
                    onAction: _openCareAction,
                    onRecall: _recallNormalOuting,
                    recalling: _recallingOuting,
                    onReturnDue: refresh,
                  ),
                ],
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

class _QuietHomeBody extends StatelessWidget {
  const _QuietHomeBody({
    required this.greeting,
    required this.headline,
    required this.speech,
    required this.environmentSummary,
    required this.onPetTap,
    required this.petTapEnabled,
    required this.onSpeechTap,
    required this.scene,
    required this.petName,
    required this.petState,
    required this.care,
    required this.careSubmittingAction,
    required this.careCooldowns,
    required this.onCareAction,
    required this.careFeedback,
    required this.recallingOuting,
    required this.onRecallOuting,
    required this.onReturnDue,
  });

  final String greeting;
  final String headline;
  final String speech;
  final String environmentSummary;
  final VoidCallback onPetTap;
  final bool petTapEnabled;
  final VoidCallback onSpeechTap;
  final SceneSpec scene;
  final String petName;
  final PetStateView petState;
  final CareStateView? care;
  final String? careSubmittingAction;
  final Map<String, DateTime> careCooldowns;
  final ValueChanged<String> onCareAction;
  final CareVisualFeedback? careFeedback;
  final bool recallingOuting;
  final Future<void> Function() onRecallOuting;
  final Future<void> Function() onReturnDue;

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
                speechBubbleAnchor: scene.speechBubbleAnchor,
                statusAnchor: scene.statusAnchor,
                petVisualScale: scene.petVisualScale,
                petVisualOffset: scene.petVisualOffset,
                petFeedbackScale: careFeedback?.petScale ?? 1,
                petFeedbackOffset: careFeedback?.petOffset ?? Offset.zero,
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
            onRecall: onRecallOuting,
            recalling: recallingOuting,
            onReturnDue: onReturnDue,
          ),
        ),
      ),
    ],
  );
}

class _CarePanel extends StatelessWidget {
  const _CarePanel({
    required this.petName,
    required this.petState,
    required this.care,
    required this.submittingAction,
    required this.cooldowns,
    required this.onAction,
    required this.onRecall,
    required this.recalling,
    required this.onReturnDue,
  });
  final String petName;
  final PetStateView petState;
  final CareStateView? care;
  final String? submittingAction;
  final Map<String, DateTime> cooldowns;
  final ValueChanged<String> onAction;
  final Future<void> Function() onRecall;
  final bool recalling;
  final Future<void> Function() onReturnDue;
  String get need => switch (care?.currentNeed) {
    'HUNGRY' => '有些饿了',
    'WANTS_PLAY' => '想玩一会儿',
    'WANTS_COMPANY' => '想要陪伴',
    'TIRED' => '想休息一下',
    _ => '它现在很自在',
  };
  List<String> get actions {
    final state = care;
    if (state == null || !state.careAvailable || isOuting) return const [];
    final available = state.availableActions.toSet();
    final values = state.recommendedActions.toSet();
    final candidates = const ['FEED', 'TOUCH', 'PLAY', 'KEEP_COMPANY'].where((
      action,
    ) {
      if (isSleeping && action != 'TOUCH' && action != 'KEEP_COMPANY') {
        return false;
      }
      return action == 'TOUCH'
          ? available.contains('TOUCH_HEAD') ||
                available.contains('TOUCH_CHEEK')
          : available.contains(action);
    }).toList();
    bool isRecommended(String action) => action == 'TOUCH'
        ? values.contains('TOUCH_HEAD') || values.contains('TOUCH_CHEEK')
        : values.contains(action);
    return [
      ...candidates.where(isRecommended),
      ...candidates.where((action) => !isRecommended(action)),
    ];
  }

  bool recommended(String action) {
    final values = care?.recommendedActions.toSet() ?? const <String>{};
    return action == 'TOUCH'
        ? values.contains('TOUCH_HEAD') || values.contains('TOUCH_CHEEK')
        : values.contains(action);
  }

  bool get isOuting => switch (petState.status.trim().toUpperCase()) {
    'OUTING' || 'EXPLORING' || 'NORMAL_OUTING' => true,
    _ => false,
  };

  bool get isNormalOuting =>
      petState.status.trim().toUpperCase() == 'NORMAL_OUTING';

  bool get isSleeping {
    final status = petState.status.trim().toUpperCase();
    final action = petState.action.trim().toUpperCase();
    return status == 'RESTING' ||
        status == 'SLEEPING' ||
        action == 'SLEEP' ||
        action == 'SLEEPING';
  }

  @override
  Widget build(BuildContext context) {
    if (isOuting) {
      if (isNormalOuting) {
        return _NormalOutingCard(
          expectedReturnAt:
              petState.stateExpectedEndAt ?? care?.expectedReturnWallTime,
          recalling: recalling,
          onRecall: onRecall,
          onReturnDue: onReturnDue,
        );
      }
      return _StoryOutingCard(
        expectedReturnAt:
            petState.stateExpectedEndAt ?? care?.expectedReturnWallTime,
        onReturnDue: onReturnDue,
      );
    }
    return AppCard(
      key: const Key('home-care-panel'),
      padding: const EdgeInsets.all(AppSpacing.md),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('日常状态', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: AppSpacing.xs),
          Text('心情：${care == null ? '同步中' : '平静'}'),
          Text(care?.currentNeed == 'NONE' ? '当前状态：$need' : '当前需要：$need'),
          if (care?.careAvailable == true) ...[
            const SizedBox(height: AppSpacing.sm),
            Text(
              care!.recommendedActions.isNotEmpty ? '推荐你：' : '想陪它做点什么？',
              style: Theme.of(context).textTheme.titleSmall,
            ),
            const SizedBox(height: AppSpacing.xs),
            GridView.count(
              key: const Key('home-care-actions'),
              shrinkWrap: true,
              physics: const NeverScrollableScrollPhysics(),
              crossAxisCount: 2,
              childAspectRatio: 2.8,
              mainAxisSpacing: AppSpacing.xs,
              crossAxisSpacing: AppSpacing.xs,
              children: actions
                  .map(
                    (action) => _CareActionButton(
                      action: action,
                      recommended: recommended(action),
                      submittingAction: submittingAction,
                      cooldownUntil: cooldowns[action],
                      onTap: () => onAction(action),
                    ),
                  )
                  .toList(),
            ),
          ] else if (care != null) ...[
            const SizedBox(height: AppSpacing.sm),
            const Text('它现在不方便互动，等它回来再试。'),
          ],
        ],
      ),
    );
  }

  static String label(String a) {
    if (a == 'TOUCH') return '摸摸';
    return switch (a) {
      'FEED' => '喂食',
      'PLAY' => '陪玩',
      'KEEP_COMPANY' => '陪它休息',
      _ => a,
    };
  }
}

class _NormalOutingCard extends StatelessWidget {
  const _NormalOutingCard({
    required this.expectedReturnAt,
    required this.recalling,
    required this.onRecall,
    required this.onReturnDue,
  });

  final DateTime? expectedReturnAt;
  final bool recalling;
  final Future<void> Function() onRecall;
  final Future<void> Function() onReturnDue;

  @override
  Widget build(BuildContext context) {
    return AppCard(
      key: const Key('home-normal-outing-card'),
      padding: const EdgeInsets.all(AppSpacing.md),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Text('宠物去外面转转啦', style: Theme.of(context).textTheme.titleMedium),
              const Spacer(),
              const Icon(Icons.directions_walk_rounded, size: 18),
            ],
          ),
          const SizedBox(height: AppSpacing.sm),
          _OutingCountdownText(
            expectedReturnAt: expectedReturnAt,
            normal: true,
            textKey: const Key('home-normal-outing-countdown'),
            onReturnDue: onReturnDue,
          ),
          const SizedBox(height: AppSpacing.sm),
          PrimaryButton(
            key: const Key('home-outing-recall-button'),
            label: '叫它回家',
            loading: recalling,
            onPressed: recalling ? null : onRecall,
          ),
        ],
      ),
    );
  }
}

class _StoryOutingCard extends StatelessWidget {
  const _StoryOutingCard({
    required this.expectedReturnAt,
    required this.onReturnDue,
  });

  final DateTime? expectedReturnAt;
  final Future<void> Function() onReturnDue;

  @override
  Widget build(BuildContext context) => AppCard(
    key: const Key('home-outing-care-card'),
    padding: const EdgeInsets.all(AppSpacing.md),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Text('外出中', style: Theme.of(context).textTheme.titleMedium),
            const Spacer(),
            const Icon(Icons.nightlight_round, size: 18),
          ],
        ),
        const SizedBox(height: AppSpacing.sm),
        _OutingCountdownText(
          expectedReturnAt: expectedReturnAt,
          onReturnDue: onReturnDue,
        ),
        const SizedBox(height: AppSpacing.xs),
        const Text('回来后再陪陪它吧。'),
      ],
    ),
  );
}

class _OutingCountdownText extends StatefulWidget {
  const _OutingCountdownText({
    required this.expectedReturnAt,
    this.normal = false,
    this.onReturnDue,
    this.textKey,
  });

  final DateTime? expectedReturnAt;
  final bool normal;
  final Future<void> Function()? onReturnDue;
  final Key? textKey;

  @override
  State<_OutingCountdownText> createState() => _OutingCountdownTextState();
}

class _OutingCountdownTextState extends State<_OutingCountdownText> {
  Timer? _ticker;
  bool _returnRefreshRequested = false;

  @override
  void initState() {
    super.initState();
    _ticker = Timer.periodic(const Duration(seconds: 1), (_) => _tick());
  }

  @override
  void didUpdateWidget(covariant _OutingCountdownText oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.expectedReturnAt != widget.expectedReturnAt) {
      _returnRefreshRequested = false;
    }
  }

  void _tick() {
    if (!mounted) return;
    if (_remainingSeconds == 0 &&
        !_returnRefreshRequested &&
        widget.expectedReturnAt != null) {
      _returnRefreshRequested = true;
      final callback = widget.onReturnDue;
      if (callback != null) unawaited(callback());
    }
    setState(() {});
  }

  int get _remainingSeconds {
    final expected = widget.expectedReturnAt;
    if (expected == null) return 0;
    return expected.difference(DateTime.now()).inSeconds.clamp(0, 9999).toInt();
  }

  @override
  void dispose() {
    _ticker?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final expected = widget.expectedReturnAt;
    final seconds = _remainingSeconds;
    final label = expected == null
        ? '它还没有确定什么时候回来，有计划后会告诉你。'
        : seconds == 0
        ? '正在确认它是否回来了…'
        : widget.normal
        ? '大约 $seconds 秒后回来'
        : '预计 ${AppDateFormatter.expectedReturn(expected, now: DateTime.now())}（约 $seconds 秒）';
    return Text(label, key: widget.textKey);
  }
}

class _CareActionButton extends StatelessWidget {
  const _CareActionButton({
    required this.action,
    required this.recommended,
    required this.submittingAction,
    required this.cooldownUntil,
    required this.onTap,
  });
  final String action;
  final bool recommended;
  final String? submittingAction;
  final DateTime? cooldownUntil;
  final VoidCallback onTap;

  IconData get icon => switch (action) {
    'FEED' => Icons.restaurant_outlined,
    'TOUCH' => Icons.back_hand_outlined,
    'PLAY' => Icons.sports_esports_outlined,
    _ => Icons.favorite_border,
  };

  @override
  Widget build(BuildContext context) {
    final loading = submittingAction == action;
    final cooling = cooldownUntil?.isAfter(DateTime.now()) ?? false;
    final disabled = submittingAction != null || cooling;
    final radius = BorderRadius.circular(16);
    return Material(
      color: recommended ? AppColors.lilac : AppColors.paper,
      shape: RoundedRectangleBorder(
        borderRadius: radius,
        side: BorderSide(
          color: recommended ? AppColors.lilacStrong : AppColors.lilac,
        ),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        key: Key('home-care-action-$action'),
        borderRadius: radius,
        onTap: disabled ? null : onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: AppSpacing.sm),
          child: Row(
            children: [
              Icon(icon, size: AppSizes.actionIcon),
              const SizedBox(width: AppSpacing.xs),
              Expanded(child: Text(_CarePanel.label(action))),
              if (cooling)
                Text(
                  '稍后再试',
                  key: Key('home-care-cooldown-$action'),
                  style: Theme.of(context).textTheme.labelSmall,
                )
              else if (recommended)
                Text('推荐', style: Theme.of(context).textTheme.labelSmall),
              if (loading)
                SizedBox(
                  key: Key('home-care-loading-$action'),
                  width: 14,
                  height: 14,
                  child: CircularProgressIndicator(strokeWidth: 2),
                ),
            ],
          ),
        ),
      ),
    );
  }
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
            title: const Text('摸摸头'),
            onTap: () => Navigator.pop(context, 'HEAD'),
          ),
          ListTile(
            key: const Key('care-touch-cheek'),
            leading: const Icon(Icons.favorite_outline),
            title: const Text('摸摸脸颊'),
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
  });

  factory CareVisualFeedback.fromResult(CareActionView result) {
    final rejected = const {
      'SATURATED',
      'ALREADY_SATISFIED',
      'TIRED',
      'SLEEPY',
      'SENSITIVE',
    }.contains(result.reactionCode);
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
    );
  }

  final String actionType;
  final String reactionCode;
  final String repeatStage;
  final Duration duration;
  final double petScale;
  final Offset petOffset;

  bool get isRefusal => const {
    'SATURATED',
    'ALREADY_SATISFIED',
    'TIRED',
    'SLEEPY',
    'SENSITIVE',
  }.contains(reactionCode);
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

class _PrimaryHomeContent extends StatelessWidget {
  const _PrimaryHomeContent({required this.primary, required this.onTap});
  final HomePrimaryContent primary;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final card = PrimaryInteractionCard(
      key: const Key('home-primary-card'),
      title: primary.title,
      message: primary.message,
      needsAttention: primary.needsAttention,
      actionLabel: primary.actionLabel,
      onAction: onTap,
    );
    return primary.needsAttention
        ? KeyedSubtree(key: const Key('pending-decision'), child: card)
        : card;
  }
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
    required this.onSend,
    this.disabledMessage,
  });
  final String petName;
  final List<String> questions;
  final bool keyboardOpen;
  final bool sending;
  final int? maxMessageCodePoints;
  final bool canSend;
  final bool showQuestions;
  final String? disabledMessage;
  final Future<bool> Function(String text) onSend;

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
                    label: questions[index],
                    onTap: sending || !canSend
                        ? null
                        : () => onSend(questions[index]),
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
              onSend: onSend,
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
