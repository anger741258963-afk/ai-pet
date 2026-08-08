import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../services/app_services.dart';
import '../bootstrap/bootstrap_state.dart';

class LoginPage extends StatefulWidget {
  const LoginPage({super.key});

  @override
  State<LoginPage> createState() => _LoginPageState();
}

class _LoginPageState extends State<LoginPage> {
  bool agreed = false;

  Future<void> _deviceLogin() async {
    if (!agreed) {
      _showMessage(context, '请先阅读并同意隐私政策和用户协议');
      return;
    }
    context.read<PetAnimationController>().showThinking();
    try {
      await context.read<BootstrapState>().loginWithDevice();
      if (mounted) context.read<PetAnimationController>().showHappy();
    } catch (_) {
      if (!mounted) return;
      context.read<PetAnimationController>().showSad();
      _showMessage(context, context.read<BootstrapState>().error ?? '暂时无法登录');
    }
  }

  @override
  Widget build(BuildContext context) {
    final bootstrap = context.watch<BootstrapState>();
    return AppScaffold(
      body: ListView(
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.page,
          AppSpacing.xl,
          AppSpacing.page,
          AppSpacing.xl,
        ),
        children: [
          const Center(
            child: PetAnimatedView(size: 108, borderRadius: AppRadii.pill),
          ),
          const SizedBox(height: AppSpacing.lg),
          Text(
            '欢迎回来',
            key: const Key('auth-title'),
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.headlineMedium,
          ),
          const SizedBox(height: AppSpacing.xs),
          Text(
            '登录后继续你们共同的故事',
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.bodyMedium,
          ),
          const SizedBox(height: AppSpacing.xxl),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                PrimaryButton(
                  key: const Key('device-login-button'),
                  label: bootstrap.loading ? '正在连接…' : '本机安全登录',
                  icon: Icons.shield_outlined,
                  loading: bootstrap.loading,
                  onPressed: _deviceLogin,
                ),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.lg),
          CheckboxListTile(
            key: const Key('agreement-checkbox'),
            value: agreed,
            contentPadding: EdgeInsets.zero,
            controlAffinity: ListTileControlAffinity.leading,
            onChanged: (value) => setState(() => agreed = value ?? false),
            title: Wrap(
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                const Text('我已阅读并同意'),
                TextButton(
                  onPressed: () => context.push('/legal/privacy'),
                  child: const Text('隐私政策'),
                ),
                const Text('与'),
                TextButton(
                  onPressed: () => context.push('/legal/terms'),
                  child: const Text('用户协议'),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class MockLoginPage extends StatefulWidget {
  const MockLoginPage({super.key});

  @override
  State<MockLoginPage> createState() => _MockLoginPageState();
}

class _MockLoginPageState extends State<MockLoginPage> {
  final formKey = GlobalKey<FormState>();
  final account = TextEditingController();
  final password = TextEditingController();
  final nickname = TextEditingController();

  @override
  void initState() {
    super.initState();
    account.text = context.read<AppServices>().auth.mockAccount ?? '';
  }

  @override
  void dispose() {
    account.dispose();
    password.dispose();
    nickname.dispose();
    super.dispose();
  }

  Future<void> submit(bool register) async {
    if (!formKey.currentState!.validate()) return;
    try {
      await context.read<BootstrapState>().loginWithMock(
        account: account.text.trim(),
        password: password.text,
        nickname: nickname.text.trim().isEmpty ? null : nickname.text.trim(),
        register: register,
      );
    } catch (_) {
      if (mounted) {
        _showMessage(context, context.read<BootstrapState>().error ?? '暂时无法登录');
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final busy = context.watch<BootstrapState>().loading;
    return AppScaffold(
      title: '本地测试登录',
      body: Form(
        key: formKey,
        child: ListView(
          padding: const EdgeInsets.all(AppSpacing.page),
          children: [
            const AppCard(
              child: Text('仅用于 local/dev 联调，签发的仍是真实 Bearer Token。'),
            ),
            const SizedBox(height: AppSpacing.lg),
            TextFormField(
              key: const Key('mock-account-input'),
              controller: account,
              decoration: const InputDecoration(
                labelText: '账号',
                hintText: '3-32 位字母、数字或下划线',
              ),
              validator: (value) =>
                  RegExp(r'^[A-Za-z0-9_]{3,32}$').hasMatch(value ?? '')
                  ? null
                  : '账号格式不正确',
            ),
            const SizedBox(height: AppSpacing.sm),
            TextFormField(
              key: const Key('mock-password-input'),
              controller: password,
              obscureText: true,
              decoration: const InputDecoration(labelText: '密码'),
              validator: (value) =>
                  (value?.length ?? 0) >= 4 ? null : '密码至少 4 位',
            ),
            const SizedBox(height: AppSpacing.sm),
            TextFormField(
              controller: nickname,
              decoration: const InputDecoration(labelText: '昵称（注册时可选）'),
            ),
            const SizedBox(height: AppSpacing.lg),
            PrimaryButton(
              label: '登录',
              loading: busy,
              onPressed: () => submit(false),
            ),
            const SizedBox(height: AppSpacing.sm),
            SecondaryButton(label: '注册并登录', onPressed: () => submit(true)),
          ],
        ),
      ),
    );
  }
}

class LegalPage extends StatelessWidget {
  const LegalPage({super.key, required this.title, required this.paragraphs});

  final String title;
  final List<String> paragraphs;

  @override
  Widget build(BuildContext context) => SecondaryPageScaffold(
    title: title,
    fallbackLocation: '/auth',
    body: ListView.separated(
      padding: const EdgeInsets.all(AppSpacing.page),
      itemCount: paragraphs.length,
      separatorBuilder: (_, _) => const SizedBox(height: AppSpacing.md),
      itemBuilder: (context, index) => Text(paragraphs[index]),
    ),
  );
}

void _showMessage(BuildContext context, String message) {
  ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
}
