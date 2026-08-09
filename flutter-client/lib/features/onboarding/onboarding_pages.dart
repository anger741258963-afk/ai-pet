import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';
import '../adoption/pet_type_selector.dart';
import '../auth/auth_state.dart';
import '../bootstrap/bootstrap_state.dart';
import '../chat/chat_state.dart';
import '../diary/diary_state.dart';
import '../home/home_state.dart';
import '../home/pet_state.dart';
import 'onboarding_state.dart';

class OnboardingPage extends StatelessWidget {
  const OnboardingPage({super.key, required this.step, this.target});

  final OnboardingStep step;
  final String? target;

  String _path(OnboardingStep value) {
    final base = switch (value) {
      OnboardingStep.pet => '/onboarding/pet',
      OnboardingStep.profile => '/onboarding/profile',
      OnboardingStep.firstChat => '/onboarding/first-chat',
      OnboardingStep.firstMemory => '/onboarding/first-memory',
      OnboardingStep.complete => target ?? '/home',
    };
    if (target == null || value == OnboardingStep.complete) return base;
    return '$base?from=${Uri.encodeComponent(target!)}';
  }

  @override
  Widget build(BuildContext context) => switch (step) {
    OnboardingStep.pet => _PetStep(
      onNext: () => context.go(_path(OnboardingStep.profile)),
    ),
    OnboardingStep.profile => _ProfileStep(
      onNext: () => context.go(_path(OnboardingStep.firstChat)),
    ),
    OnboardingStep.firstChat => _FirstChatStep(
      onNext: () => context.go(_path(OnboardingStep.firstMemory)),
    ),
    OnboardingStep.firstMemory => _FirstMemoryStep(
      onComplete: () => context.go(_path(OnboardingStep.complete)),
    ),
    OnboardingStep.complete => const SizedBox.shrink(),
  };
}

class _OnboardingFrame extends StatelessWidget {
  const _OnboardingFrame({
    required this.stepIndex,
    required this.title,
    required this.subtitle,
    required this.child,
  });

  final int stepIndex;
  final String title;
  final String subtitle;
  final Widget child;

  @override
  Widget build(BuildContext context) => PopScope(
    canPop: stepIndex > 0,
    child: AppScaffold(
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(
              AppSpacing.page,
              AppSpacing.lg,
              AppSpacing.page,
              AppSpacing.sm,
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: List.generate(
                    4,
                    (index) => Expanded(
                      child: AnimatedContainer(
                        duration: AppMotion.normal,
                        height: 5,
                        margin: EdgeInsets.only(
                          right: index == 3 ? 0 : AppSpacing.xs,
                        ),
                        decoration: BoxDecoration(
                          color: index <= stepIndex
                              ? AppColors.lavender
                              : AppColors.lilacStrong,
                          borderRadius: BorderRadius.circular(AppRadii.pill),
                        ),
                      ),
                    ),
                  ),
                ),
                const SizedBox(height: AppSpacing.lg),
                Text(title, style: Theme.of(context).textTheme.headlineMedium),
                const SizedBox(height: AppSpacing.xs),
                Text(subtitle, style: Theme.of(context).textTheme.bodyMedium),
              ],
            ),
          ),
          Expanded(child: child),
        ],
      ),
    ),
  );
}

class _PetStep extends StatelessWidget {
  const _PetStep({required this.onNext});

  final VoidCallback onNext;

