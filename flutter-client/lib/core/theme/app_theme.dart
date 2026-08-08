import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

abstract final class AppColors {
  static const cream = Color(0xFFFAF7F2);
  static const creamStrong = Color(0xFFF4EDE6);
  static const paper = Color(0xFFFFFEFC);
  static const lavender = Color(0xFF8265E6);
  static const lavenderDark = Color(0xFF6547C9);
  static const lilac = Color(0xFFF0EBFC);
  static const lilacStrong = Color(0xFFE3D9FA);
  static const peach = Color(0xFFFFEFE7);
  static const rose = Color(0xFFF5DDEA);
  static const ink = Color(0xFF2E2938);
  static const secondaryText = Color(0xFF7D7589);
  static const subtleText = Color(0xFFA39BAE);
  static const border = Color(0xFFE9E1EF);
  static const success = Color(0xFF5FA873);
  static const warning = Color(0xFFE3A23B);
  static const warningSoft = Color(0xFFFFF4DE);
  static const error = Color(0xFFC95F6B);

  // Semantic tokens. Keep feature code expressed in product meaning so palette
  // changes remain centralized here.
  static const background = cream;
  static const surface = paper;
  static const surfaceMuted = lilac;
  static const primary = lavender;
  static const primaryStrong = lavenderDark;
  static const primaryContainer = lilac;
  static const secondary = coral;
  static const secondaryContainer = peach;
  static const textPrimary = ink;
  static const textSecondary = secondaryText;
  static const textSubtle = subtleText;
  static const outline = border;
  static const onAccent = Colors.white;
  static const eventAttention = coral;
  static const eventAttentionContainer = peach;
  static const moodPositive = success;
  static const moodCalm = lavender;
  static const moodNeedsCare = coral;
  static const messageUser = primary;
  static const messagePet = surface;
  static const messageSystem = background;
  static const petStageSurface = Color(0xFF17132B);
  static const petStageHighlight = Color(0xFF252044);
  static const petStageShadow = Color(0xFF090812);
  static const onPetStage = Color(0xFFF8F5FF);
  static const onPetStageMuted = Color(0xFFCEC5E8);

  // Compatibility aliases used by the already migrated business pages.
  static const fog = lilac;
  static const mint = lilac;
  static const pine = lavender;
  static const pineDark = lavenderDark;
  static const coral = Color(0xFFE98A73);
}

abstract final class AppSpacing {
  static const xxs = 4.0;
  static const xs = 8.0;
  static const sm = 12.0;
  static const md = 16.0;
  static const lg = 20.0;
  static const xl = 24.0;
  static const xxl = 32.0;
  static const page = 20.0;
  static const section = 24.0;
}

abstract final class AppRadii {
  static const chatTail = 4.0;
  static const small = 10.0;
  static const medium = 14.0;
  static const large = 20.0;
  static const xlarge = 28.0;
  static const pill = 999.0;
}

abstract final class AppMotion {
  static const fast = Duration(milliseconds: 160);
  static const normal = Duration(milliseconds: 260);
  static const slow = Duration(milliseconds: 420);
  static const streamingStep = Duration(milliseconds: 28);
}

abstract final class AppCurves {
  static const standard = Curves.easeInOut;
  static const emphasized = Curves.easeOutBack;
}

abstract final class AppSizes {
  static const petHero = 184.0;
  static const homePetVisual = 176.0;
  static const homePetVisualExpanded = 276.0;
  static const homeSceneHeight = 236.0;
  static const homeSpeechTail = 12.0;
  static const growthPetVisual = 96.0;
  static const diaryPetVisual = 200.0;
  static const diaryPetVisualAspectRatio = 1.95;
  static const primaryNavigationBar = 68.0;
  static const compactControl = 48.0;
  static const messageStatusTapTarget = 44.0;
  static const inlineProgress = 18.0;
  static const statusIcon = 13.0;
  static const actionIcon = 20.0;
  static const chatAvatar = 32.0;
  static const chatComposerMinHeight = 52.0;
  static const quickQuestionRail = 56.0;
  static const userBubbleWidthFactor = 0.74;
  static const petBubbleWidthFactor = 0.82;
}

abstract final class AppShadows {
  static const card = <BoxShadow>[
    BoxShadow(color: Color(0x0A0E0920), blurRadius: 16, offset: Offset(0, 5)),
  ];

  static const floating = <BoxShadow>[
    BoxShadow(color: Color(0x145E46B7), blurRadius: 22, offset: Offset(0, 8)),
  ];
}

