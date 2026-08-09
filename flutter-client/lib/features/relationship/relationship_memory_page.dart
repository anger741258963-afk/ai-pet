import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';
import '../auth/auth_state.dart';
import '../home/pet_state.dart';
import 'relationship_state.dart';

class RelationshipMemoryPage extends StatefulWidget {
  const RelationshipMemoryPage({super.key});

  @override
  State<RelationshipMemoryPage> createState() => _RelationshipMemoryPageState();
}

class _RelationshipMemoryPageState extends State<RelationshipMemoryPage> {
  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final petNo = context.read<AuthState>().petNo;
    final state = context.read<RelationshipState>();
    if (petNo != null && !state.loadingMemories && state.memories.isEmpty) {
      Future<void>.microtask(() => state.loadMemories(petNo));
    }
  }

  @override
  Widget build(BuildContext context) {
    final petNo = context.read<AuthState>().petNo;
    final state = context.watch<RelationshipState>();
    return SecondaryPageScaffold(
      title: '它记得的事',
      fallbackLocation: '/profile',
      body: petNo == null
          ? EmptyState(
              title: '还没有可记住的事',
              message: '先和它一起开始生活，才会有可记住的事。',
              actionLabel: '去聊天',
              onAction: () => context.go('/chat'),
            )
          : RefreshIndicator(
              onRefresh: () => state.loadMemories(petNo),
              child: _Body(state: state, petNo: petNo),
            ),
    );
  }
}

class _Body extends StatelessWidget {
  const _Body({required this.state, required this.petNo});
  final RelationshipState state;
  final String petNo;

  @override
  Widget build(BuildContext context) {
    if (state.loadingMemories && state.memories.isEmpty) {
      return const LoadingState(message: '正在整理它记得的事…');
    }
    if (state.memoryError != null && state.memories.isEmpty) {
      return ErrorState(
        message: state.memoryError!,
        onRetry: () => state.loadMemories(petNo),
      );
    }
    if (state.memories.isEmpty) {
      return ListView(
        padding: const EdgeInsets.all(AppSpacing.page),
        children: [
          SizedBox(height: AppSpacing.xxl),
          EmptyState(
            title: '它还在慢慢了解你',
            message: '它还没有确认要长期记住的事。',
            actionLabel: '聊聊彼此喜欢的事',
            onAction: () => context.go('/chat'),
          ),
        ],
      );
    }
    final petName = context.watch<PetState>().pet?.name ?? '它';
    const groups = ['待你确认', '关于你', '关于我们', '它形成的习惯'];
    return ListView(
      key: const Key('relationship-memory-page'),
      padding: const EdgeInsets.fromLTRB(
        AppSpacing.page,
        AppSpacing.lg,
        AppSpacing.page,
        AppSpacing.xl,
      ),
      children: [
        Text(
          '这些是$petName真正记住的事情。你始终可以确认、修改，或让它忘记。',
          style: Theme.of(context).textTheme.bodyMedium,
        ),
        if (state.memoryError != null) ...[
          const SizedBox(height: AppSpacing.sm),
          Text(
            state.memoryError!,
            key: const Key('relationship-memory-action-error'),
            style: Theme.of(
              context,
            ).textTheme.bodySmall?.copyWith(color: AppColors.error),
          ),
        ],
        for (final group in groups) ...[
          if (state.memories
              .where((item) => item.group == group)
              .isNotEmpty) ...[
            const SizedBox(height: AppSpacing.section),
            SectionHeader(title: group),
            const SizedBox(height: AppSpacing.sm),
            for (final item in state.memories.where(
              (item) => item.group == group,
            ))
              Padding(
                padding: const EdgeInsets.only(bottom: AppSpacing.sm),
                child: _MemoryCard(
                  memory: item,
                  state: state,
                  petNo: petNo,
                  petName: petName,
                ),
              ),
          ],
        ],
      ],
    );
  }
}

class _MemoryCard extends StatelessWidget {
  const _MemoryCard({
    required this.memory,
    required this.state,
    required this.petNo,
    required this.petName,
  });
  final RelationshipMemoryView memory;
  final RelationshipState state;
  final String petNo;
  final String petName;

