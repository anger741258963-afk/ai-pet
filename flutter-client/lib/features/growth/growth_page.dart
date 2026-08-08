import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/formatters/app_date_formatter.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../features/auth/auth_state.dart';
import '../../features/profile/profile_overview_state.dart';
import '../../models/api_models.dart';

class GrowthPage extends StatefulWidget {
  const GrowthPage({super.key});

  @override
  State<GrowthPage> createState() => _GrowthPageState();
}

class _GrowthPageState extends State<GrowthPage> {
  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final auth = context.read<AuthState>();
    final state = context.read<ProfileOverviewState>();
    if (auth.petNo != null && state.overview == null && !state.loading) {
      Future<void>.microtask(() => state.load(auth.petNo!));
    }
  }

  @override
  Widget build(BuildContext context) {
    final profile = context.watch<ProfileOverviewState>();
    final petNo = context.read<AuthState>().petNo;
    final overview = profile.overview;
    if (overview == null) {
      return SecondaryPageScaffold(
        title: '成长记录',
        fallbackLocation: '/profile',
        body: profile.loading
            ? const LoadingState(message: '成长记录正在准备中…')
            : ErrorState(
                message: '暂时没有加载到资料，请检查网络后重试。',
                onRetry: () {
                  if (petNo != null) profile.load(petNo);
                },
              ),
      );
    }
    final pet = overview.pet;
    final milestones = overview.milestones;
    final recentChanges = milestones.take(3).toList();
    return SecondaryPageScaffold(
      title: '${pet.name}的成长',
      fallbackLocation: '/profile',
      body: RefreshIndicator(
        onRefresh: () => petNo == null ? Future.value() : profile.load(petNo),
        child: ListView(
          key: const Key('growth-page'),
          padding: const EdgeInsets.fromLTRB(
            AppSpacing.page,
            AppSpacing.sm,
            AppSpacing.page,
            AppSpacing.xl,
          ),
          children: [
            AppCard(
              color: AppColors.lilac,
              child: Row(
                children: [
                  const PetAvatar(size: AppSizes.growthPetVisual),
                  const SizedBox(width: AppSpacing.md),
                  Expanded(
                    child: Text(
                      pet.name,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.titleLarge,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: AppSpacing.lg),
            const SectionHeader(title: '当前关系'),
            const SizedBox(height: AppSpacing.sm),
            AppCard(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    pet.relationshipStageDisplayName,
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  if (pet.relationshipStageDescription.isNotEmpty) ...[
                    const SizedBox(height: AppSpacing.xs),
                    Text(pet.relationshipStageDescription),
                  ],
                  const SizedBox(height: AppSpacing.sm),
                  Text(
                    milestones.isEmpty
                        ? '${pet.name}还在慢慢了解你。再相处几天，它的习惯和变化会慢慢出现在这里。'
                        : '${pet.name}已经把你们一起经历的事放在心上，也在慢慢形成自己的习惯。',
                  ),
                  const SizedBox(height: AppSpacing.sm),
                  Text(
                    '已经陪伴 ${pet.companionDays} 天',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                ],
              ),
            ),
            const SizedBox(height: AppSpacing.section),
            const SectionHeader(title: '最近变化'),
            const SizedBox(height: AppSpacing.sm),
            if (recentChanges.isEmpty)
              AppCard(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '还没有新的变化',
                      style: Theme.of(context).textTheme.titleMedium,
                    ),
                    const SizedBox(height: AppSpacing.xs),
                    Text('再相处几天，${pet.name}的习惯和变化会慢慢出现在这里。'),
                    const SizedBox(height: AppSpacing.md),
                    OutlinedButton.icon(
                      onPressed: () => context.go('/chat'),
                      icon: const Icon(Icons.chat_bubble_outline),
                      label: Text('去陪陪${pet.name}'),
                    ),
                  ],
                ),
              )
            else
              for (final milestone in recentChanges)
                Padding(
                  padding: const EdgeInsets.only(bottom: AppSpacing.sm),
                  child: _MilestoneCard(milestone: milestone, compact: true),
                ),
            if (milestones.isNotEmpty) ...[
              const SizedBox(height: AppSpacing.section),
              const SectionHeader(title: '成长轨迹'),
              const SizedBox(height: AppSpacing.sm),
              for (final milestone in milestones)
                Padding(
                  padding: const EdgeInsets.only(bottom: AppSpacing.sm),
                  child: _MilestoneCard(milestone: milestone),
                ),
            ],
          ],
        ),
      ),
    );
  }
}

class _MilestoneCard extends StatelessWidget {
  const _MilestoneCard({required this.milestone, this.compact = false});
  final ProfileMilestoneView milestone;
  final bool compact;
  @override
  Widget build(BuildContext context) {
    final canOpen =
        milestone.relatedMemoryId != null ||
        milestone.relatedEventRecordId != null;
    return AppCard(
      child: InkWell(
        onTap: !canOpen
            ? null
            : () {
                if (milestone.relatedMemoryId != null) {
                  context.push('/memories/${milestone.relatedMemoryId}');
                } else {
                  context.push('/events/${milestone.relatedEventRecordId}');
                }
              },
        child: Row(
          children: [
            Icon(
              compact ? Icons.auto_awesome_outlined : Icons.timeline_rounded,
              color: AppColors.lavender,
            ),
            const SizedBox(width: AppSpacing.sm),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    milestone.title,
                    style: Theme.of(context).textTheme.bodyLarge,
                  ),
                  if (milestone.occurredAt != null)
                    Text(
                      compact
                          ? AppDateFormatter.relative(milestone.occurredAt!)
                          : AppDateFormatter.monthDay(milestone.occurredAt!),
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                ],
              ),
            ),
            if (canOpen) const Icon(Icons.chevron_right_rounded),
          ],
        ),
      ),
    );
  }
}
