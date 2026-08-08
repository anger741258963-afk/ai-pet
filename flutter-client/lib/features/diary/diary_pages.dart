import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../core/formatters/app_date_formatter.dart';
import '../../models/api_models.dart';
import '../auth/auth_state.dart';
import 'diary_state.dart';
import '../timeline/timeline_state.dart';

class DiaryListPage extends StatefulWidget {
  const DiaryListPage({super.key, this.initialFilter});
  final String? initialFilter;

  @override
  State<DiaryListPage> createState() => _DiaryListPageState();
}

class _DiaryListPageState extends State<DiaryListPage> {
  final scroll = ScrollController();
  late _TimelineFilter _filter;

  @override
  void initState() {
    super.initState();
    _filter = _TimelineFilter.fromQuery(widget.initialFilter);
    scroll.addListener(_maybeLoadMore);
    WidgetsBinding.instance.addPostFrameCallback((_) => load());
  }

  void _maybeLoadMore() {
    if (!scroll.hasClients || scroll.position.extentAfter > 280) return;
    final petNo = context.read<AuthState>().petNo;
    if (petNo != null) context.read<TimelineState>().loadMore(petNo);
  }

  Future<void> load() async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo != null) {
      await context.read<TimelineState>().load(
        petNo,
        type: _filter.type,
        favorite: _filter.favoritesOnly,
      );
    }
  }

  Future<void> _changeFilter(_TimelineFilter value) async {
    if (_filter == value) return;
    setState(() => _filter = value);
    await load();
  }

  @override
  void dispose() {
    scroll.removeListener(_maybeLoadMore);
    scroll.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final state = context.watch<TimelineState>();
    final items = state.items;
    return SecondaryPageScaffold(
      title: '我们的时光',
      fallbackLocation: '/profile',
      body: state.loading && state.items.isEmpty
          ? const LoadingState(message: '正在翻开你们的时光…')
          : state.error != null && state.items.isEmpty
          ? ErrorState(message: state.error!, onRetry: load)
          : RefreshIndicator(
              onRefresh: load,
              child: ListView(
                key: const Key('diary-list'),
                controller: scroll,
                padding: const EdgeInsets.fromLTRB(
                  AppSpacing.page,
                  AppSpacing.lg,
                  AppSpacing.page,
                  AppSpacing.xl,
                ),
                children: [
                  Text(
                    '收藏你们真正经历过的事情，也记录一起成长的变化。',
                    style: Theme.of(context).textTheme.bodyMedium,
                  ),
                  const SizedBox(height: AppSpacing.md),
                  Wrap(
                    spacing: AppSpacing.xs,
                    runSpacing: AppSpacing.xs,
                    children: _TimelineFilter.values
                        .map(
                          (value) => ChoiceChip(
                            key: Key('memory-filter-${value.name}'),
                            label: Text(value.label),
                            selected: value == _filter,
                            onSelected: (_) => _changeFilter(value),
                          ),
                        )
                        .toList(),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  if (items.isEmpty)
                    _MemoryEmptyState(
                      filter: _filter,
                      onShowAll: () => _changeFilter(_TimelineFilter.all),
                    )
                  else
                    for (final item in items) ...[
                      _TimelineCard(
                        key: Key('memory-${item.targetId}'),
                        item: item,
                        onTap: () => switch (item.targetType) {
                          'SHARED_MEMORY' => context.push(
                            '/memories/${item.targetId}',
                          ),
                          'GROWTH_MILESTONE' => context.push(
                            '/timeline/growth/${item.targetId}',
                            extra: item,
                          ),
                          _ => null,
                        },
                      ),
                      const SizedBox(height: AppSpacing.sm),
                    ],
                  if (state.loadingMore)
                    const Padding(
                      padding: EdgeInsets.all(AppSpacing.md),
                      child: Center(child: CircularProgressIndicator()),
                    ),
                  if (state.error != null && state.items.isNotEmpty)
                    AppCard(
                      child: Row(
                        children: [
                          const Expanded(child: Text('更早的回忆暂时没有加载成功')),
                          TextButton(
                            onPressed: _maybeLoadMore,
                            child: const Text('重试'),
                          ),
                        ],
                      ),
                    ),
                ],
              ),
            ),
    );
  }
}

enum _TimelineFilter {
  all('全部'),
  shared('共同回忆'),
  growth('成长足迹'),
  favorite('已收藏');

  const _TimelineFilter(this.label);
  final String label;

