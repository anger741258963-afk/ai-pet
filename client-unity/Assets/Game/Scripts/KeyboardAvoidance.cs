using UnityEngine;

namespace VirtualAIPet
{
    /// <summary>Keeps a composer above the native keyboard without assuming a device-specific height.</summary>
    [RequireComponent(typeof(RectTransform))]
    public sealed class KeyboardAvoidance : MonoBehaviour
    {
        // QA only: lets the standalone visual runner exercise the same layout path as a native keyboard inset.
        internal static float QaInsetOverride = -1f;
        private RectTransform rectTransform;
        private Vector2 baseAnchorMin;
        private Vector2 baseAnchorMax;

        private void Awake()
        {
            rectTransform = GetComponent<RectTransform>();
            baseAnchorMin = rectTransform.anchorMin;
            baseAnchorMax = rectTransform.anchorMax;
        }

        private void Update()
        {
            if (rectTransform == null || Screen.height <= 0) return;
            float inset = QaInsetOverride >= 0f
                ? QaInsetOverride
                : (TouchScreenKeyboard.visible ? TouchScreenKeyboard.area.height / (float)Screen.height : 0f);
            rectTransform.anchorMin = new Vector2(baseAnchorMin.x, Mathf.Clamp01(baseAnchorMin.y + inset));
            rectTransform.anchorMax = new Vector2(baseAnchorMax.x, Mathf.Clamp01(baseAnchorMax.y + inset));
        }
    }
}