  @override
  Widget build(BuildContext context) {
    final onboarding = context.watch<OnboardingState>();
    return _OnboardingFrame(
      stepIndex: 0,
      title: '遇见你的新伙伴',
      subtitle: '它是独一无二的虚拟宠物，会和你一起生活、聊天并积累回忆。',
      child: ListView(
        key: const Key('onboarding-pet-step'),
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.page,
          AppSpacing.sm,
          AppSpacing.page,
          AppSpacing.xl,
        ),
        children: [
          AppCard(
            key: const Key('pet-type-selection-card'),
            padding: const EdgeInsets.all(AppSpacing.md),
            child: Column(
              children: [
                Text('选择宠物类型', style: Theme.of(context).textTheme.titleLarge),
                const SizedBox(height: AppSpacing.xs),
                const Text(
                  '领养后宠物类型会固定保存，不能通过再次领养更改。',
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: AppSpacing.md),
                PetTypeSelector(
                  selected: onboarding.petType,
                  onChanged: onboarding.choosePetType,
                ),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.xl),
          PrimaryButton(
            key: const Key('onboarding-pet-next'),
            label: '下一步',
            onPressed: onboarding.petType == null
                ? null
                : () async {
                    await context.read<OnboardingState>().moveTo(
                      OnboardingStep.profile,
                    );
                    if (context.mounted) onNext();
                  },
          ),
        ],
      ),
    );
  }
}

class _ProfileStep extends StatefulWidget {
  const _ProfileStep({required this.onNext});

  final VoidCallback onNext;

  @override
  State<_ProfileStep> createState() => _ProfileStepState();
}

class _ProfileStepState extends State<_ProfileStep> {
  final nameController = TextEditingController();
  bool touched = false;

  @override
  void initState() {
    super.initState();
    context.read<AuthState>().adoptionDraft().then((value) {
      if (mounted && value != null) nameController.text = value;
    });
    nameController.addListener(_saveDraft);
  }

  void _saveDraft() {
    context.read<AuthState>().saveAdoptionDraft(nameController.text);
    setState(() {});
  }

  String? get error {
    final name = nameController.text.trim();
    if (name.isEmpty) return touched ? '给它取一个名字吧' : null;
    if (name.length > 16) return '名字最多 16 个字符';
    return null;
  }

  Future<void> _adopt() async {
    setState(() => touched = true);
    if (error != null || nameController.text.trim().isEmpty) return;
    final auth = context.read<AuthState>();
    if (auth.userNo == null) return;
    final onboarding = context.read<OnboardingState>();
    final petType = onboarding.petType;
    if (petType == null) return;
    try {
      final pet = await context.read<PetState>().adopt(
        userNo: auth.userNo!,
        petType: petType,
        name: nameController.text.trim(),
        personality: onboarding.personality.apiValue,
      );
      if (!mounted) return;
      await context.read<BootstrapState>().afterAdoption(pet.petNo);
      if (mounted) widget.onNext();
    } catch (failure) {
      if (!mounted) return;
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(failure.toString())));
    }
  }

  @override
  void dispose() {
    nameController.removeListener(_saveDraft);
    nameController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final onboarding = context.watch<OnboardingState>();
    final busy = context.watch<PetState>().loading;
    return _OnboardingFrame(
      stepIndex: 1,
      title: '让它成为独一无二的它',
      subtitle: '名字会写入真实领养记录，性格会影响它之后的表达和选择。',
      child: ListView(
        key: const Key('onboarding-profile-step'),
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.page,
          AppSpacing.sm,
          AppSpacing.page,
          AppSpacing.xl,
        ),
        children: [
          TextField(
            key: const Key('onboarding-name-input'),
            controller: nameController,
            maxLength: 16,
            decoration: InputDecoration(
              labelText: '宠物名字',
              hintText: '例如：小灰',
              errorText: error,
            ),
          ),
          const SizedBox(height: AppSpacing.lg),
          const SectionHeader(title: '选择性格', subtitle: '每一种都可以慢慢长成自己的样子'),
          const SizedBox(height: AppSpacing.sm),
          for (final personality in PetPersonalityChoice.values) ...[
            _PersonalityCard(
              personality: personality,
              selected: onboarding.personality == personality,
              onTap: () => onboarding.choosePersonality(personality),
            ),
            const SizedBox(height: AppSpacing.sm),
          ],
          const SizedBox(height: AppSpacing.md),
          if (onboarding.petType == null) ...[
            const Text('请先返回上一步选择宠物类型。'),
            const SizedBox(height: AppSpacing.sm),
          ],
          PrimaryButton(
            key: const Key('onboarding-adopt-button'),
            label: '确认领养',
            loading: busy,
            onPressed: onboarding.petType == null ? null : _adopt,
          ),
        ],
      ),
    );
  }
}