  String get type => switch (this) {
    _TimelineFilter.shared => 'SHARED_MEMORY',
    _TimelineFilter.growth => 'GROWTH',
    _ => 'ALL',
  };
  bool get favoritesOnly => this == _TimelineFilter.favorite;
  static _TimelineFilter fromQuery(String? value) => switch (value) {
    'growth' => _TimelineFilter.growth,
    'shared' => _TimelineFilter.shared,
    'favorite' => _TimelineFilter.favorite,
    _ => _TimelineFilter.all,
  };
}

class _MemoryEmptyState extends StatelessWidget {
  const _MemoryEmptyState({required this.filter, required this.onShowAll});

  final _TimelineFilter filter;
  final VoidCallback onShowAll;

  @override
  Widget build(BuildContext context) {
    final content = switch (filter) {
      _TimelineFilter.all => const _MemoryEmptyContent(
        title: '你们的时光还没有留下记录。',
        message: '一起经历事情、照顾它或陪它聊聊天后，这里会慢慢丰富起来。',
        actionLabel: '去聊天',
        action: _MemoryEmptyAction.chat,
      ),
      _TimelineFilter.shared => const _MemoryEmptyContent(
        title: '还没有共同回忆。',
        message: '一起经历事件，或在聊天中让它把一件事写下来。',
        actionLabel: '查看今日事件',
        action: _MemoryEmptyAction.todayEvent,
      ),
      _TimelineFilter.growth => const _MemoryEmptyContent(
        title: '还没有成长足迹。',
        message: '随着相处和互动，这里会记录真正重要的变化。',
        actionLabel: '去陪陪它',
        action: _MemoryEmptyAction.chat,
      ),
      _TimelineFilter.favorite => const _MemoryEmptyContent(
        title: '还没有收藏内容。',
        message: '',
        actionLabel: '查看全部时光',
        action: _MemoryEmptyAction.all,
      ),
    };
    return EmptyState(
      title: content.title,
      message: content.message,
      actionLabel: content.actionLabel,
      onAction: switch (content.action) {
        _MemoryEmptyAction.chat => () => context.go('/chat'),
        _MemoryEmptyAction.todayEvent => () => context.push('/today'),
        _MemoryEmptyAction.all => onShowAll,
      },
    );
  }
}

class _TimelineCard extends StatelessWidget {
  const _TimelineCard({super.key, required this.item, required this.onTap});
  final TimelineItemView item;
  final VoidCallback? onTap;
  IconData get icon => switch (item.subType) {
    'EVENT' => Icons.menu_book_outlined,
    'COMPANION' => Icons.chat_bubble_outline,
    'INTERACTION_HABIT' => Icons.back_hand_outlined,
    'ADOPTION' || 'NAMING' => Icons.star_outline_rounded,
    _ => Icons.favorite_border,
  };
  String get label => switch (item.timelineType) {
    'SHARED_MEMORY' => '共同回忆',
    _ => '成长足迹',
  };
  @override
  Widget build(BuildContext context) => AppCard(
    child: InkWell(
      onTap: onTap,
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: AppColors.lavender),
          const SizedBox(width: AppSpacing.sm),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Text(label, style: Theme.of(context).textTheme.bodySmall),
                    const Spacer(),
                    if (item.favorite) const Icon(Icons.bookmark, size: 16),
                  ],
                ),
                const SizedBox(height: AppSpacing.xxs),
                Text(item.title, style: Theme.of(context).textTheme.titleSmall),
                if (item.summary.isNotEmpty) ...[
                  const SizedBox(height: AppSpacing.xxs),
                  Text(
                    item.summary,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                  ),
                ],
                const SizedBox(height: AppSpacing.xs),
                Text(
                  '${item.sourceLabel}${item.occurredAt == null ? '' : ' · ${AppDateFormatter.relative(item.occurredAt!)}'}',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ],
            ),
          ),
          if (onTap != null) const Icon(Icons.chevron_right_rounded),
        ],
      ),
    ),
  );
}

enum _MemoryEmptyAction { chat, todayEvent, all }

class _MemoryEmptyContent {
  const _MemoryEmptyContent({
    required this.title,
    required this.message,
    required this.actionLabel,
    required this.action,
  });

  final String title;
  final String message;
  final String actionLabel;
  final _MemoryEmptyAction action;
}

class FavoriteDiariesPage extends StatefulWidget {
  const FavoriteDiariesPage({super.key});

  @override
  State<FavoriteDiariesPage> createState() => _FavoriteDiariesPageState();
}

