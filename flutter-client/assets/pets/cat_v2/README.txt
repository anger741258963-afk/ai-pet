CAT V2 Flutter Assets — DOG V2 Architecture Compatible

目标：
直接复用 DOG V2 已验证成功的 Flutter Native Hybrid Animation 架构。

正式运行时建议只打包：
- 根目录 reference + 8 expression
- layers_v2 的 12 PNG + layout_manifest.json
即：21 PNG + 1 JSON

架构：
Locked full-body reference
+ state head
+ eyelid blink/slow blink
+ irregular mouth talking
+ Flutter micro motion / Care reaction

不要：
- 用独立 body/tail 重新拼整只猫
- 将 pose_sheet / atlas 直接塞进正式 App
- 复制 DOG 的大幅 bounce/摇尾表达
- 使用 Rive

猫的动画重点：
- slow blink
- head tilt
- chin-up on head touch
- cheek lean on cheek touch
- quiet settle on keep company
- subtle tail-tip behavior（只有独立 tail 素材通过 QA 才启用）

`layers_v2` 中的细 overlay 已按统一 1024 canvas 做候选对齐，
Codex 必须先做 simulator visual QA，再决定最终几何值。