class _PersonalityCard extends StatelessWidget {
  const _PersonalityCard({
    required this.personality,
    required this.selected,
    required this.onTap,
  });

  final PetPersonalityChoice personality;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => AppCard(
    color: selected ? AppColors.lilac : AppColors.paper,
    padding: const EdgeInsets.all(AppSpacing.md),
    onTap: onTap,
    child: Row(
      children: [
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                personality.label,
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: AppSpacing.xxs),
              Text(personality.description),
              const SizedBox(height: AppSpacing.xxs),
              Text(
                personality.behavior,
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ],
          ),
        ),
        Icon(
          selected ? Icons.radio_button_checked : Icons.radio_button_off,
          color: selected ? AppColors.lavender : AppColors.subtleText,
        ),
      ],
    ),
  );
}

class _FirstChatStep extends StatefulWidget {
  const _FirstChatStep({required this.onNext});

  final VoidCallback onNext;

  @override
  State<_FirstChatStep> createState() => _FirstChatStepState();
}

class _FirstChatStepState extends State<_FirstChatStep> {
  static const prompts = ['你好呀，以后我们就是朋友了', '你喜欢做什么？', '你想怎么称呼我？'];

  final composer = TextEditingController();
  bool sent = false;

  Future<void> _send([String? suggested]) async {
    final message = (suggested ?? composer.text).trim();
    final petNo = context.read<AuthState>().petNo;
    if (message.isEmpty || petNo == null) return;
    composer.clear();
    context.read<PetAnimationController>().showThinking();
    final success = await context.read<ChatState>().send(
      petNo,
      message,
      source: 'ONBOARDING_FIRST_CHAT',
    );
    if (!mounted) return;
    if (context.read<ChatState>().safetyNotice != null) {
      composer
        ..text = message
        ..selection = TextSelection.collapsed(offset: message.length);
      context.read<PetAnimationController>().showIdle();
      setState(() => sent = false);
      return;
    }
    context.read<PetAnimationController>().showTalking();
    setState(() => sent = success);
    if (!success) {
      if (context.read<ChatState>().lastSendFailure?.retainsInput == true) {
        composer
          ..text = message
          ..selection = TextSelection.collapsed(offset: message.length);
      }
      context.read<PetAnimationController>().showSad();
    }
  }

  Future<void> _retry(ChatMessageView message) async {
    final petNo = context.read<AuthState>().petNo;
    final localMessageId = message.localMessageId;
    final chat = context.read<ChatState>();
    if (petNo == null || localMessageId == null || chat.sending) return;
    context.read<PetAnimationController>().showThinking();
    final success = await chat.retry(petNo, localMessageId);
    if (!mounted) return;
    context.read<PetAnimationController>().showTalking();
    setState(() => sent = success);
    if (!success) context.read<PetAnimationController>().showSad();
  }

  ChatMessageView? _localDeliveryMessage(ChatState chat) {
    for (final message in chat.messages.reversed) {
      if (message.isUser &&
          (message.deliveryStatus == ChatMessageDeliveryStatus.sending ||
              message.retryableFailure)) {
        return message;
      }
    }
    return null;
  }

  Future<void> _continue() async {
    await context.read<OnboardingState>().moveTo(OnboardingStep.firstMemory);
    if (mounted) widget.onNext();
  }

