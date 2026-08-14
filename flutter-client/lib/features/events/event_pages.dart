import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';
import '../../pet/visual/dog_visual_state.dart';
import '../auth/auth_state.dart';
import '../home/home_state.dart';
import '../profile/profile_overview_state.dart';
import '../home/pet_state.dart';
import 'event_state.dart';

class EventNotificationPage extends StatelessWidget {
  const EventNotificationPage({super.key, required this.eventId});

  final String eventId;

  @override
  Widget build(BuildContext context) {
    final home = context.watch<HomeState>().state;
    final petName = context.watch<PetState>().pet?.name ?? '它';
    final title = home?.pendingDecision == null ? '有一段新消息' : '新的事件开始了';
    final description =
        home?.pendingDecision?.content ??
        home?.proactiveMessage?.content ??
        '$petName似乎有件事想告诉你。';
    return SecondaryPageScaffold(
      title: '事件通知',
      fallbackLocation: '/home',
      body: Center(
        child: SingleChildScrollView(
          key: const Key('event-notification-page'),
          padding: const EdgeInsets.all(AppSpacing.page),
          child: AppCard(
            color: AppColors.peach,
            child: Column(
              children: [
                const PetStatusChip(label: '来自宠物的主动消息'),
                const SizedBox(height: AppSpacing.lg),
                const PetAnimatedView(
                  size: 230,
                  showFrame: false,
                  dogVisualState: DogVisualState.neutral,
                ),
                const SizedBox(height: AppSpacing.lg),
                Text(title, style: Theme.of(context).textTheme.headlineMedium),
                const SizedBox(height: AppSpacing.sm),
                Text(description, textAlign: TextAlign.center),
                const SizedBox(height: AppSpacing.xl),
                PrimaryButton(
                  label: '查看事件',
                  icon: Icons.auto_stories_outlined,
                  onPressed: () => context.push('/events/$eventId'),
                ),
                TextButton(
                  onPressed: () => context.go('/home'),
                  child: const Text('稍后处理'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class EventDetailPage extends StatefulWidget {
  const EventDetailPage({super.key, required this.eventId});

  final String eventId;

  @override
  State<EventDetailPage> createState() => _EventDetailPageState();
}

class _EventDetailPageState extends State<EventDetailPage>
    with WidgetsBindingObserver {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    WidgetsBinding.instance.addPostFrameCallback((_) => load());
  }

  Future<void> load() async {
    final petNo = context.read<AuthState>().petNo;
    final recordId = int.tryParse(widget.eventId);
    if (petNo == null) return;
    final eventState = context.read<EventState>();
    final event = await eventState.load(petNo, eventRecordId: recordId);
    // Do not consume the notification on navigation alone: only a completed
    // result that loaded successfully is acknowledged.
    if (!mounted || event == null || !event.isCompleted || event.isResultRead) {
      return;
    }
    if (await eventState.markCompletedResultRead(petNo) && mounted) {
      await context.read<HomeState>().refresh(petNo);
    } else if (mounted && eventState.readSyncError != null) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(eventState.readSyncError!)));
    }
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state != AppLifecycleState.resumed) return;
    final petNo = context.read<AuthState>().petNo;
    if (petNo == null) return;
    final eventState = context.read<EventState>();
    eventState.retryPendingReadOnce(petNo).then((synced) {
      if (synced && mounted) return context.read<HomeState>().refresh(petNo);
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  Future<void> choose(String optionId) async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo == null) return;
    final eventState = context.read<EventState>();
    final profileOverview = context.read<ProfileOverviewState>();
    final result = await eventState.choose(petNo, optionId);
    if (!mounted) return;
    if (result == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(eventState.error ?? '建议暂时没有送达，请重试')),
      );
      return;
    }
    final home = context.read<HomeState>();
    home.useState(result);
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(const SnackBar(content: Text('已告诉它你的想法')));
    await home.refresh(petNo);
    await profileOverview.load(petNo);
  }

  @override
  Widget build(BuildContext context) {
    final state = context.watch<EventState>();
    final petState = context.watch<HomeState>().state;
    final event = state.event;
    if (state.loading && event == null) {
      return const SecondaryPageScaffold(
        title: '事件详情',
        fallbackLocation: '/home',
        body: LoadingState(message: '正在翻开这段经历…'),
      );
    }
    if (event == null) {
      return SecondaryPageScaffold(
        title: '事件详情',
        fallbackLocation: '/home',
        body: ErrorState(message: state.error ?? '这段经历暂时无法打开', onRetry: load),
      );
    }
    return SecondaryPageScaffold(
      title: '事件详情',
      fallbackLocation: '/home',
      body: ListView(
        key: const Key('event-detail-page'),
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.page,
          AppSpacing.sm,
          AppSpacing.page,
          AppSpacing.xl,
        ),
        children: [
          const Center(
            child: PetAnimatedView(
              size: 190,
              showFrame: false,
              dogVisualState: DogVisualState.neutral,
            ),
          ),
          const SizedBox(height: AppSpacing.md),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                PetStatusChip(
                  label: event.isCompleted
                      ? '事件已完成'
                      : '第 ${event.dayIndex} 天 · 进行中',
                  color: event.isCompleted
                      ? AppColors.success
                      : AppColors.coral,
                ),
                const SizedBox(height: AppSpacing.md),
                Text(
                  event.title,
                  style: Theme.of(context).textTheme.headlineMedium,
                ),
                const SizedBox(height: AppSpacing.sm),
                Text('事件经过', style: Theme.of(context).textTheme.titleMedium),
                const SizedBox(height: AppSpacing.xs),
                Text(event.description),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.lg),
          if (event.isCompleted)
            _Result(event: event)
          else if (event.canSubmitAdvice)
            _Suggestions(
              event: event,
              submitting: state.submitting,
              selectedOptionId: state.selectedOptionId,
              error: state.error,
              onChoose: choose,
            )
          else
            const _InProgress(),
          if (state.readSyncError != null) ...[
            const SizedBox(height: AppSpacing.sm),
            Text(
              state.readSyncError!,
              key: const Key('event-read-sync-warning'),
              style: TextStyle(color: AppColors.warning),
            ),
          ],
          if (event.context != null) ...[
            const SizedBox(height: AppSpacing.lg),
            _EventContext(event: event, petState: petState),
          ],
          const SizedBox(height: AppSpacing.lg),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const SectionHeader(title: '事件关联'),
                const SizedBox(height: AppSpacing.sm),
                const Text('你的建议会影响过程，接下来的行动由它根据当前情况做出。'),
                const SizedBox(height: AppSpacing.md),
                SecondaryButton(
                  label: '查看关联日记',
                  icon: Icons.menu_book_outlined,
                  onPressed: () => context.push('/memories'),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _Suggestions extends StatelessWidget {
  const _Suggestions({
    required this.event,
    required this.submitting,
    required this.selectedOptionId,
    required this.error,
    required this.onChoose,
  });

  final EventView event;
  final bool submitting;
  final String? selectedOptionId;
  final String? error;
  final ValueChanged<String> onChoose;

  @override
  Widget build(BuildContext context) => AppCard(
    color: AppColors.lilac,
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const SectionHeader(title: '你想给它什么建议？', subtitle: '你的建议会影响它接下来的行动。'),
        const SizedBox(height: AppSpacing.md),
        for (final option in event.options) ...[
          OutlinedButton(
            key: Key('event-option-${option.optionId}'),
            style: OutlinedButton.styleFrom(
              backgroundColor: selectedOptionId == option.optionId
                  ? AppColors.paper
                  : null,
              side: BorderSide(
                color: selectedOptionId == option.optionId
                    ? AppColors.lavender
                    : AppColors.lilacStrong,
              ),
            ),
            onPressed: submitting || !option.enabled
                ? null
                : () => onChoose(option.optionId),
            child: Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                if (submitting && selectedOptionId == option.optionId) ...[
                  const SizedBox.square(
                    dimension: 18,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  ),
                  const SizedBox(width: AppSpacing.sm),
                ] else if (selectedOptionId == option.optionId) ...[
                  const Icon(Icons.check_circle_outline, size: 19),
                  const SizedBox(width: AppSpacing.sm),
                ],
                Flexible(child: Text(option.text)),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.sm),
        ],
        if (error != null) ...[
          Text(
            error!,
            key: const Key('event-submit-error'),
            style: const TextStyle(color: AppColors.error),
          ),
          if (selectedOptionId != null)
            TextButton.icon(
              key: const Key('event-retry-button'),
              onPressed: submitting ? null : () => onChoose(selectedOptionId!),
              icon: const Icon(Icons.refresh),
              label: const Text('重新发送这条建议'),
            ),
        ],
      ],
    ),
  );
}

class _Result extends StatelessWidget {
  const _Result({required this.event});

  final EventView event;

  @override
  Widget build(BuildContext context) => AppCard(
    color: AppColors.lilac,
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SectionHeader(
          title: event.isResultRead ? '这段经历的记录' : '它有件事想告诉你',
          subtitle: event.userChoice?.isNotEmpty ?? false
              ? '它已经收到你的建议'
              : event.isResultRead
              ? '这是它那次经历留下的记录。'
              : '它已经回来了，这里是这次经历的结果。',
        ),
        const SizedBox(height: AppSpacing.sm),
        Text(event.resultText ?? '这段经历已经结束。'),
        const SizedBox(height: AppSpacing.md),
        Text('宠物的选择 · ${event.naturalDecision}'),
        if (event.userChoice?.isNotEmpty ?? false) ...[
          const SizedBox(height: AppSpacing.xs),
          Text('你的建议 · ${event.userChoice}'),
        ],
      ],
    ),
  );
}

class _InProgress extends StatelessWidget {
  const _InProgress();

  @override
  Widget build(BuildContext context) => AppCard(
    color: AppColors.lilac,
    child: const Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SectionHeader(title: '这段经历正在继续'),
        SizedBox(height: AppSpacing.sm),
        Text('它正在处理这件事，暂时不需要新的建议。'),
      ],
    ),
  );
}

class _EventContext extends StatelessWidget {
  const _EventContext({required this.event, required this.petState});

  final EventView event;
  final PetStateView? petState;

  @override
  Widget build(BuildContext context) {
    final details = event.context!;
    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const SectionHeader(title: '事件记录', subtitle: '这里记录了这段经历中已经确认的变化。'),
          const SizedBox(height: AppSpacing.md),
          _DetailLine(label: '当前阶段', value: details.currentStage),
          if (petState != null)
            _DetailLine(label: '宠物状态', value: petState!.statusLine),
          if (details.location != null)
            _DetailLine(label: '发生地点', value: details.location!),
          if (details.hasNpcChange) ...[
            const Divider(height: AppSpacing.xl),
            Text('NPC 变化', style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: AppSpacing.sm),
            if (details.npcName != null)
              _DetailLine(label: '对象', value: details.npcName!),
            if (details.npcStatus != null)
              _DetailLine(label: '状态', value: details.npcStatus!),
            if (details.npcLocation != null)
              _DetailLine(label: '位置', value: details.npcLocation!),
          ],
          if (details.relationshipDelta != null) ...[
            const Divider(height: AppSpacing.xl),
            _DetailLine(
              label: '关系变化',
              value: details.relationshipDelta == 0
                  ? '本次没有变化'
                  : '${details.relationshipDelta! > 0 ? '+' : ''}${details.relationshipDelta}',
            ),
          ],
          if (details.newFacts.isNotEmpty) ...[
            const Divider(height: AppSpacing.xl),
            Text('新增事实', style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: AppSpacing.sm),
            for (final fact in details.newFacts)
              Padding(
                padding: const EdgeInsets.only(bottom: AppSpacing.xs),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Icon(
                      Icons.check_circle_outline,
                      size: 18,
                      color: AppColors.success,
                    ),
                    const SizedBox(width: AppSpacing.sm),
                    Expanded(child: Text(fact)),
                  ],
                ),
              ),
          ],
        ],
      ),
    );
  }
}

class _DetailLine extends StatelessWidget {
  const _DetailLine({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: AppSpacing.xs),
    child: Text('$label · $value'),
  );
}
