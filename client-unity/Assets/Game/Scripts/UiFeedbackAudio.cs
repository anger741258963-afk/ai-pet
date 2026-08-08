using UnityEngine;

namespace VirtualAIPet
{
    /// <summary>Small procedural UI feedback; no licensed audio assets are required.</summary>
    public sealed class UiFeedbackAudio : MonoBehaviour
    {
        private AudioSource source;

        private void Awake()
        {
            source = gameObject.AddComponent<AudioSource>();
            source.playOnAwake = false;
            source.volume = 0.16f;
        }

        public void PlaySelect(bool dog)
        {
            float frequency = dog ? 390f : 610f;
            source.PlayOneShot(Tone(frequency, 0.10f));
        }

        public void PlayTap() => source.PlayOneShot(Tone(520f, 0.045f));

        private static AudioClip Tone(float frequency, float seconds)
        {
            int sampleRate = 22050;
            int count = Mathf.CeilToInt(sampleRate * seconds);
            float[] samples = new float[count];
            for (int i = 0; i < count; i++)
            {
                float envelope = 1f - (float)i / count;
                samples[i] = Mathf.Sin(2f * Mathf.PI * frequency * i / sampleRate) * envelope * 0.20f;
            }
            AudioClip clip = AudioClip.Create("ui-feedback", count, 1, sampleRate, false);
            clip.SetData(samples, 0);
            return clip;
        }
    }
}
