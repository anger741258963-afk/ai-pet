import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../services/app_services.dart';
import '../auth/auth_state.dart';
import '../home/pet_state.dart';
import '../profile/profile_overview_state.dart';

class SettingsPage extends StatefulWidget {
  const SettingsPage({super.key});
  @override
  State<SettingsPage> createState() => _SettingsPageState();
}

class _SettingsPageState extends State<SettingsPage> {
  final clockController = TextEditingController();
  String? result;
  bool busy = false;

  @override
  void initState() {
    super.initState();
    clockController.text = DateTime.now().toIso8601String();
  }

  @override
  void dispose() {
    clockController.dispose();
    super.dispose();
  }

  Future<void> action(Future<String> Function() operation) async {
    setState(() {
      busy = true;
      result = null;
    });
    try {
      final message = await operation();
      if (mounted) setState(() => result = message);
    } catch (failure) {
      if (mounted) setState(() => result = failure.toString());
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final services = context.read<AppServices>();
    final auth = context.watch<AuthState>();
    final currentPet = context.watch<PetState>().pet;
    final profile = context.watch<ProfileOverviewState>().overview;
    return SecondaryPageScaffold(
      title: '设置',
      fallbackLocation: '/profile',
      body: ListView(
        key: const Key('settings-page'),
        padding: const EdgeInsets.all(AppSpacing.page),
        children: [
          const SectionHeader(title: '宠物'),
          const SizedBox(height: AppSpacing.sm),
          _SettingsGroup(
            children: [
              _SettingsEntry(
                key: const Key('settings-pet-profile-entry'),
                icon: Icons.pets_outlined,
                title: '宠物资料',
                subtitle:
                    '${currentPet?.petType.label ?? '宠物'} · ${profile?.pet.personalityDisplayName ?? currentPet?.personality ?? '性格加载中'}',
                onTap: () => context.push('/profile/pet/edit'),
              ),
            ],
          ),
          const SizedBox(height: AppSpacing.section),
          const SectionHeader(title: '账号'),
          const SizedBox(height: AppSpacing.sm),
          _SettingsGroup(
            children: [
              _SettingsEntry(
                key: const Key('settings-account-entry'),
                icon: Icons.manage_accounts_outlined,
                title: '账号与安全',
                subtitle: auth.isAuthenticated ? '已安全登录' : '未登录',
                onTap: () => context.push('/profile/account'),
              ),
              _SettingsEntry(
                key: const Key('settings-privacy-entry'),
                icon: Icons.shield_outlined,
                title: '数据与隐私',
                onTap: () => context.push('/profile/privacy'),
              ),
            ],
          ),
          const SizedBox(height: AppSpacing.section),
          const SectionHeader(title: '其他'),
          const SizedBox(height: AppSpacing.sm),
          _SettingsGroup(
            children: [
              _SettingsEntry(
                icon: Icons.description_outlined,
                title: '用户协议',
                onTap: () => context.push('/legal/terms'),
              ),
              _SettingsEntry(
                icon: Icons.privacy_tip_outlined,
                title: '隐私政策',
                onTap: () => context.push('/legal/privacy'),
              ),
              _SettingsEntry(
                key: const Key('settings-about-entry'),
                icon: Icons.info_outline_rounded,
                title: '关于 Virtual AI Pet',
                onTap: () => context.push('/profile/about'),
              ),
            ],
          ),
          const SizedBox(height: AppSpacing.xl),
          SecondaryButton(
            key: const Key('settings-logout'),
            label: '退出登录',
            icon: Icons.logout,
            onPressed: auth.userNo == null || busy
                ? null
                : () => _confirmLogout(context),
          ),
          if (services.config.isDevelopment) ...[
            const SizedBox(height: AppSpacing.section),
            WarmCard(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text('开发调试', style: Theme.of(context).textTheme.titleLarge),
                  const SizedBox(height: 8),
                  Text('环境：${services.config.environment}'),
                  Text('后端：${services.config.apiBaseUrl}'),
                  const Text('认证：Bearer Token 已隐藏，不会写入日志'),
                  const SizedBox(height: 14),
                  OutlinedButton(
                    onPressed: busy
                        ? null
                        : () => action(() async {
                            final health = await services.gateway.health();
                            return 'Health：${health.status}';
                          }),
                    child: const Text('Health 检查'),
                  ),
                  OutlinedButton(
                    onPressed: busy || auth.petNo == null
                        ? null
                        : () => action(() async {
                            final state = await services.gateway.advance(
                              auth.petNo!,
                            );
                            services.home.useState(state);
                            return '时间已推进 10 分钟';
                          }),
                    child: const Text('推进时间 10 分钟'),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    controller: clockController,
                    decoration: const InputDecoration(
                      labelText: 'DevClock ISO 时间',
                    ),
                  ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: OutlinedButton(
                          onPressed: busy
                              ? null
                              : () => action(() async {
                                  final value = await services.gateway
                                      .setDevClock(clockController.text.trim());
                                  return 'DevClock：${value ?? '已设置'}';
                                }),
                          child: const Text('设置时钟'),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: OutlinedButton(
                          onPressed: busy
                              ? null
                              : () => action(() async {
                                  await services.gateway.resetDevClock();
                                  return 'DevClock 已重置';
                                }),
                          child: const Text('重置时钟'),
                        ),
                      ),
                    ],
                  ),
                  OutlinedButton(
                    onPressed: busy || auth.petNo == null
                        ? null
                        : () => action(() async {
                            final date = DateFormat(
                              'yyyy-MM-dd',
                            ).format(DateTime.now());
                            await services.gateway.generateDiary(
                              auth.petNo!,
                              date,
                            );
                            await services.diary.load(auth.petNo!);
                            return '已请求生成 $date 的日记';
                          }),
                    child: const Text('生成或刷新今日日记'),
                  ),
                  OutlinedButton(
                    onPressed: busy || auth.petNo == null
                        ? null
                        : () => action(() async {
                            final usage = await services.gateway.aiUsage(
                              auth.petNo!,
                            );
                            return '今日已记录 ${usage.requestCount} 次生成请求';
                          }),
                    child: const Text('查看每日额度使用'),
                  ),
                  if (result != null) ...[
                    const SizedBox(height: 8),
                    Text(
                      result!,
                      key: const Key('dev-result'),
                      style: const TextStyle(color: AppColors.pine),
                    ),
                  ],
                ],
              ),
            ),
          ],
        ],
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

class _SettingsGroup extends StatelessWidget {
  const _SettingsGroup({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Material(
    color: Theme.of(context).colorScheme.surface.withValues(alpha: .62),
    shape: RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(AppRadii.large),
      side: BorderSide(color: AppColors.border.withValues(alpha: .7)),
    ),
    clipBehavior: Clip.antiAlias,
    child: Column(
      children: [
        for (var index = 0; index < children.length; index++) ...[
          children[index],
          if (index < children.length - 1) const Divider(height: 1),
        ],
      ],
    ),
  );
}

class _SettingsEntry extends StatelessWidget {
  const _SettingsEntry({
    super.key,
    required this.icon,
    required this.title,
    required this.onTap,
    this.subtitle,
  });

  final IconData icon;
  final String title;
  final String? subtitle;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => Semantics(
    button: true,
    label: subtitle == null ? title : '$title，$subtitle',
    child: ListTile(
      leading: Icon(icon, color: AppColors.lavenderDark),
      title: Text(title),
      subtitle: subtitle == null ? null : Text(subtitle!),
      trailing: const Icon(Icons.chevron_right_rounded),
      onTap: onTap,
    ),
  );
}
