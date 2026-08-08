# VirtualAIPet UI Design System v1

## Direction

Warm, quiet companion product. Use warm paper surfaces, deep teal actions, restrained coral emphasis and ink-green text. The pet remains the primary visual anchor.

## Semantic Tokens

| Token | Current Unity semantic |
| --- | --- |
| BackgroundPrimary | Cream |
| SurfacePrimary | Paper |
| TextPrimary | Ink |
| TextSecondary | Pine with reduced opacity |
| PrimaryAction | Pine |
| SecondaryAction | Fog |
| Accent | Coral |
| BorderSubtle | Mint/Fog |
| Status | Pine |
| StoryClue | muted blue (existing scene glow) |

## Type And Shape

- Display: 40-46; page title: 28-36; card title: 20-29; body: 18-22; caption: 15-17.
- Spacing: 4, 8, 12, 16, 20, 24, 32.
- Radius: 8, 12, 16, 20; pill only for concise status.
- One primary action per surface. Coral is emphasis, not a competing action colour.

## Icons And Sound

- Navigation uses concise Unicode glyphs plus Chinese labels, so icon recognition is never the only cue.
- Icons are generated from runtime text and shapes; no competitor icon package or illustration asset is imported.
- `UiFeedbackAudio` synthesizes short low-volume tones at runtime. Cat and dog selection use distinct pitches, while normal buttons use one neutral tap tone.
- Feedback is optional decoration: every interaction remains understandable without sound.
