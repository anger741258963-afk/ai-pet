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
import 'event_state.dart';

class TodayEventPage extends StatefulWidget {
  const TodayEventPage({super.key});
  @override
  State<TodayEventPage> createState() => _TodayEventPageState();
}

class _TodayEventPageState extends State<TodayEventPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => load());
  }

  Future<void> load() async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo != null) await context.read<EventState>().load(petNo);
  }

  Future<void> choose(String optionId) async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo == null) return;
    final eventState = context.read<EventState>();
    final profileOverview = context.read<ProfileOverviewState>();
    final state = await eventState.choose(petNo, optionId);
    if (!mounted) return;
    if (state == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(eventState.error ?? '建议暂时没有送达，请重试')),
      );
      return;
    }
    final home = context.read<HomeState>();
    home.useState(state);
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(const SnackBar(content: Text('已告诉它你的想法')));
    await home.refresh(petNo);
    await profileOverview.load(petNo);
  }

  @override
  Widget build(BuildContext context) {
    final state = context.watch<EventState>();
    final event = state.event;
    return SecondaryPageScaffold(
      title: '今天的事',
      fallbackLocation: '/home',
      body: state.loading
          ? const LoadingView(message: '正在翻开今天的故事…')
          : event == null
          ? ErrorView(message: state.error ?? '今天的故事暂时还没有准备好', onRetry: load)
          : ListView(
              padding: const EdgeInsets.all(20),
              children: [
                const Center(
                  child: PetAnimatedView(
                    size: 112,
                    showFrame: false,
                    dogVisualState: DogVisualState.neutral,
                    tapEnabled: false,
                  ),
                ),
                const SizedBox(height: 18),
                WarmCard(
                  child: event.isCompleted
                      ? _CompletedEvent(
                          event: event,
                          onHome: () => context.go('/home'),
                          onDiary: () => context.push('/memories'),
                        )
                      : _PendingEvent(
                          event: event,
                          submitting: state.submitting,
                          selectedOptionId: state.selectedOptionId,
                          error: state.error,
                          onChoose: choose,
                        ),
                ),
              ],
            ),
    );
  }
}

class _PendingEvent extends StatelessWidget {
  const _PendingEvent({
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
  Widget build(BuildContext context) => Column(
    key: const Key('pending-event'),
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      const Text(
        '它想听听你的建议',
        style: TextStyle(color: AppColors.coral, fontWeight: FontWeight.w700),
      ),
      const SizedBox(height: 8),
      Text(
        '第 ${event.dayIndex} 天 · ${event.title}',
        style: Theme.of(context).textTheme.headlineSmall,
      ),
      const SizedBox(height: 10),
      Text(event.description),
      const SizedBox(height: 18),
      const Text('选择一句最想对它说的话'),
      const SizedBox(height: 10),
      for (final option in event.options) ...[
        OutlinedButton(
          key: Key('today-event-option-${option.optionId}'),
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
                const SizedBox(width: 8),
              ] else if (selectedOptionId == option.optionId) ...[
                const Icon(Icons.check_circle_outline, size: 19),
                const SizedBox(width: 8),
              ],
              Flexible(child: Text(option.text)),
            ],
          ),
        ),
        const SizedBox(height: 8),
      ],
      if (error != null) ...[
        Text(
          error!,
          key: const Key('today-event-submit-error'),
          style: const TextStyle(color: AppColors.error),
        ),
        if (selectedOptionId != null)
          TextButton.icon(
            key: const Key('today-event-retry-button'),
            onPressed: submitting ? null : () => onChoose(selectedOptionId!),
            icon: const Icon(Icons.refresh),
            label: const Text('重新发送这条建议'),
          ),
      ],
    ],
  );
}

class _CompletedEvent extends StatelessWidget {
  const _CompletedEvent({
    required this.event,
    required this.onHome,
    required this.onDiary,
  });
  final EventView event;
  final VoidCallback onHome;
  final VoidCallback onDiary;
  @override
  Widget build(BuildContext context) => Column(
    key: const Key('completed-event'),
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      const Text(
        '它的选择',
        style: TextStyle(color: AppColors.coral, fontWeight: FontWeight.w700),
      ),
      const SizedBox(height: 8),
      Text(
        event.naturalDecision,
        style: Theme.of(context).textTheme.headlineSmall,
      ),
      const SizedBox(height: 10),
      Text(event.resultText ?? '它把今天的经历好好收进了记忆里。'),
      const SizedBox(height: 12),
      Text(
        '你的建议影响了过程，但最后的选择属于它自己。',
        style: Theme.of(context).textTheme.bodyMedium,
      ),
      const SizedBox(height: 18),
      ElevatedButton(onPressed: onHome, child: const Text('回到小屋')),
      TextButton(onPressed: onDiary, child: const Text('查看共同回忆')),
    ],
  );
}