class _FavoriteDiariesPageState extends State<FavoriteDiariesPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => load());
  }

  Future<void> load() async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo != null) await context.read<DiaryState>().loadFavorites(petNo);
  }

  @override
  Widget build(BuildContext context) {
    final state = context.watch<DiaryState>();
    return SecondaryPageScaffold(
      title: '收藏的回忆',
      fallbackLocation: '/profile',
      body: state.favoritesLoading && state.favoriteItems.isEmpty
          ? const LoadingState(message: '正在读取收藏…')
          : state.favoriteError != null && state.favoriteItems.isEmpty
          ? ErrorState(message: state.favoriteError!, onRetry: load)
          : RefreshIndicator(
              onRefresh: load,
              child: ListView(
                key: const Key('favorite-diary-list'),
                padding: const EdgeInsets.fromLTRB(
                  AppSpacing.page,
                  AppSpacing.sm,
                  AppSpacing.page,
                  AppSpacing.xl,
                ),
                children: [
                  if (state.favoriteItems.isEmpty)
                    EmptyState(
                      title: '还没有收藏的共同回忆。',
                      message: '看到想长期保留的回忆时，可以在详情中将它收藏。',
                      actionLabel: '查看全部回忆',
                      onAction: () => context.go('/memories'),
                    )
                  else
                    for (final item in state.favoriteItems) ...[
                      DiaryCard(
                        key: Key(
                          'favorite-memory-${item.diaryId ?? item.diaryDate}',
                        ),
                        diary: item,
                        favorite: true,
                        favoriteLoading: state.isFavoriteSubmitting(
                          item.diaryId?.toString() ?? item.diaryDate,
                        ),
                        onFavorite: () => _remove(
                          context,
                          item.diaryId?.toString() ?? item.diaryDate,
                        ),
                        onTap: () => context.push(
                          '/memories/${item.diaryId ?? item.diaryDate}',
                        ),
                      ),
                      const SizedBox(height: AppSpacing.sm),
                    ],
                ],
              ),
            ),
    );
  }

  Future<void> _remove(BuildContext context, String date) async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo == null) return;
    final state = context.read<DiaryState>();
    final success = await state.setFavorite(petNo, date, false);
    if (!context.mounted || success) return;
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(SnackBar(content: Text(state.favoriteError ?? '暂时无法取消收藏')));
  }
}

class DiaryDetailPage extends StatefulWidget {
  const DiaryDetailPage({super.key, required this.date});
  final String date;

  @override
  State<DiaryDetailPage> createState() => _DiaryDetailPageState();
}

class _DiaryDetailPageState extends State<DiaryDetailPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => load());
  }

  Future<void> load() async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo != null) {
      await context.read<DiaryState>().loadDetail(petNo, widget.date);
    }
  }

  @override
  Widget build(BuildContext context) {
    final state = context.watch<DiaryState>();
    final diary = state.selected;
    final identifier = diary?.diaryId?.toString() ?? widget.date;
    final favorite = diary?.favorite ?? state.isFavorite(identifier);
    final favoriteLoading = state.isFavoriteSubmitting(identifier);
    return SecondaryPageScaffold(
      title: '共同回忆',
      fallbackLocation: '/memories',
      actions: [
        IconButton(
          key: const Key('diary-favorite-button'),
          tooltip: favorite ? '取消收藏' : '收藏',
          onPressed: diary == null || favoriteLoading
              ? null
              : () => _toggleFavorite(context, !favorite),
          icon: favoriteLoading
              ? const SizedBox.square(
                  dimension: 20,
                  child: CircularProgressIndicator(strokeWidth: 2),
                )
              : Icon(favorite ? Icons.bookmark : Icons.bookmark_border),
        ),
      ],
      body: state.detailLoading
          ? const LoadingState(message: '正在翻开这一天…')
          : diary == null
          ? ErrorState(
              message: state.error == null ? '这段回忆暂时找不到了。' : '回忆暂时没有打开，请稍后再试。',
              onRetry: load,
            )
          : ListView(
              key: const Key('diary-detail'),
              padding: const EdgeInsets.fromLTRB(
                AppSpacing.page,
                AppSpacing.sm,
                AppSpacing.page,
                AppSpacing.xl,
              ),
              children: [
                AppCard(
                  padding: const EdgeInsets.all(AppSpacing.xl),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        diary.createdAt == null
                            ? AppDateFormatter.dateFromIso(diary.diaryDate)
                            : AppDateFormatter.relative(diary.createdAt!),
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                      const SizedBox(height: AppSpacing.sm),
                      Text(
                        diary.title,
                        style: Theme.of(context).textTheme.headlineMedium,
                      ),
                      const SizedBox(height: AppSpacing.md),
                      PetStatusChip(label: '当时情绪 · ${diary.naturalEmotion}'),
                      const SizedBox(height: AppSpacing.xl),
                      Text(
                        diary.content,
                        style: Theme.of(context).textTheme.bodyLarge,
                      ),
                    ],
                  ),
                ),
                for (final event in diary.events.where(
                  (event) => event.hasPresentationInfo,
                )) ...[
                  const SizedBox(height: AppSpacing.md),
                  _DiaryEventCard(event: event, diaryContent: diary.content),
                ],
                for (final moment in diary.userMoments) ...[
                  const SizedBox(height: AppSpacing.md),
                  _DiaryUserMomentCard(moment: moment),
                ],
                if (diary.sharedMoments.isNotEmpty) ...[
                  const SizedBox(height: AppSpacing.md),
                  AppCard(
                    color: AppColors.peach,
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const SectionHeader(title: '那天留下的线索或记忆'),
                        const SizedBox(height: AppSpacing.sm),
                        for (final moment in diary.sharedMoments)
                          _DiaryFactLine(text: moment),
                      ],
                    ),
                  ),
                ],
              ],
            ),
    );
  }

  Future<void> _toggleFavorite(BuildContext context, bool desired) async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo == null) return;
    final state = context.read<DiaryState>();
    final identifier = state.selected?.diaryId?.toString() ?? widget.date;
    final success = await state.setFavorite(petNo, identifier, desired);
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          success
              ? (desired ? '已收藏这段回忆' : '已取消收藏')
              : (state.favoriteError ?? '收藏状态暂时没有保存'),
        ),
      ),
    );
  }
}

