import '../../features/onboarding/onboarding_state.dart';

String onboardingPath(OnboardingStep step) => switch (step) {
  OnboardingStep.pet => '/onboarding/pet',
  OnboardingStep.profile => '/onboarding/profile',
  OnboardingStep.firstChat => '/onboarding/first-chat',
  OnboardingStep.firstMemory => '/onboarding/first-memory',
  OnboardingStep.complete => '/home',
};

String? appRouteRedirect({
  required String path,
  required bool bootstrapCompleted,
  required bool authenticated,
  required bool hasPet,
  required OnboardingStep onboardingStep,
  String? requestedTarget,
}) {
  final safeTarget = requestedTarget != null && requestedTarget.startsWith('/')
      ? requestedTarget
      : null;
  final isAuth = path == '/auth' || path.startsWith('/auth/');
  final isOnboarding = path.startsWith('/onboarding/');

  if (!bootstrapCompleted) {
    if (path == '/splash') return null;
    return '/splash?target=${Uri.encodeComponent(path)}';
  }
  if (!authenticated) {
    if (isAuth || path.startsWith('/legal/')) return null;
    return '/auth?from=${Uri.encodeComponent(safeTarget ?? path)}';
  }
  if (!hasPet) {
    if (path == '/onboarding/pet' || path == '/onboarding/profile') {
      return null;
    }
    final suffix = safeTarget == null
        ? ''
        : '?from=${Uri.encodeComponent(safeTarget)}';
    return '/onboarding/pet$suffix';
  }
  if (onboardingStep != OnboardingStep.complete) {
    final expected = onboardingPath(onboardingStep);
    if (path == expected) return null;
    final suffix = safeTarget == null
        ? ''
        : '?from=${Uri.encodeComponent(safeTarget)}';
    return '$expected$suffix';
  }
  if (path == '/splash' || isAuth || isOnboarding || path == '/') {
    return safeTarget ?? '/home';
  }
  return null;
}
