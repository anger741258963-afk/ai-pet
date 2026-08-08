using System;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace VirtualAIPet
{
    // Runtime UGUI component factory kept separate from page flow and API coordination.
    public sealed partial class AppController
    {
        private void Toast(string message)
        {
            RectTransform toast = Panel(screen, "Toast", new Vector2(.18f, .50f), new Vector2(.82f, .57f), Ink, 28);
            Label(toast, message, 23, Color.white, TextAnchor.MiddleCenter, Vector2.zero, Vector2.one, FontStyle.Bold);
            Destroy(toast.gameObject, 2.2f);
        }

        private RectTransform Panel(Transform parent, string name, Vector2 min, Vector2 max, Color color, float radius)
        {
            RectTransform rect = CreateRect(name, parent, min, max);
            Image image = rect.gameObject.AddComponent<Image>();
            image.color = color;
            if (radius > 0) image.sprite = RuntimeRoundedSprite.Create((int)radius);
            return rect;
        }

        private RectTransform CreateRect(string name, Transform parent, Vector2 min, Vector2 max)
        {
            GameObject value = new GameObject(name, typeof(RectTransform));
            RectTransform rect = value.GetComponent<RectTransform>();
            rect.SetParent(parent, false);
            rect.anchorMin = min;
            rect.anchorMax = max;
            rect.offsetMin = Vector2.zero;
            rect.offsetMax = Vector2.zero;
            return rect;
        }

        private Text Label(Transform parent, string value, int size, Color color, TextAnchor alignment,
            Vector2 min, Vector2 max, FontStyle style)
        {
            RectTransform rect = CreateRect("Label", parent, min, max);
            Text text = rect.gameObject.AddComponent<Text>();
            text.font = font;
            text.text = value;
            text.fontSize = size;
            text.color = color;
            text.alignment = alignment;
            text.fontStyle = style;
            text.horizontalOverflow = HorizontalWrapMode.Wrap;
            text.verticalOverflow = VerticalWrapMode.Truncate;
            return text;
        }

        private void ScrollableDiaryBody(Transform parent, string value, Vector2 min, Vector2 max)
        {
            RectTransform viewport = CreateRect("DiaryScrollViewport", parent, min, max);
            Image viewportImage = viewport.gameObject.AddComponent<Image>();
            viewportImage.color = new Color(1f, 1f, 1f, .01f);
            Mask mask = viewport.gameObject.AddComponent<Mask>();
            mask.showMaskGraphic = false;

            RectTransform content = CreateRect("DiaryScrollContent", viewport, Vector2.zero, Vector2.one);
            content.anchorMin = new Vector2(0f, 1f);
            content.anchorMax = new Vector2(1f, 1f);
            content.pivot = new Vector2(.5f, 1f);
            content.sizeDelta = new Vector2(0f, Mathf.Max(420f, value.Length * 3.8f));

            Text text = Label(content, value, 26, Ink, TextAnchor.UpperLeft, Vector2.zero, Vector2.one, FontStyle.Normal);
            text.verticalOverflow = VerticalWrapMode.Overflow;

            ScrollRect scroll = viewport.gameObject.AddComponent<ScrollRect>();
            scroll.viewport = viewport;
            scroll.content = content;
            scroll.horizontal = false;
            scroll.vertical = true;
            scroll.movementType = ScrollRect.MovementType.Clamped;
            scroll.scrollSensitivity = 28f;
        }

        private Button Button(Transform parent, string label, Vector2 min, Vector2 max, Color color,
            UnityEngine.Events.UnityAction action, int size = 27, Color? textColor = null)
        {
            RectTransform rect = Panel(parent, "Button", min, max, color, UiDesignTokens.RadiusLarge);
            Button button = rect.gameObject.AddComponent<Button>();
            button.targetGraphic = rect.GetComponent<Image>();
            ColorBlock colors = button.colors;
            colors.highlightedColor = Color.Lerp(color, Color.white, .18f);
            colors.pressedColor = color == Pine ? UiDesignTokens.PrimaryActionPressed : Color.Lerp(color, Color.black, .12f);
            button.colors = colors;
            button.onClick.AddListener(() =>
            {
                feedbackAudio?.PlayTap();
                action?.Invoke();
            });
            Text text = Label(rect, label, size, textColor ?? Color.white, TextAnchor.MiddleCenter,
                new Vector2(.04f, .04f), new Vector2(.96f, .96f), FontStyle.Bold);
            text.gameObject.name = "Label";
            return button;
        }

        private void SetButtonEnabled(Button button, bool enabled, string enabledLabel, string disabledLabel)
        {
            if (button == null) return;
            button.interactable = enabled;
            Image image = button.GetComponent<Image>();
            if (image != null) image.color = enabled ? Pine : UiDesignTokens.PrimaryActionDisabled;
            Text label = button.transform.Find("Label")?.GetComponent<Text>();
            if (label == null) return;
            label.text = enabled ? enabledLabel : disabledLabel;
            label.color = enabled ? Color.white : new Color(Ink.r, Ink.g, Ink.b, .58f);
        }

        private InputField Input(Transform parent, string placeholder, Vector2 min, Vector2 max)
        {
            RectTransform rect = Panel(parent, "NameInput", min, max, UiDesignTokens.InputBackground, UiDesignTokens.RadiusLarge);
            Outline outline = rect.gameObject.AddComponent<Outline>();
            outline.effectColor = new Color(Pine.r, Pine.g, Pine.b, .16f);
            outline.effectDistance = new Vector2(1.5f, -1.5f);
            InputField input = rect.gameObject.AddComponent<InputField>();
            Text value = Label(rect, "", 29, Ink, TextAnchor.MiddleLeft, new Vector2(.06f, .08f), new Vector2(.94f, .92f), FontStyle.Normal);
            Text hint = Label(rect, placeholder, 25, new Color(Pine.r, Pine.g, Pine.b, .65f), TextAnchor.MiddleLeft, new Vector2(.06f, .08f), new Vector2(.94f, .92f), FontStyle.Normal);
            input.textComponent = value;
            input.placeholder = hint;
            input.characterLimit = 16;
            EventTrigger trigger = rect.gameObject.AddComponent<EventTrigger>();
            AddFocusTrigger(trigger, EventTriggerType.Select, () => outline.effectColor = new Color(Pine.r, Pine.g, Pine.b, .72f));
            AddFocusTrigger(trigger, EventTriggerType.Deselect, () => outline.effectColor = new Color(Pine.r, Pine.g, Pine.b, .16f));
            return input;
        }

        private InputField AdoptionNameInput(Transform parent, string placeholder, Vector2 min, Vector2 max)
        {
            RectTransform rect = Panel(parent, "AdoptionNameInput", min, max, Color.white, UiDesignTokens.RadiusMedium);
            Outline outline = rect.gameObject.AddComponent<Outline>();
            outline.effectColor = new Color(Pine.r, Pine.g, Pine.b, .28f);
            outline.effectDistance = new Vector2(1.5f, -1.5f);
            InputField input = rect.gameObject.AddComponent<InputField>();
            Text value = Label(rect, "", 28, Ink, TextAnchor.MiddleLeft, new Vector2(.055f, .10f), new Vector2(.945f, .90f), FontStyle.Normal);
            Text hint = Label(rect, placeholder, 24, new Color(Pine.r, Pine.g, Pine.b, .82f), TextAnchor.MiddleLeft, new Vector2(.055f, .10f), new Vector2(.945f, .90f), FontStyle.Normal);
            input.textComponent = value;
            input.placeholder = hint;
            input.characterLimit = 24;
            EventTrigger trigger = rect.gameObject.AddComponent<EventTrigger>();
            AddFocusTrigger(trigger, EventTriggerType.Select, () => outline.effectColor = new Color(Pine.r, Pine.g, Pine.b, .78f));
            AddFocusTrigger(trigger, EventTriggerType.Deselect, () => outline.effectColor = new Color(Pine.r, Pine.g, Pine.b, .28f));
            return input;
        }

        private static void AddFocusTrigger(EventTrigger trigger, EventTriggerType type, Action action)
        {
            EventTrigger.Entry entry = new EventTrigger.Entry { eventID = type };
            entry.callback.AddListener(_ => action());
            trigger.triggers.Add(entry);
        }

        private void Chip(Transform parent, string value, Vector2 min, Vector2 max, Color color)
        {
            RectTransform chip = Panel(parent, "Chip", min, max, color, UiDesignTokens.RadiusPill);
            Label(chip, value, 22, Ink, TextAnchor.MiddleCenter, Vector2.zero, Vector2.one, FontStyle.Bold);
        }

        private void ProgressBar(Transform parent, float value, Vector2 min, Vector2 max)
        {
            RectTransform track = Panel(parent, "EnergyTrack", min, max, Fog, UiDesignTokens.RadiusSmall);
            RectTransform fill = Panel(track, "EnergyFill", Vector2.zero, new Vector2(Mathf.Clamp01(value), 1f), Gold, UiDesignTokens.RadiusSmall);
            fill.anchorMax = new Vector2(Mathf.Clamp01(value), 1f);
        }
    }
}
