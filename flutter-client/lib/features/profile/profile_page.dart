import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';
import '../auth/auth_state.dart';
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
            const PageHeader(title: '我的', subtitle: '管理宠物与账号资料。'),
            const SectionHeader(title: '我的宠物'),
            const SizedBox(height: AppSpacing.sm),
            _PetProfileCard(
              loading: state.loading,
              error: state.error,
              pet: overview?.pet,
              onRetry: () => _refresh(context),
            ),
            const SizedBox(height: AppSpacing.section),
            const SectionHeader(title: '陪伴与回忆'),
            const SizedBox(height: AppSpacing.sm),
            _ProfileGroup(
              children: [
                _ProfileEntry(
                  key: const Key('profile-shared-memories-entry'),
                  icon: Icons.auto_awesome_outlined,
                  label: '我们的时光',
                  onTap: () => context.push('/memories'),
                ),
                _ProfileEntry(
                  key: const Key('profile-relationship-memories-entry'),
                  icon: Icons.psychology_alt_outlined,
                  label: '它记得的事',
                  onTap: () => context.push('/profile/remembered'),
                ),
              ],
            ),
            const SizedBox(height: AppSpacing.section),
            const SectionHeader(title: '设置'),
            const SizedBox(height: AppSpacing.sm),
            _ProfileGroup(
              children: [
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

class _PetProfileCard extends StatelessWidget {
  const _PetProfileCard({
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
                Text('性格：${value.personalityDisplayName}'),
                Text('已陪伴 ${value.companionDays} 天'),
                const SizedBox(height: AppSpacing.xxs),
                Text(
                  '关系阶段：${value.relationshipStageDisplayName}',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ],
            ),
          ),
          IconButton(
            key: const Key('edit-pet-entry'),
            tooltip: '编辑宠物',
            onPressed: () => context.push('/profile/pet/edit'),
            icon: const Icon(Icons.edit_outlined),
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
  });
  final IconData icon;
  final String label;
  final VoidCallback onTap;
  @override
  Widget build(BuildContext context) => ListTile(
    leading: Icon(icon, color: AppColors.lavender),
    title: Text(label),
    trailing: const Icon(Icons.chevron_right_rounded),
    onTap: onTap,
  );
}
