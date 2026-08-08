using UnityEngine;

namespace VirtualAIPet
{
    /// <summary>Single source of the product's runtime UGUI visual language.</summary>
    public static class UiDesignTokens
    {
        public static readonly Color BackgroundPrimary = Hex("F6F0DF");
        public static readonly Color BackgroundSecondary = Hex("EAF5F0");
        public static readonly Color SurfacePrimary = Hex("FFFCF4");
        public static readonly Color SurfaceSecondary = Hex("F0F5EF");
        public static readonly Color SurfaceElevated = Hex("FFFDF8");
        public static readonly Color TextPrimary = Hex("183B3A");
        public static readonly Color TextSecondary = Hex("4B7773");
        public static readonly Color TextTertiary = Hex("76908C");
        public static readonly Color TextOnPrimary = Color.white;
        public static readonly Color PrimaryAction = Hex("1F6661");
        public static readonly Color PrimaryActionPressed = Hex("174E4A");
        public static readonly Color PrimaryActionDisabled = Hex("C6D8D3");
        public static readonly Color SecondaryAction = Hex("DCE8E1");
        public static readonly Color SecondaryActionPressed = Hex("C8DAD2");
        public static readonly Color Accent = Hex("E98262");
        public static readonly Color BorderSubtle = Hex("C9D8D0");
        public static readonly Color Divider = Hex("DDE7E1");
        public static readonly Color Success = Hex("4E8876");
        public static readonly Color Warning = Hex("B6824E");
        public static readonly Color Error = Hex("B75E5B");
        public static readonly Color Info = Hex("5D8D9C");
        public static readonly Color Status = Hex("B8DDD2");
        public static readonly Color StoryAccent = Hex("E98262");
        public static readonly Color StoryClueAccent = Hex("88ABB5");
        public static readonly Color UserBubble = Hex("1F6661");
        public static readonly Color PetBubble = Hex("DCE8E1");
        public static readonly Color SystemMessageBackground = Hex("EAF5F0");
        public static readonly Color InputBackground = Hex("EEF5F1");
        public static readonly Color Overlay = new Color(0.09f, 0.23f, 0.22f, 0.32f);

        public const int Display = 32;
        public const int PageTitle = 28;
        public const int SectionTitle = 22;
        public const int CardTitle = 19;
        public const int Body = 17;
        public const int BodySecondary = 15;
        public const int Caption = 13;
        public const int ButtonLabel = 17;
        public const int StatusLabel = 15;
        public const int InputText = 17;

        public const int Space4 = 4;
        public const int Space8 = 8;
        public const int Space12 = 12;
        public const int Space16 = 16;
        public const int Space20 = 20;
        public const int Space24 = 24;
        public const int Space32 = 32;
        public const int Space40 = 40;
        public const int RadiusSmall = 8;
        public const int RadiusMedium = 12;
        public const int RadiusLarge = 16;
        public const int RadiusXlarge = 20;
        public const int RadiusPill = 999;

        public const int PrimaryButtonHeight = 56;
        public const int SecondaryButtonHeight = 48;
        public const int CompactButtonHeight = 40;
        public const int IconButtonTouchSize = 44;
        public const int TopBarHeight = 56;
        public const int BottomNavigationHeight = 64;
        public const int ChatComposerMinHeight = 52;
        public const int ChatComposerMaxHeight = 120;
        public const int SuggestionChipMinHeight = 40;
        public const int InputMinHeight = 52;
        public const int CardPadding = 16;
        public const int PageHorizontalPadding = 20;

        public const float ElevationCard = 0.10f;
        public const float ElevationFloating = 0.18f;
        public const float MotionFast = 0.14f;
        public const float MotionNormal = 0.20f;
        public const float MotionSlow = 0.30f;

        private static Color Hex(string value)
        {
            ColorUtility.TryParseHtmlString("#" + value, out Color color);
            return color;
        }
    }
}
