import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/formatters/app_date_formatter.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';
import '../auth/auth_state.dart';
import '../home/pet_state.dart';
import 'profile_overview_state.dart';

class ProfilePage extends StatefulWidget {
  const ProfilePage({super.key});

  @override
  State<ProfilePage> createState() => _ProfilePageState();
}

class _ProfilePageState extends State<ProfilePage> {
  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final auth = context.read<AuthState>();
    final overview = context.read<ProfileOverviewState>();
    if (auth.petNo != null && overview.overview == null && !overview.loading) {
      Future<void>.microtask(() => overview.load(auth.petNo!));
    }
  }

  Future<void> _refresh(BuildContext context) async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo != null) await context.read<ProfileOverviewState>().load(petNo);
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final state = context.watch<ProfileOverviewState>();
    final overview = state.overview;
    final currentPet = context.watch<PetState>().pet;
    final petName = overview?.pet.name ?? currentPet?.name ?? '它';
    final recentMoment = overview == null || overview.milestones.isEmpty
        ? null
        : overview.milestones.first;
    return AppScaffold(
      body: RefreshIndicator(
        onRefresh: () => _refresh(context),
        child: ListView(
          key: const Key('profile-page'),
          padding: const EdgeInsets.fromLTRB(
            AppSpacing.page,
            AppSpacing.lg,
            AppSpacing.page,
            AppSpacing.xxl,
          ),
          children: [
            PageHeader(title: '我和$petName', subtitle: '你们认识的日子，都慢慢放在这里。'),
            const SectionHeader(title: '我们的关系'),
            const SizedBox(height: AppSpacing.sm),
            _RelationshipOverviewCard(
              loading: state.loading,
              error: state.error,
              pet: overview?.pet,
              onRetry: () => _refresh(context),
            ),
            const SizedBox(height: AppSpacing.section),
            const SectionHeader(title: '我们的时光'),
            const SizedBox(height: AppSpacing.sm),
            _ProfileGroup(
              children: [
                _ProfileEntry(
                  key: const Key('profile-shared-memories-entry'),
                  icon: Icons.auto_awesome_outlined,
                  label: recentMoment?.title ?? '还在等待第一段共同回忆',
                  subtitle: recentMoment?.occurredAt == null
                      ? '以后一起经历的小事，会留在这里。'
                      : '最近的一段时光 · ${AppDateFormatter.monthDay(recentMoment!.occurredAt!)}',
                  onTap: () => _openMoment(context, recentMoment),
                ),
              ],
            ),
            const SizedBox(height: AppSpacing.section),
            const SectionHeader(title: '它记得的事'),
            const SizedBox(height: AppSpacing.sm),
            _ProfileGroup(
              children: [
                _ProfileEntry(
                  key: const Key('profile-relationship-memories-entry'),
                  icon: Icons.psychology_alt_outlined,
                  label: '看看$petName记住的事',
                  subtitle: '你告诉它的重要事情。',
                  onTap: () => context.push('/profile/remembered'),
                ),
              ],
            ),
            const SizedBox(height: AppSpacing.section),
            const SectionHeader(title: '资料与设置'),
            const SizedBox(height: AppSpacing.sm),
            _ProfileGroup(
              children: [
                _ProfileEntry(
                  key: const Key('edit-pet-entry'),
                  icon: Icons.pets_outlined,
                  label: '宠物资料',
                  subtitle:
                      '${currentPet?.petType.label ?? '宠物'} · ${overview?.pet.personalityDisplayName ?? '性格加载中'}',
                  onTap: () => context.push('/profile/pet/edit'),
                ),
                _ProfileEntry(
                  key: const Key('profile-account-entry'),
                  icon: Icons.manage_accounts_outlined,
                  label: '账号与安全',
                  onTap: () => context.push('/profile/account'),
                ),
                _ProfileEntry(
                  key: const Key('profile-about-entry'),
                  icon: Icons.info_outline_rounded,
                  label: '关于 Virtual AI Pet',
                  onTap: () => context.push('/profile/about'),
                ),
              ],
            ),
            const SizedBox(height: AppSpacing.xl),
            SecondaryButton(
              label: '退出登录',
              icon: Icons.logout,
              onPressed: auth.userNo == null
                  ? null
                  : () => _confirmLogout(context),
            ),
          ],
        ),
      ),
    );
  }

  void _openMoment(BuildContext context, ProfileMilestoneView? moment) {
    if (moment?.relatedMemoryId case final memoryId?) {
      context.push('/memories/$memoryId');
    } else if (moment?.relatedEventRecordId case final eventId?) {
      context.push('/events/$eventId');
    } else {
      context.push('/memories');
    }
  }

  Future<void> _confirmLogout(BuildContext context) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('退出登录？'),
        content: const Text('退出后，你需要重新登录才能继续查看陪伴记录。'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, false),
            child: const Text('取消'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('退出登录'),
          ),
        ],
      ),
    );
    if (confirmed != true || !context.mounted) return;
    await context.read<AuthState>().clearAuthentication();
    if (context.mounted) context.go('/auth');
  }
}

class _RelationshipOverviewCard extends StatelessWidget {
  const _RelationshipOverviewCard({
    required this.loading,
    required this.error,
    required this.pet,
    required this.onRetry,
  });
  final bool loading;
  final String? error;
  final ProfilePetOverviewView? pet;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    if (pet == null) {
      return AppCard(
        child: loading
            ? const Text('正在读取宠物资料…')
            : Row(
                children: [
                  Expanded(child: Text(error ?? '暂时没有加载到宠物资料。')),
                  TextButton(onPressed: onRetry, child: const Text('重试')),
                ],
              ),
      );
    }
    final value = pet!;
    return AppCard(
      key: const Key('profile-relationship-overview'),
      child: Row(
        children: [
          const PetAvatar(size: 68),
          const SizedBox(width: AppSpacing.md),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  value.name,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                const SizedBox(height: AppSpacing.xxs),
                Text(
                  '我们认识第 ${value.companionDays} 天',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                const SizedBox(height: AppSpacing.xs),
                Text(
                  value.relationshipStageDescription,
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _ProfileGroup extends StatelessWidget {
  const _ProfileGroup({required this.children});
  final List<Widget> children;
  @override
  Widget build(BuildContext context) => AppCard(
    padding: EdgeInsets.zero,
    child: Column(
      children: [
        for (var i = 0; i < children.length; i++) ...[
          children[i],
          if (i < children.length - 1) const Divider(),
        ],
      ],
    ),
  );
}

class _ProfileEntry extends StatelessWidget {
  const _ProfileEntry({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.subtitle,
  });
  final IconData icon;
  final String label;
  final String? subtitle;
  final VoidCallback onTap;
  @override
  Widget build(BuildContext context) => Semantics(
    button: true,
    label: subtitle == null ? label : '$label，$subtitle',
    child: ListTile(
      leading: Icon(icon, color: AppColors.lavender),
      title: Text(label),
      subtitle: subtitle == null ? null : Text(subtitle!),
      trailing: const Icon(Icons.chevron_right_rounded),
      onTap: onTap,
    ),
  );
}