ThemeData buildAppTheme() {
  const scheme = ColorScheme.light(
    primary: AppColors.primary,
    onPrimary: AppColors.onAccent,
    primaryContainer: AppColors.primaryContainer,
    onPrimaryContainer: AppColors.textPrimary,
    secondary: AppColors.secondary,
    onSecondary: AppColors.onAccent,
    secondaryContainer: AppColors.secondaryContainer,
    onSecondaryContainer: AppColors.textPrimary,
    surface: AppColors.surface,
    onSurface: AppColors.textPrimary,
    error: AppColors.error,
    outline: AppColors.border,
  );

  final textTheme = const TextTheme(
    displaySmall: TextStyle(
      fontSize: 31,
      height: 1.14,
      fontWeight: FontWeight.w800,
      letterSpacing: -0.8,
      color: AppColors.ink,
    ),
    headlineMedium: TextStyle(
      fontSize: 27,
      height: 1.18,
      fontWeight: FontWeight.w800,
      letterSpacing: -0.5,
      color: AppColors.ink,
    ),
    headlineSmall: TextStyle(
      fontSize: 22,
      height: 1.24,
      fontWeight: FontWeight.w700,
      color: AppColors.ink,
    ),
    titleLarge: TextStyle(
      fontSize: 19,
      height: 1.3,
      fontWeight: FontWeight.w700,
      color: AppColors.ink,
    ),
    titleMedium: TextStyle(
      fontSize: 16,
      height: 1.35,
      fontWeight: FontWeight.w700,
      color: AppColors.ink,
    ),
    titleSmall: TextStyle(
      fontSize: 15,
      height: 1.4,
      fontWeight: FontWeight.w600,
      color: AppColors.ink,
    ),
    bodyLarge: TextStyle(fontSize: 16, height: 1.55, color: AppColors.ink),
    bodyMedium: TextStyle(
      fontSize: 14,
      height: 1.48,
      color: AppColors.secondaryText,
    ),
    bodySmall: TextStyle(
      fontSize: 12,
      height: 1.4,
      color: AppColors.subtleText,
    ),
    labelLarge: TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
    labelMedium: TextStyle(fontSize: 13, fontWeight: FontWeight.w600),
  );

  return ThemeData(
    useMaterial3: true,
    colorScheme: scheme,
    scaffoldBackgroundColor: AppColors.background,
    splashFactory: InkSparkle.splashFactory,
    textTheme: textTheme,
    appBarTheme: const AppBarTheme(
      elevation: 0,
      scrolledUnderElevation: 0,
      centerTitle: false,
      backgroundColor: Colors.transparent,
      foregroundColor: AppColors.ink,
      surfaceTintColor: Colors.transparent,
      systemOverlayStyle: SystemUiOverlayStyle.dark,
      titleTextStyle: TextStyle(
        color: AppColors.ink,
        fontSize: 20,
        fontWeight: FontWeight.w700,
      ),
    ),
    cardTheme: const CardThemeData(
      color: AppColors.paper,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        side: BorderSide(color: AppColors.border),
        borderRadius: BorderRadius.all(Radius.circular(AppRadii.large)),
      ),
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: AppColors.paper,
      contentPadding: const EdgeInsets.symmetric(
        horizontal: AppSpacing.md,
        vertical: 15,
      ),
      hintStyle: const TextStyle(color: AppColors.subtleText),
      labelStyle: const TextStyle(color: AppColors.secondaryText),
      border: OutlineInputBorder(
        borderRadius: BorderRadius.circular(AppRadii.medium),
        borderSide: const BorderSide(color: AppColors.border),
      ),
      enabledBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(AppRadii.medium),
        borderSide: const BorderSide(color: AppColors.border),
      ),
      focusedBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(AppRadii.medium),
        borderSide: const BorderSide(color: AppColors.lavender, width: 1.8),
      ),
      errorBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(AppRadii.medium),
        borderSide: const BorderSide(color: AppColors.error),
      ),
    ),
    elevatedButtonTheme: ElevatedButtonThemeData(
      style: ElevatedButton.styleFrom(
        minimumSize: const Size(48, 52),
        padding: const EdgeInsets.symmetric(horizontal: AppSpacing.lg),
        elevation: 0,
        backgroundColor: AppColors.lavender,
        foregroundColor: Colors.white,
        disabledBackgroundColor: AppColors.lilacStrong,
        disabledForegroundColor: AppColors.subtleText,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppRadii.medium),
        ),
      ),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
        minimumSize: const Size(48, 50),
        padding: const EdgeInsets.symmetric(horizontal: AppSpacing.lg),
        foregroundColor: AppColors.lavenderDark,
        side: const BorderSide(color: AppColors.lilacStrong),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppRadii.medium),
        ),
      ),
    ),
    textButtonTheme: TextButtonThemeData(
      style: TextButton.styleFrom(foregroundColor: AppColors.lavenderDark),
    ),
    chipTheme: const ChipThemeData(
      backgroundColor: AppColors.paper,
      selectedColor: AppColors.lilac,
      side: BorderSide(color: AppColors.border),
      shape: StadiumBorder(),
      labelStyle: TextStyle(
        color: AppColors.ink,
        fontSize: 13,
        fontWeight: FontWeight.w600,
      ),
    ),
    navigationBarTheme: const NavigationBarThemeData(
      height: AppSizes.primaryNavigationBar,
      elevation: 0,
      backgroundColor: AppColors.paper,
      indicatorColor: AppColors.lilac,
      labelTextStyle: WidgetStatePropertyAll(
        TextStyle(fontSize: 11, fontWeight: FontWeight.w600),
      ),
    ),
    dividerTheme: const DividerThemeData(
      color: AppColors.border,
      thickness: 1,
      space: 1,
    ),
  );
}
