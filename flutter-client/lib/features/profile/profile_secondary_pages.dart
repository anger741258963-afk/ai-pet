import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../services/app_services.dart';
import '../auth/auth_state.dart';
import '../home/pet_state.dart';
import 'profile_overview_state.dart';

class EditPetPage extends StatefulWidget {
  const EditPetPage({super.key});

  @override
  State<EditPetPage> createState() => _EditPetPageState();
}

class _EditPetPageState extends State<EditPetPage> {
  late final TextEditingController name = TextEditingController(
    text: context.read<PetState>().pet?.name ?? '',
  );

  @override
  void dispose() {
    name.dispose();
    super.dispose();
  }

  Future<void> save() async {
    final petNo = context.read<AuthState>().petNo;
    final pet = context.read<PetState>();
    if (petNo == null || name.text.trim().isEmpty || pet.loading) return;
    final success = await pet.rename(petNo, name.text);
    if (!mounted) return;
    if (success) {
      await context.read<ProfileOverviewState>().load(petNo);
      if (!mounted) return;
      context.pop();
    } else {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(pet.error ?? '宠物名称暂时没有保存')));
    }
  }

  @override
  Widget build(BuildContext context) {
    final pet = context.watch<PetState>();
    return SecondaryPageScaffold(
      title: '编辑宠物',
      fallbackLocation: '/profile',
      body: ListView(
        key: const Key('edit-pet-page'),
        padding: const EdgeInsets.all(AppSpacing.page),
        children: [
          const Center(child: PetAvatar(size: 86)),
          const SizedBox(height: AppSpacing.lg),
          TextField(
            key: const Key('edit-pet-name'),
            controller: name,
            maxLength: 16,
            decoration: const InputDecoration(labelText: '宠物名称'),
          ),
          const SizedBox(height: AppSpacing.md),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('宠物资料', style: Theme.of(context).textTheme.titleMedium),
                const SizedBox(height: AppSpacing.xs),
                Text('类型：${pet.pet?.petType.label ?? '暂未记录'}'),
                Text('性格：${pet.pet?.personality ?? '暂未记录'}'),
                const SizedBox(height: AppSpacing.xs),
                Text(
                  '性格由领养时的选择决定，当前只读。',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.lg),
          PrimaryButton(
            label: '保存',
            loading: pet.loading,
            onPressed: pet.loading ? null : save,
          ),
        ],
      ),
    );
  }
}

class PrivacyDataPage extends StatelessWidget {
  const PrivacyDataPage({super.key});

  @override
  Widget build(BuildContext context) => SecondaryPageScaffold(
    title: '数据与隐私',
    fallbackLocation: '/profile',
    body: ListView(
      key: const Key('privacy-data-page'),
      padding: const EdgeInsets.all(AppSpacing.page),
      children: [
        const AppCard(
          child: Text('我们会保存宠物资料、聊天记录与共同回忆，用于保持连续的陪伴体验。登录凭证保存在设备的安全存储中。'),
        ),
        const SizedBox(height: AppSpacing.md),
        SecondaryButton(
          label: '查看隐私政策',
          onPressed: () => context.push('/legal/privacy'),
        ),
        const SizedBox(height: AppSpacing.sm),
        SecondaryButton(
          label: '查看用户协议',
          onPressed: () => context.push('/legal/terms'),
        ),
      ],
    ),
  );
}

class AccountSettingsPage extends StatelessWidget {
  const AccountSettingsPage({super.key});

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final userNo = auth.userNo;
    final abbreviated = userNo == null || userNo.length <= 10
        ? userNo
        : '${userNo.substring(0, 6)}…${userNo.substring(userNo.length - 4)}';
    return SecondaryPageScaffold(
      title: '账号与安全',
      fallbackLocation: '/profile',
      body: ListView(
        key: const Key('account-settings-page'),
        padding: const EdgeInsets.all(AppSpacing.page),
        children: [
          AppCard(
            child: Row(
              children: [
                const Icon(Icons.badge_outlined),
                const SizedBox(width: AppSpacing.md),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [const Text('账号标识'), Text(abbreviated ?? '暂无')],
                  ),
                ),
                IconButton(
                  tooltip: '复制账号标识',
                  onPressed: userNo == null
                      ? null
                      : () async {
                          await Clipboard.setData(ClipboardData(text: userNo));
                          if (context.mounted) {
                            ScaffoldMessenger.of(context).showSnackBar(
                              const SnackBar(content: Text('已复制账号标识')),
                            );
                          }
                        },
                  icon: const Icon(Icons.copy_outlined),
                ),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.md),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('登录方式', style: Theme.of(context).textTheme.titleSmall),
                const SizedBox(height: AppSpacing.xs),
                Text(auth.mockAccount == null ? '设备登录' : '密码登录'),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class AboutPetPage extends StatelessWidget {
  const AboutPetPage({super.key});

  @override
  Widget build(BuildContext context) => SecondaryPageScaffold(
    title: '关于 Virtual AI Pet',
    fallbackLocation: '/profile',
    body: ListView(
      key: const Key('about-page'),
      padding: const EdgeInsets.all(AppSpacing.page),
      children: [
        AppCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Virtual AI Pet ${context.read<AppServices>().config.appVersion}',
              ),
              const SizedBox(height: AppSpacing.sm),
              const Text('一只会主动找你、记得你、拥有连续故事的 AI 宠物。'),
            ],
          ),
        ),
        const SizedBox(height: AppSpacing.md),
        SecondaryButton(
          label: '查看用户协议',
          onPressed: () => context.push('/legal/terms'),
        ),
        const SizedBox(height: AppSpacing.sm),
        SecondaryButton(
          label: '查看隐私政策',
          onPressed: () => context.push('/legal/privacy'),
        ),
      ],
    ),
  );
}
