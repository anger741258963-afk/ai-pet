import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/formatters/app_date_formatter.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';
import '../auth/auth_state.dart';
import '../home/home_state.dart';
import '../home/event_presentation.dart';
import '../home/pet_state.dart';
import 'chat_presentation.dart';
import 'chat_policy_state.dart';
import 'proactive_message_navigation_resolver.dart';
import 'chat_state.dart';

class ChatPage extends StatefulWidget {
  const ChatPage({
    super.key,
    this.entrySourceType,
    this.entrySourceId,
    this.entryEventRecordId,
    this.initialDraft,
  });

  final String? entrySourceType;
  final String? entrySourceId;
  final int? entryEventRecordId;
  final String? initialDraft;

  @override
  State<ChatPage> createState() => _ChatPageState();
}

class _ChatPageState extends State<ChatPage> with WidgetsBindingObserver {
  static const resolver = ChatPresentationResolver();

  final composer = TextEditingController();
  final focusNode = FocusNode();
  final scroll = ScrollController();
  bool userBrowsingHistory = false;
  bool loadingOlderFromScroll = false;
  bool navigatingProactiveMessage = false;
  GoRouter? _router;
  bool _chatRouteVisible = false;
  bool _reloadScheduled = false;
  late final PetAnimationController _petVisual;

  @override
  void initState() {
    super.initState();
    _petVisual = context.read<PetAnimationController>();
    WidgetsBinding.instance.addObserver(this);
    scroll.addListener(_trackScroll);
    focusNode.addListener(_focusChanged);
    _applyInitialDraft();
  }