  @override
  void dispose() {
    composer.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final chat = context.watch<ChatState>();
    final pet = context.watch<PetState>().pet;
    final localDeliveryMessage = _localDeliveryMessage(chat);
    return _OnboardingFrame(
      stepIndex: 2,
      title: '和${pet?.name ?? '它'}说第一句话',
      subtitle: '这条消息会调用真实聊天接口，也可能成为它记住你的开始。',
      child: Column(
        key: const Key('onboarding-first-chat-step'),
        children: [
          Expanded(
            child: ListView(
              padding: const EdgeInsets.symmetric(horizontal: AppSpacing.page),
              children: [
                const Center(child: PetAnimatedView(size: 190)),
                const SizedBox(height: AppSpacing.lg),
                if (localDeliveryMessage != null) ...[
                  MessageBubble(
                    content: localDeliveryMessage.content,
                    role: ChatRole.user,
                    state:
                        localDeliveryMessage.deliveryStatus ==
                            ChatMessageDeliveryStatus.sending
                        ? MessageDeliveryState.sending
                        : MessageDeliveryState.failed,
                    onRetry: localDeliveryMessage.retryableFailure
                        ? () => _retry(localDeliveryMessage)
                        : null,
                  ),
                  const SizedBox(height: AppSpacing.sm),
                ],
                if (chat.latestReply != null && chat.safetyNotice == null)
                  AppCard(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        _TypewriterText(
                          text: chat.latestReply!.reply,
                          onComplete: () {
                            context.read<PetAnimationController>().showHappy();
                          },
                        ),
                        if (chat.latestReply!.memoryCreated) ...[
                          const SizedBox(height: AppSpacing.md),
                          const PetStatusChip(
                            label: '它记住了你的一件事',
                            icon: Icons.favorite_rounded,
                            color: AppColors.coral,
                          ),
                        ],
                      ],
                    ),
                  )
                else if (chat.sending)
                  const AppCard(child: Text('正在认真想怎么回答你…')),
                const SizedBox(height: AppSpacing.lg),
                Wrap(
                  spacing: AppSpacing.xs,
                  runSpacing: AppSpacing.xs,
                  children: prompts
                      .map(
                        (prompt) => QuickQuestionChip(
                          label: prompt,
                          onTap: chat.sending ? null : () => _send(prompt),
                        ),
                      )
                      .toList(),
                ),
                if (chat.error != null) ...[
                  const SizedBox(height: AppSpacing.md),
                  ErrorState(
                    message: chat.error!,
                    onRetry: () {
                      final petNo = context.read<AuthState>().petNo;
                      if (petNo != null) chat.load(petNo);
                    },
                  ),
                ],
                if (chat.safetyNotice != null) ...[
                  const SizedBox(height: AppSpacing.md),
                  AppCard(
                    child: Text(
                      chat.safetyNotice!.message,
                      key: const Key('onboarding-chat-safety-notice'),
                    ),
                  ),
                ],
              ],
            ),
          ),
          Padding(
            padding: EdgeInsets.fromLTRB(
              AppSpacing.page,
              AppSpacing.sm,
              AppSpacing.page,
              AppSpacing.md + MediaQuery.viewInsetsOf(context).bottom,
            ),
            child: Column(
              children: [
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const Key('onboarding-chat-input'),
                        controller: composer,
                        textInputAction: TextInputAction.send,
                        onSubmitted: (_) => chat.sending ? null : _send(),
                        decoration: const InputDecoration(hintText: '和它说点什么…'),
                      ),
                    ),
                    const SizedBox(width: AppSpacing.xs),
                    IconButton.filled(
                      key: const Key('onboarding-chat-send'),
                      onPressed: chat.sending ? null : _send,
                      icon: const Icon(Icons.arrow_upward_rounded),
                    ),
                  ],
                ),
                if (sent) ...[
                  const SizedBox(height: AppSpacing.sm),
                  PrimaryButton(label: '看看第一份共同回忆', onPressed: _continue),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _TypewriterText extends StatefulWidget {
  const _TypewriterText({required this.text, this.onComplete});

  final String text;
  final VoidCallback? onComplete;

  @override
  State<_TypewriterText> createState() => _TypewriterTextState();
}

class _TypewriterTextState extends State<_TypewriterText> {
  Timer? timer;
  int visible = 0;

  @override
  void initState() {
    super.initState();
    _start();
  }

  void _start() {
    timer?.cancel();
    visible = 0;
    timer = Timer.periodic(const Duration(milliseconds: 28), (value) {
      if (!mounted) return;
      if (visible >= widget.text.length) {
        value.cancel();
        widget.onComplete?.call();
      } else {
        setState(() => visible++);
      }
    });
  }

  void _complete() {
    timer?.cancel();
    setState(() => visible = widget.text.length);
    widget.onComplete?.call();
  }

  @override
  void didUpdateWidget(covariant _TypewriterText oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.text != widget.text) _start();
  }

  @override
  void dispose() {
    timer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => GestureDetector(
    onTap: _complete,
    child: Text(
      widget.text.substring(
        0,
        visible > widget.text.length ? widget.text.length : visible,
      ),
      key: const Key('onboarding-typewriter-reply'),
      style: Theme.of(context).textTheme.bodyLarge,
    ),
  );
}

class _FirstMemoryStep extends StatefulWidget {
  const _FirstMemoryStep({required this.onComplete});

  final VoidCallback onComplete;

  @override
  State<_FirstMemoryStep> createState() => _FirstMemoryStepState();
}

class _FirstMemoryStepState extends State<_FirstMemoryStep> {
  bool loading = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _load());
  }

  Future<void> _load() async {
    final auth = context.read<AuthState>();
    final home = context.read<HomeState>();
    final diary = context.read<DiaryState>();
    final petNo = auth.petNo;
    if (petNo == null) return;
    await Future.wait([home.refresh(petNo), diary.load(petNo)]);
    if (mounted) setState(() => loading = false);
  }

  Future<void> _complete() async {
    await context.read<OnboardingState>().moveTo(OnboardingStep.complete);
    if (mounted) widget.onComplete();
  }

  @override
  Widget build(BuildContext context) {
    final home = context.watch<HomeState>();
    final chat = context.watch<ChatState>();
    final diary = context.watch<DiaryState>();
    final firstDiary = diary.items.isEmpty ? null : diary.items.first;
    final firstMessage =
        home.state?.proactiveMessage?.content ?? chat.latestReply?.reply;
    return _OnboardingFrame(
      stepIndex: 3,
      title: '你们的共同回忆',
      subtitle: '有真实日记时，它会出现在这里。',
      child: loading
          ? const LoadingState(message: '正在同步你们的记录…')
          : ListView(
              key: const Key('onboarding-first-memory-step'),
              padding: const EdgeInsets.fromLTRB(
                AppSpacing.page,
                AppSpacing.sm,
                AppSpacing.page,
                AppSpacing.xl,
              ),
              children: [
                if (firstMessage != null && firstMessage.isNotEmpty) ...[
                  const SectionHeader(title: '它想对你说'),
                  const SizedBox(height: AppSpacing.sm),
                  AppCard(color: AppColors.peach, child: Text(firstMessage)),
                  const SizedBox(height: AppSpacing.xl),
                ],
                const SectionHeader(title: '共同回忆'),
                const SizedBox(height: AppSpacing.sm),
                if (firstDiary != null)
                  DiaryCard(
                    diary: firstDiary,
                    onTap: () => context.push(
                      '/memories/${firstDiary.diaryId ?? firstDiary.diaryDate}',
                    ),
                  )
                else
                  const AppCard(
                    child: Column(
                      children: [
                        Icon(
                          Icons.auto_stories_outlined,
                          color: AppColors.lavender,
                          size: 38,
                        ),
                        SizedBox(height: AppSpacing.sm),
                        Text('第一篇日记还在酝酿'),
                        SizedBox(height: AppSpacing.xs),
                        Text(
                          '符合条件后，它会写下一段真实的共同回忆。',
                          textAlign: TextAlign.center,
                        ),
                      ],
                    ),
                  ),
                const SizedBox(height: AppSpacing.xl),
                PrimaryButton(label: '进入它的小世界', onPressed: _complete),
              ],
            ),
    );
  }
}