  @override
  Widget build(BuildContext context) {
    final busy = state.isMemoryBusy(memory.memoryId);
    final confirmed = memory.confirmed;
    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(
                confirmed
                    ? (memory.important
                          ? Icons.star_rounded
                          : Icons.bookmark_added_outlined)
                    : Icons.help_outline_rounded,
                color: confirmed && memory.important
                    ? AppColors.warning
                    : AppColors.primary,
              ),
              const SizedBox(width: AppSpacing.sm),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      memory.group,
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    Text(
                      confirmed
                          ? (memory.important ? '已确认 · 已设为重要' : '已确认')
                          : '待你确认',
                      key: Key('relationship-memory-status-${memory.memoryId}'),
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                  ],
                ),
              ),
              if (busy)
                const SizedBox(
                  width: AppSizes.inlineProgress,
                  height: AppSizes.inlineProgress,
                  child: CircularProgressIndicator(strokeWidth: 2),
                ),
            ],
          ),
          const SizedBox(height: AppSpacing.xs),
          Text(memory.content, style: Theme.of(context).textTheme.bodyLarge),
          if (confirmed) ...[
            const SizedBox(height: AppSpacing.xs),
            Text(
              '这是你确认让$petName记住的一件事。',
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ],
          const SizedBox(height: AppSpacing.sm),
          if (!confirmed)
            FilledButton.tonal(
              onPressed: busy
                  ? null
                  : () => state.confirm(petNo, memory.memoryId),
              child: const Text('确认记住'),
            )
          else
            Wrap(
              spacing: AppSpacing.xs,
              runSpacing: AppSpacing.xs,
              children: [
                FilledButton.tonalIcon(
                  onPressed: busy ? null : () => _edit(context),
                  icon: const Icon(Icons.edit_outlined, size: 18),
                  label: const Text('修改'),
                ),
                OutlinedButton.icon(
                  onPressed: busy
                      ? null
                      : () => state.important(
                          petNo,
                          memory.memoryId,
                          !memory.important,
                        ),
                  icon: Icon(
                    memory.important
                        ? Icons.star_rounded
                        : Icons.star_border_rounded,
                    size: 18,
                  ),
                  label: Text(memory.important ? '已设为重要' : '设为重要'),
                ),
              ],
            ),
          if (!confirmed)
            TextButton(
              onPressed: busy ? null : () => _edit(context),
              child: const Text('先修改'),
            ),
          const Divider(height: AppSpacing.lg),
          Align(
            alignment: Alignment.centerRight,
            child: TextButton.icon(
              onPressed: busy ? null : () => _forget(context),
              style: TextButton.styleFrom(
                foregroundColor: Theme.of(context).colorScheme.error,
                visualDensity: VisualDensity.compact,
              ),
              icon: const Icon(Icons.delete_outline_rounded, size: 18),
              label: Text(confirmed ? '忘记这件事' : '不记住'),
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _edit(BuildContext context) async {
    final next = await showDialog<String>(
      context: context,
      builder: (_) => _EditMemoryDialog(initialValue: memory.content),
    );
    if (next != null && next.trim().isNotEmpty && context.mounted) {
      await state.update(petNo, memory, next.trim());
    }
  }

  Future<void> _forget(BuildContext context) async {
    final accepted = await showDialog<bool>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(memory.confirmed ? '让它忘记这件事？' : '不记住这件事？'),
        content: Text(
          memory.confirmed ? '忘记后，它之后的聊天不会再使用这条记忆。' : '它不会把这件事当作长期记忆。',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog, false),
            child: const Text('取消'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialog, true),
            style: TextButton.styleFrom(
              foregroundColor: Theme.of(context).colorScheme.error,
            ),
            child: Text(memory.confirmed ? '忘记这件事' : '不记住'),
          ),
        ],
      ),
    );
    if (accepted == true && context.mounted) {
      await state.forget(petNo, memory.memoryId);
    }
  }
}

/// Owns its controller for the complete lifetime of the dialog route.  A
/// dialog's `Future` completes before its reverse transition has removed the
/// text field, so disposing a controller in the caller can leave the route
/// rebuilding with a disposed listenable.
class _EditMemoryDialog extends StatefulWidget {
  const _EditMemoryDialog({required this.initialValue});

  final String initialValue;

  @override
  State<_EditMemoryDialog> createState() => _EditMemoryDialogState();
}

class _EditMemoryDialogState extends State<_EditMemoryDialog> {
  late final TextEditingController _controller = TextEditingController(
    text: widget.initialValue,
  );

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
    title: const Text('修改这件事'),
    content: TextField(
      controller: _controller,
      maxLength: 240,
      autofocus: true,
      decoration: const InputDecoration(hintText: '用你自己的话写下来'),
    ),
    actions: [
      TextButton(
        onPressed: () => Navigator.pop(context),
        child: const Text('取消'),
      ),
      TextButton(
        onPressed: () => Navigator.pop(context, _controller.text),
        child: const Text('保存'),
      ),
    ],
  );
}