  @override
  void didUpdateWidget(covariant ChatPage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.initialDraft != widget.initialDraft ||
        oldWidget.entryEventRecordId != widget.entryEventRecordId) {
      _applyInitialDraft();
    }
  }

  void _applyInitialDraft() {
    final draft = widget.initialDraft?.trim() ?? '';
    if (draft.isEmpty || composer.text == draft) return;
    composer
      ..text = draft
      ..selection = TextSelection.collapsed(offset: draft.length);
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
    final visible = _router!.routeInformationProvider.value.uri.path == '/chat';
    if (!visible) {
      _chatRouteVisible = false;
      return;
    }
    if (_chatRouteVisible || _reloadScheduled) return;
    _chatRouteVisible = true;
    _reloadScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      _reloadScheduled = false;
      if (mounted && _chatRouteVisible) await reload();
    });
  }

  void _focusChanged() {
    if (mounted) setState(() {});
  }

  void _trackScroll() {
    if (!scroll.hasClients) return;
    final distanceFromLatest =
        scroll.position.maxScrollExtent - scroll.position.pixels;
    final browsing = distanceFromLatest > 120;
    if (browsing != userBrowsingHistory && mounted) {
      setState(() => userBrowsingHistory = browsing);
    }
    if (scroll.position.pixels <= 48) _loadOlder();
  }

  Future<void> reload() async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo == null) return;
    await Future.wait([
      context.read<ChatState>().load(petNo),
      context.read<ChatPolicyState>().refresh(petNo),
      context.read<HomeState>().refresh(petNo),
    ]);
    if (mounted) _scrollToBottom(force: true, animate: false);
  }

  Future<void> _loadOlder() async {
    final petNo = context.read<AuthState>().petNo;
    final chat = context.read<ChatState>();
    if (petNo == null || loadingOlderFromScroll || !chat.hasOlderMessages) {
      return;
    }
    loadingOlderFromScroll = true;
    final previousExtent = scroll.hasClients
        ? scroll.position.maxScrollExtent
        : 0;
    final previousOffset = scroll.hasClients ? scroll.offset : 0;
    final added = await chat.loadOlder(petNo);
    if (mounted && added) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!scroll.hasClients) return;
        final delta = scroll.position.maxScrollExtent - previousExtent;
        scroll.jumpTo(
          (previousOffset + delta).clamp(
            scroll.position.minScrollExtent,
            scroll.position.maxScrollExtent,
          ),
        );
      });
    }
    loadingOlderFromScroll = false;
  }

  Future<void> send([
    String? suggestion,
    String? source,
    int? eventRecordId,
  ]) async {
    final text = (suggestion ?? composer.text).trim();
    final petNo = context.read<AuthState>().petNo;
    final chat = context.read<ChatState>();
    if (text.isEmpty || petNo == null || chat.sending) return;
    composer.clear();
    context.read<PetAnimationController>().showThinking();
    _scrollToBottom(force: true);
    final effectiveEventRecordId = eventRecordId ?? widget.entryEventRecordId;
    final success = await chat.send(
      petNo,
      text,
      source: source ?? widget.entrySourceType,
      eventRecordId: effectiveEventRecordId,
    );
    if (!mounted) return;
    if (success) {
      if (chat.safetyNotice != null) {
        composer
          ..text = text
          ..selection = TextSelection.collapsed(offset: text.length);
        focusNode.requestFocus();
        _restorePetVisual(context.read<HomeState>().snapshot);
        return;
      }
      await _postSuccessRefresh(
        petNo,
        chat,
        eventRecordId: effectiveEventRecordId,
      );
      _scrollToBottom(force: true);
    } else {
      if (chat.lastSendFailure?.retainsInput == true) {
        composer
          ..text = text
          ..selection = TextSelection.collapsed(offset: text.length);
        focusNode.requestFocus();
      }
      context.read<PetAnimationController>().showSad();
    }
  }

  Future<void> _retry(ChatState chat, ChatMessageView message) async {
    final petNo = context.read<AuthState>().petNo;
    final localMessageId = message.localMessageId;
    if (petNo == null || localMessageId == null || chat.sending) return;
    context.read<PetAnimationController>().showThinking();
    final success = await chat.retry(petNo, localMessageId);
    if (!mounted) return;
    if (success) {
      await _postSuccessRefresh(
        petNo,
        chat,
        eventRecordId: message.eventRecordId,
      );
      _scrollToBottom(force: true);
    } else {
      context.read<PetAnimationController>().showSad();
    }
  }

  Future<void> _postSuccessRefresh(
    String petNo,
    ChatState chat, {
    int? eventRecordId,
  }) async {
    // ChatState already hydrates the authoritative policy from ReplyView.
    // Pure conversation changes no Home domain, so it needs no follow-up GET.
    final reply = chat.latestReply;
    final action = reply?.suggestedAction?.trim().toUpperCase();
    final domainChanged =
        eventRecordId != null ||
        reply?.memoryCreated == true ||
        (action != null &&
            action.isNotEmpty &&
            action != 'IDLE' &&
            !action.startsWith('PROFILE_GENDER_CONFIRM:'));
    if (domainChanged) await context.read<HomeState>().refresh(petNo);
  }

  void _openProactiveMessage(ChatMessageView message) {
    if (navigatingProactiveMessage) return;
    final resolution = ProactiveMessageNavigationResolver.resolve(
      message.navigationTarget,
    );
    if (!resolution.canNavigate) return;
    navigatingProactiveMessage = true;
    final route = switch (resolution.action) {
      ProactiveNavigationAction.event => '/events/${resolution.targetId}',
      ProactiveNavigationAction.diary => '/memories/${resolution.targetId}',
      ProactiveNavigationAction.sharedMemory =>
        '/memories/${resolution.targetId}',
      ProactiveNavigationAction.interaction => '/interaction',
      ProactiveNavigationAction.petPreferences => '/profile/pet/preferences',
      ProactiveNavigationAction.relationshipGrowth => '/growth',
      _ => null,
    };
    if (route == null) {
      navigatingProactiveMessage = false;
      return;
    }
    context.push(route).whenComplete(() {
      if (mounted) navigatingProactiveMessage = false;
    });
  }

  void _scrollToBottom({bool force = false, bool animate = true}) {
    if (userBrowsingHistory && !force) return;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!scroll.hasClients) return;
      final target = scroll.position.maxScrollExtent;
      if (animate) {
        scroll.animateTo(
          target,
          duration: AppMotion.normal,
          curve: Curves.easeOut,
        );
      } else {
        scroll.jumpTo(target);
      }
      if (mounted && userBrowsingHistory) {
        setState(() => userBrowsingHistory = false);
      }
    });
  }

  void _restorePetVisual(PetSnapshot? snapshot) {
    if (snapshot?.source.action == 'SLEEP') {
      _petVisual.showSleeping();
    } else if (snapshot != null &&
        const {'OUTING', 'EXPLORING'}.contains(snapshot.outingStatus)) {
      _petVisual.showOuting();
    } else {
      _petVisual.showIdle();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.addPostFrameCallback(
      (_) => _petVisual.endReplyReveal(),
    );
    WidgetsBinding.instance.removeObserver(this);
    _router?.routeInformationProvider.removeListener(_routeChanged);
    composer.dispose();
    focusNode.removeListener(_focusChanged);
    focusNode.dispose();
    scroll.removeListener(_trackScroll);
    scroll.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed && _chatRouteVisible) reload();
  }

  @override
  Widget build(BuildContext context) {
    final chat = context.watch<ChatState>();
    final policy = context.watch<ChatPolicyState>();
    final pet = context.watch<PetState>().pet;
    final snapshot = context.watch<HomeState>().snapshot;
    final presentation = resolver.header(snapshot);
    final petName = pet?.name ?? snapshot?.petName ?? '它';
    final questions = resolver.questionItems(snapshot, chat.messages);
    final keyboardVisible =
        MediaQuery.viewInsetsOf(context).bottom > 0 || focusNode.hasFocus;
    final replyInProgress =
        chat.sending || chat.streamingReplyRequestId != null;

    return AppScaffold(
      resizeToAvoidBottomInset: true,
      body: Column(
        children: [
          _ChatHeader(
            petName: petName,
            presentation: presentation,
            policy: policy.policy,
            onEventTap: presentation.eventRecordId == null
                ? null
                : () => context.push('/events/${presentation.eventRecordId}'),
          ),
          const Divider(height: 1),
          Expanded(
            child: Stack(
              children: [
                Positioned.fill(child: _history(chat, petName, snapshot)),
                if (userBrowsingHistory)
                  Positioned(
                    right: AppSpacing.page,
                    bottom: AppSpacing.sm,
                    child: FloatingActionButton.small(
                      key: const Key('chat-jump-latest'),
                      tooltip: '回到最新消息',
                      onPressed: () => _scrollToBottom(force: true),
                      child: const Icon(Icons.keyboard_arrow_down_rounded),
                    ),
                  ),
              ],
            ),
          ),
          if (chat.safetyNotice != null)
            _SafetyNoticePanel(
              notice: chat.safetyNotice!,
              reporting: chat.reportingSafetyFeedback,
              onFeedback: chat.reportSafetyFalsePositive,
              onDismiss: chat.dismissSafetyNotice,
              feedbackMessage: chat.safetyFeedbackMessage,
              feedbackError: chat.safetyFeedbackError,
            ),
          if (chat.error != null && chat.messages.isNotEmpty && !chat.sending)
            _NetworkNotice(message: chat.error!, code: chat.errorCode),
          if (chat.pendingGenderCandidate != null)
            _GenderCandidateCard(
              gender: chat.pendingGenderCandidate!,
              onConfirm: () => send(
                chat.pendingGenderCandidate == 'MALE' ? '确认设置为弟弟' : '确认设置为妹妹',
                'PROFILE_GENDER_CONFIRM',
              ),
              onCancel: () => send('不要设置性别', 'PROFILE_GENDER_CANCEL'),
            ),
          if (chat.sending) _ThinkingIndicator(petName: petName),
          AnimatedSize(
            duration: AppMotion.fast,
            child: keyboardVisible || questions.isEmpty
                ? const SizedBox.shrink()
                : _QuickQuestions(
                    questions: questions,
                    enabled: !replyInProgress && policy.canSend,
                    onSelected: (question) => send(
                      question.label,
                      question.sourceType,
                      question.eventRecordId,
                    ),
                  ),
          ),
          _Composer(
            controller: composer,
            focusNode: focusNode,
            petName: petName,
            sending: chat.sending,
            policy: policy.policy,
            inputError: chat.lastSendFailure?.retryable == false
                ? chat.lastSendFailure?.message
                : null,
            onSend: send,
          ),
        ],
      ),
    );
  }

  Widget _history(ChatState chat, String petName, PetSnapshot? snapshot) {
    if (chat.loading && chat.messages.isEmpty) {
      return const LoadingState(message: '正在打开你们的对话…');
    }
    if (chat.error != null && chat.messages.isEmpty) {
      return ErrorState(message: chat.error!, onRetry: reload);
    }

    return LayoutBuilder(
      builder: (context, constraints) => RefreshIndicator(
        onRefresh: reload,
        child: SingleChildScrollView(
          key: const Key('chat-history-list'),
          controller: scroll,
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.fromLTRB(
            AppSpacing.md,
            AppSpacing.sm,
            AppSpacing.md,
            AppSpacing.md,
          ),
          child: ConstrainedBox(
            constraints: BoxConstraints(
              minHeight: (constraints.maxHeight - AppSpacing.lg).clamp(
                0,
                double.infinity,
              ),
            ),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                if (chat.loadingOlder)
                  const Padding(
                    padding: EdgeInsets.only(bottom: AppSpacing.sm),
                    child: SizedBox.square(
                      dimension: AppSizes.inlineProgress,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    ),
                  ),
                if (chat.messages.isEmpty)
                  const EmptyState(title: '和它说句话吧', message: '它正在这里等你。')
                else
                  ..._messageWidgets(chat, petName, snapshot),
              ],
            ),
          ),
        ),
      ),
    );
  }

  List<Widget> _messageWidgets(
    ChatState chat,
    String petName,
    PetSnapshot? snapshot,
  ) {
    final widgets = <Widget>[];
    for (var index = 0; index < chat.messages.length; index++) {
      final message = chat.messages[index];
      final previous = index == 0 ? null : chat.messages[index - 1];
      final group = resolver.groupAt(chat.messages, index);
      if (_differentDay(previous?.createdAt, message.createdAt)) {
        widgets.add(
          Padding(
            padding: const EdgeInsets.symmetric(vertical: AppSpacing.sm),
            child: Text(
              message.createdAt == null
                  ? ''
                  : resolver.dateLabel(message.createdAt!),
              key: ValueKey('date-${message.stableKey}'),
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ),
        );
      }
      if (resolver.shouldShowGroupTime(chat.messages, index)) {
        widgets.add(
          Padding(
            padding: const EdgeInsets.only(
              top: AppSpacing.xxs,
              bottom: AppSpacing.xxs,
            ),
            child: Text(
              AppDateFormatter.time24(message.createdAt!),
              key: ValueKey('group-time-${message.stableKey}'),
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ),
        );
      }
      final spacing = group.startsGroup ? AppSpacing.sm : AppSpacing.xxs;
      widgets.add(
        Padding(
          padding: EdgeInsets.only(top: spacing),
          child: _message(chat, message, group, petName, snapshot),
        ),
      );
    }
    return widgets;
  }

  Widget _message(
    ChatState chat,
    ChatMessageView message,
    ChatMessageGroupInfo group,
    String petName,
    PetSnapshot? snapshot,
  ) {
    if (message.isSystem) {
      return _SystemMessage(
        key: ValueKey('system-${message.stableKey}'),
        content: message.content,
      );
    }
    if (message.isStory) {
      final navigation = ProactiveMessageNavigationResolver.resolve(
        message.navigationTarget,
      );
      return EventCard(
        key: ValueKey('story-${message.stableKey}'),
        title: '它想告诉你',
        description: message.content,
        status: navigation.canNavigate ? '已完成' : '主动消息',
        onTap: navigation.canNavigate
            ? () => _openProactiveMessage(message)
            : null,
      );
    }
    final bubble = MessageBubble(
      content: message.content,
      role: message.role,
      state: _delivery(message),
      onRetry: message.retryableFailure ? () => _retry(chat, message) : null,
      showAvatar: message.isPet && group.startsGroup,
      startsGroup: group.startsGroup,
      endsGroup: group.endsGroup,
      timeLabel: message.createdAt == null
          ? null
          : AppDateFormatter.relative(message.createdAt!),
    );
    if (message.requestId != null &&
        chat.streamingReplyRequestId == message.requestId) {
      return _StreamingBubble(
        key: ValueKey('stream-${message.stableKey}'),
        message: message,
        showAvatar: group.startsGroup,
        startsGroup: group.startsGroup,
        endsGroup: group.endsGroup,
        onDone: () {
          chat.completeStreaming(message.requestId);
          _restorePetVisual(snapshot);
        },
        onRevealStarted: () {
          final source = snapshot?.source;
          final asleep =
              source?.action.trim().toUpperCase() == 'SLEEP' ||
              source?.status.trim().toUpperCase() == 'SLEEPING';
          final away =
              source != null &&
              const {
                'OUTING',
                'EXPLORING',
                'NORMAL_OUTING',
              }.contains(source.status.trim().toUpperCase());
          if (!asleep && !away) {
            context.read<PetAnimationController>().beginReplyReveal();
          }
        },
      );
    }
    final content = message.isInsight
        ? Column(
            key: ValueKey('insight-${message.stableKey}'),
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              bubble,
              Padding(
                padding: const EdgeInsets.only(left: 48, top: AppSpacing.xxs),
                child: InkWell(
                  key: ValueKey('insight-metadata-${message.stableKey}'),
                  onTap:
                      ProactiveMessageNavigationResolver.resolve(
                        message.navigationTarget,
                      ).canNavigate
                      ? () => _openProactiveMessage(message)
                      : null,
                  borderRadius: BorderRadius.circular(AppRadii.small),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: AppSpacing.xs,
                      vertical: AppSpacing.xxs,
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(
                          Icons.favorite_outline_rounded,
                          size: 14,
                          color: AppColors.lavenderDark,
                        ),
                        const SizedBox(width: AppSpacing.xxs),
                        Flexible(
                          child: Text(
                            message.insightLabel!,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.bodySmall
                                ?.copyWith(color: AppColors.secondaryText),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ],
          )
        : bubble;
    return KeyedSubtree(
      key: ValueKey('${message.role.name}-${message.stableKey}'),
      child: content,
    );
  }
}

class _ChatHeader extends StatelessWidget {
  const _ChatHeader({
    required this.petName,
    required this.presentation,
    required this.policy,
    required this.onEventTap,
  });

  final String petName;
  final ChatHeaderPresentation presentation;
  final ChatPolicyView? policy;
  final VoidCallback? onEventTap;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.fromLTRB(
      AppSpacing.page,
      AppSpacing.md,
      AppSpacing.page,
      AppSpacing.sm,
    ),
    child: Row(
      children: [
        const PetAvatar(size: 50),
        const SizedBox(width: AppSpacing.sm),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                petName,
                key: const Key('chat-pet-name'),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.titleLarge,
              ),
              Text(
                presentation.statusLine,
                key: const Key('chat-compact-status'),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
              if (presentation.hasPendingEvent)
                InkWell(
                  key: const Key('chat-pending-event'),
                  onTap: onEventTap,
                  borderRadius: BorderRadius.circular(AppRadii.pill),
                  child: Padding(
                    padding: const EdgeInsets.only(top: AppSpacing.xxs),
                    child: Text(
                      '● 有件事等你回应',
                      style: Theme.of(context).textTheme.labelMedium?.copyWith(
                        color: AppColors.eventAttention,
                      ),
                    ),
                  ),
                ),
              if (presentation.hasCompletedEventResult)
                InkWell(
                  key: const Key('chat-completed-event'),
                  onTap: onEventTap,
                  borderRadius: BorderRadius.circular(AppRadii.pill),
                  child: Padding(
                    padding: const EdgeInsets.only(top: AppSpacing.xxs),
                    child: Text(
                      '● 有件事想告诉你',
                      style: Theme.of(context).textTheme.labelMedium?.copyWith(
                        color: AppColors.eventAttention,
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
        if (policy != null && policy!.dailyRemaining <= 5)
          Text(
            policy!.dailyRemaining == 0
                ? '今天聊完啦 · 明天恢复'
                : '今天还能聊 ${policy!.dailyRemaining} 次',
            key: const Key('chat-daily-remaining'),
            style: Theme.of(
              context,
            ).textTheme.labelMedium?.copyWith(color: AppColors.warning),
          ),
      ],
    ),
  );
}

class _ThinkingIndicator extends StatelessWidget {
  const _ThinkingIndicator({required this.petName});

  final String petName;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.fromLTRB(
      AppSpacing.md,
      AppSpacing.xxs,
      AppSpacing.md,
      AppSpacing.xs,
    ),
    child: Row(
      key: const Key('chat-thinking'),
      children: [
        const PetAvatar(size: AppSizes.chatAvatar),
        const SizedBox(width: AppSpacing.xs),
        PetStatusChip(label: '$petName正在想……', icon: Icons.more_horiz),
      ],
    ),
  );
}

class _GenderCandidateCard extends StatelessWidget {
  const _GenderCandidateCard({
    required this.gender,
    required this.onConfirm,
    required this.onCancel,
  });

  final String gender;
  final VoidCallback onConfirm;
  final VoidCallback onCancel;

  @override
  Widget build(BuildContext context) {
    final role = gender == 'MALE' ? '弟弟' : '妹妹';
    return Padding(
      padding: const EdgeInsets.fromLTRB(
        AppSpacing.page,
        AppSpacing.xs,
        AppSpacing.page,
        AppSpacing.xs,
      ),
      child: AppCard(
        key: const Key('chat-gender-candidate'),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('将宠物设为$role？', style: Theme.of(context).textTheme.titleSmall),
            const SizedBox(height: AppSpacing.xs),
            const Text('确认后会保存到宠物资料；也可以暂时不设置。'),
            const SizedBox(height: AppSpacing.sm),
            Row(
              children: [
                FilledButton(
                  key: const Key('chat-gender-confirm'),
                  onPressed: onConfirm,
                  child: const Text('确认'),
                ),
                const SizedBox(width: AppSpacing.sm),
                TextButton(
                  key: const Key('chat-gender-cancel'),
                  onPressed: onCancel,
                  child: const Text('先不设置'),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _NetworkNotice extends StatelessWidget {
  const _NetworkNotice({required this.message, this.code});

  final String message;
  final String? code;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.symmetric(horizontal: AppSpacing.page),
    child: PetStatusChip(
      key: const Key('chat-network-notice'),
      label: message,
      icon: code == 'CHAT_RATE_LIMITED' || code == 'CHAT_REQUEST_IN_PROGRESS'
          ? Icons.schedule_rounded
          : Icons.cloud_off_outlined,
      color: AppColors.error,
    ),
  );
}

class _QuickQuestions extends StatelessWidget {
  const _QuickQuestions({
    required this.questions,
    required this.enabled,
    required this.onSelected,
  });

  final List<QuickQuestionPresentation> questions;
  final bool enabled;
  final ValueChanged<QuickQuestionPresentation> onSelected;

  @override
  Widget build(BuildContext context) => SizedBox(
    height: AppSizes.quickQuestionRail,
    child: ListView.separated(
      key: const Key('chat-quick-questions'),
      padding: const EdgeInsets.symmetric(horizontal: AppSpacing.page),
      scrollDirection: Axis.horizontal,
      itemCount: questions.length,
      separatorBuilder: (_, _) => const SizedBox(width: AppSpacing.xs),
      itemBuilder: (_, index) => QuickQuestionChip(
        label: questions[index].label,
        onTap: enabled ? () => onSelected(questions[index]) : null,
      ),
    ),
  );
}

class _SystemMessage extends StatelessWidget {
  const _SystemMessage({super.key, required this.content});

  final String content;

  @override
  Widget build(BuildContext context) => Center(
    child: Container(
      constraints: const BoxConstraints(maxWidth: 320),
      padding: const EdgeInsets.symmetric(
        horizontal: AppSpacing.md,
        vertical: AppSpacing.xs,
      ),
      decoration: BoxDecoration(
        color: AppColors.messageSystem,
        borderRadius: BorderRadius.circular(AppRadii.pill),
        border: Border.all(color: AppColors.border),
      ),
      child: Text(
        content,
        textAlign: TextAlign.center,
        style: Theme.of(context).textTheme.bodySmall,
      ),
    ),
  );
}

class _StreamingBubble extends StatefulWidget {
  const _StreamingBubble({
    super.key,
    required this.message,
    required this.showAvatar,
    required this.startsGroup,
    required this.endsGroup,
    required this.onDone,
    required this.onRevealStarted,
  });

  final ChatMessageView message;
  final bool showAvatar;
  final bool startsGroup;
  final bool endsGroup;
  final VoidCallback onDone;
  final VoidCallback onRevealStarted;

  @override
  State<_StreamingBubble> createState() => _StreamingBubbleState();
}

class _StreamingBubbleState extends State<_StreamingBubble>
    with WidgetsBindingObserver {
  Timer? timer;
  int visible = 0;
  bool completed = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    if (widget.message.content.isEmpty) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _complete());
      return;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && !completed) widget.onRevealStarted();
    });
    timer = Timer.periodic(AppMotion.streamingStep, (_) => _reveal());
  }

  void _reveal() {
    if (!mounted || completed) return;
    if (visible >= widget.message.content.length) {
      _complete();
      return;
    }
    setState(
      () => visible = (visible + 2).clamp(0, widget.message.content.length),
    );
  }

  void _complete() {
    if (completed) return;
    completed = true;
    timer?.cancel();
    if (mounted && visible != widget.message.content.length) {
      setState(() => visible = widget.message.content.length);
    }
    widget.onDone();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state != AppLifecycleState.resumed) _complete();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    timer?.cancel();
    if (!completed) {
      completed = true;
      WidgetsBinding.instance.addPostFrameCallback((_) => widget.onDone());
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => MessageBubble(
    content: widget.message.content.substring(0, visible),
    role: ChatRole.pet,
    state: completed
        ? MessageDeliveryState.completed
        : MessageDeliveryState.streaming,
    onSkip: _complete,
    showAvatar: widget.showAvatar,
    startsGroup: widget.startsGroup,
    endsGroup: widget.endsGroup,
  );
}

class _Composer extends StatefulWidget {
  const _Composer({
    required this.controller,
    required this.focusNode,
    required this.petName,
    required this.sending,
    required this.policy,
    this.inputError,
    required this.onSend,
  });

  final TextEditingController controller;
  final FocusNode focusNode;
  final String petName;
  final bool sending;
  final ChatPolicyView? policy;
  final String? inputError;
  final VoidCallback onSend;

  @override
  State<_Composer> createState() => _ComposerState();
}

class _ComposerState extends State<_Composer> {
  void _insertLineBreak() {
    final value = widget.controller.value;
    if (value.composing.isValid && !value.composing.isCollapsed) return;
    final selection = value.selection;
    final start = selection.start < 0 ? value.text.length : selection.start;
    final end = selection.end < 0 ? value.text.length : selection.end;
    widget.controller.value = value.copyWith(
      text: '${value.text.substring(0, start)}\n${value.text.substring(end)}',
      selection: TextSelection.collapsed(offset: start + 1),
      composing: TextRange.empty,
    );
  }

  void _submitIfCommitted(bool canSend) {
    final composing = widget.controller.value.composing;
    if (composing.isValid && !composing.isCollapsed) return;
    if (canSend) widget.onSend();
  }

  @override
  void initState() {
    super.initState();
    widget.controller.addListener(_changed);
  }

  @override
  void didUpdateWidget(covariant _Composer oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.controller != widget.controller) {
      oldWidget.controller.removeListener(_changed);
      widget.controller.addListener(_changed);
    }
  }

  void _changed() => setState(() {});

  @override
  void dispose() {
    widget.controller.removeListener(_changed);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final length = widget.controller.text.runes.length;
    final maxCodePoints = widget.policy?.maxMessageCodePoints;
    final remaining = maxCodePoints == null ? null : maxCodePoints - length;
    final overLimit = remaining != null && remaining < 0;
    final warningThreshold = maxCodePoints == null
        ? 0
        : (maxCodePoints / 10).ceil();
    final nearLimit = remaining != null && remaining <= warningThreshold;
    final quotaAvailable = widget.policy?.canSend == true;
    final canSend =
        widget.controller.text.trim().isNotEmpty &&
        !widget.sending &&
        !overLimit &&
        quotaAvailable;
    final safeName = widget.petName.characters.take(16).toString();
    return Container(
      color: AppColors.surface,
      padding: const EdgeInsets.all(AppSpacing.sm),
      child: SafeArea(
        top: false,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.end,
              children: [
                Expanded(
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(
                      minHeight: AppSizes.chatComposerMinHeight,
                    ),
                    child: Shortcuts(
                      shortcuts: const {
                        SingleActivator(LogicalKeyboardKey.enter):
                            _SendChatMessageIntent(),
                        SingleActivator(LogicalKeyboardKey.enter, shift: true):
                            _InsertChatLineBreakIntent(),
                      },
                      child: Actions(
                        actions: {
                          _SendChatMessageIntent:
                              CallbackAction<_SendChatMessageIntent>(
                                onInvoke: (_) {
                                  _submitIfCommitted(canSend);
                                  return null;
                                },
                              ),
                          _InsertChatLineBreakIntent:
                              CallbackAction<_InsertChatLineBreakIntent>(
                                onInvoke: (_) {
                                  _insertLineBreak();
                                  return null;
                                },
                              ),
                        },
                        child: TextField(
                          key: const Key('chat-input'),
                          controller: widget.controller,
                          focusNode: widget.focusNode,
                          minLines: 1,
                          maxLines: 4,
                          textInputAction: TextInputAction.send,
                          onSubmitted: (_) => _submitIfCommitted(canSend),
                          decoration: InputDecoration(
                            hintText: '和$safeName说点什么……',
                            errorText: overLimit
                                ? '这句话有点长，缩短一些再发送吧。'
                                : widget.inputError,
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: AppSpacing.xs),
                SizedBox.square(
                  dimension: AppSizes.chatComposerMinHeight,
                  child: IconButton.filled(
                    key: const Key('chat-send-button'),
                    tooltip: '发送',
                    onPressed: canSend ? widget.onSend : null,
                    icon: const Icon(Icons.arrow_upward_rounded),
                  ),
                ),
              ],
            ),
            if (widget.controller.text.isNotEmpty && remaining != null) ...[
              const SizedBox(height: AppSpacing.xxs),
              Align(
                alignment: Alignment.centerRight,
                child: Text(
                  overLimit ? '已超出 ${-remaining} 字' : '还可输入 $remaining 字',
                  key: const Key('chat-input-remaining'),
                  style: Theme.of(context).textTheme.labelSmall?.copyWith(
                    color: overLimit
                        ? AppColors.error
                        : nearLimit
                        ? AppColors.warning
                        : AppColors.textSubtle,
                  ),
                ),
              ),
            ],
            if (widget.policy != null && !widget.policy!.canSend)
              Padding(
                padding: const EdgeInsets.only(top: AppSpacing.xxs),
                child: Text(
                  '今天的聊天次数已经用完，明天再来和它聊聊吧。',
                  key: const Key('chat-daily-limit-message'),
                  style: Theme.of(
                    context,
                  ).textTheme.labelSmall?.copyWith(color: AppColors.warning),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _SendChatMessageIntent extends Intent {
  const _SendChatMessageIntent();
}

class _InsertChatLineBreakIntent extends Intent {
  const _InsertChatLineBreakIntent();
}

class _SafetyNoticePanel extends StatelessWidget {
  const _SafetyNoticePanel({
    required this.notice,
    required this.reporting,
    required this.onFeedback,
    required this.onDismiss,
    this.feedbackMessage,
    this.feedbackError,
  });

  final ChatSafetyNotice notice;
  final bool reporting;
  final VoidCallback onFeedback;
  final VoidCallback onDismiss;
  final String? feedbackMessage;
  final String? feedbackError;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      liveRegion: true,
      label: notice.isCrisis ? '危机支持提示' : '内容安全提示',
      child: Container(
        key: const Key('chat-safety-notice'),
        margin: const EdgeInsets.fromLTRB(
          AppSpacing.page,
          AppSpacing.xs,
          AppSpacing.page,
          0,
        ),
        padding: const EdgeInsets.all(AppSpacing.sm),
        decoration: BoxDecoration(
          color: notice.isCrisis
              ? AppColors.warningSoft
              : AppColors.primaryContainer,
          borderRadius: BorderRadius.circular(AppRadii.medium),
          border: Border.all(
            color: notice.isCrisis ? AppColors.warning : AppColors.outline,
          ),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Text(
                    notice.isCrisis ? '先照顾好现在的你' : '这段内容没有发送',
                    style: Theme.of(context).textTheme.titleSmall,
                  ),
                ),
                IconButton(
                  key: const Key('chat-safety-dismiss'),
                  tooltip: '关闭提示',
                  visualDensity: VisualDensity.compact,
                  onPressed: onDismiss,
                  icon: const Icon(Icons.close_rounded),
                ),
              ],
            ),
            const SizedBox(height: AppSpacing.xxs),
            Text(notice.message, style: Theme.of(context).textTheme.bodySmall),
            if (feedbackMessage != null || feedbackError != null) ...[
              const SizedBox(height: AppSpacing.xxs),
              Text(
                feedbackMessage ?? feedbackError!,
                key: Key(
                  feedbackMessage != null
                      ? 'chat-safety-feedback-success'
                      : 'chat-safety-feedback-error',
                ),
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: feedbackError == null
                      ? AppColors.textSubtle
                      : AppColors.error,
                ),
              ),
            ],
            const SizedBox(height: AppSpacing.xxs),
            Align(
              alignment: Alignment.centerRight,
              child: TextButton(
                onPressed: notice.feedbackReported || reporting
                    ? null
                    : onFeedback,
                child: Text(
                  notice.feedbackReported
                      ? '已提交复核'
                      : reporting
                      ? '正在提交…'
                      : '判断有误',
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

MessageDeliveryState _delivery(ChatMessageView message) {
  if (!message.isUser) return MessageDeliveryState.completed;
  return switch (message.deliveryStatus) {
    ChatMessageDeliveryStatus.sending => MessageDeliveryState.sending,
    ChatMessageDeliveryStatus.failed => MessageDeliveryState.failed,
    ChatMessageDeliveryStatus.sent => MessageDeliveryState.sent,
    null => MessageDeliveryState.completed,
  };
}

bool _differentDay(DateTime? left, DateTime? right) =>
    right != null &&
    (left == null ||
        left.year != right.year ||
        left.month != right.month ||
        left.day != right.day);