class _DiaryEventCard extends StatelessWidget {
  const _DiaryEventCard({required this.event, required this.diaryContent});

  final DiaryEventDetailView event;
  final String diaryContent;

  @override
  Widget build(BuildContext context) => AppCard(
    color: AppColors.lilac,
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (event.userAdvice != null)
          _DiaryDetailLine(label: '你的建议', value: event.userAdvice!),
        if (event.userAdvice != null) const SizedBox(height: AppSpacing.sm),
        if (event.petDecision != null)
          _DiaryDetailLine(label: '我的选择', value: event.petDecision!),
        if (event.petDecision != null) const SizedBox(height: AppSpacing.sm),
        if (event.resultText != null &&
            _isDistinctFromDiary(event.resultText!, diaryContent))
          _DiaryDetailLine(label: '事件结果', value: event.resultText!),
        if (event.location != null && event.resultText == null)
          _DiaryDetailLine(
            label: '事件结果',
            value: '我到了${event.location}，随后回到了家。',
          ),
        if (event.hasNpcChange) ...[
          const Divider(height: AppSpacing.xl),
          _DiaryDetailLine(
            label: event.npcName ?? '小翎',
            value: [
              event.npcStatus,
              event.npcLocation,
            ].whereType<String>().join('·'),
          ),
        ],
        if (event.newFacts.isNotEmpty) ...[
          const Divider(height: AppSpacing.xl),
          Text('留下的线索', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: AppSpacing.sm),
          for (final fact in event.newFacts) _DiaryFactLine(text: fact),
        ],
      ],
    ),
  );
}

class _DiaryUserMomentCard extends StatelessWidget {
  const _DiaryUserMomentCard({required this.moment});

  final DiaryUserMomentView moment;

  @override
  Widget build(BuildContext context) => AppCard(
    color: AppColors.peach,
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const SectionHeader(title: '你的重要时刻'),
        const SizedBox(height: AppSpacing.sm),
        if (moment.summary != null) Text(moment.summary!),
        if (moment.outcome != null) ...[
          const SizedBox(height: AppSpacing.xs),
          Text('结果 · ${moment.outcome}'),
        ],
        if (moment.naturalEmotion != null) ...[
          const SizedBox(height: AppSpacing.xs),
          Text('当时心情 · ${moment.naturalEmotion}'),
        ],
      ],
    ),
  );
}

class _DiaryDetailLine extends StatelessWidget {
  const _DiaryDetailLine({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: AppSpacing.xs),
    child: Text('$label · $value'),
  );
}

class _DiaryFactLine extends StatelessWidget {
  const _DiaryFactLine({required this.text});

  final String text;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: AppSpacing.xs),
    child: Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const Icon(
          Icons.check_circle_outline,
          color: AppColors.success,
          size: 18,
        ),
        const SizedBox(width: AppSpacing.sm),
        Expanded(child: Text(text)),
      ],
    ),
  );
}

bool _isDistinctFromDiary(String value, String diaryContent) {
  final punctuation = RegExp(r'[\s，。！？、；：·,.!?;:]');
  final normalizedValue = value.replaceAll(punctuation, '');
  final normalizedDiary = diaryContent.replaceAll(punctuation, '');
  return normalizedValue.length < 8 ||
      !normalizedDiary.contains(normalizedValue);
}
