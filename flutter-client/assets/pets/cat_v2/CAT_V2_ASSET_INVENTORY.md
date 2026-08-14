# CAT V2 素材清单（DOG V2 同构版）

## 正式建议
CAT V2 采用与 DOG V2 相同的双注册表 / Hybrid Renderer 思路：

- 根目录：静态全身 fallback + expression avatar。
- `layers_v2/`：1024×1024 对齐画布的大角色 Hybrid 渲染。
- 正式大角色不要拼独立 body/tail；以 `reference_full_character_1024.png` 锁定身体、尾巴和身份轮廓。
- 状态主要切换 `head_state_*`。
- Blink 仅叠加 `eyelid_left/right`。
- Talking 仅叠加 `mouth_open`。
- 原始 Rig 分层、pose sheet、atlas 只作为仓库源素材，不建议进入 pubspec。

## 推荐正式 pubspec 集合
与 DOG V2 对齐：21 张 PNG + 1 个 `layout_manifest.json`。

根目录 9 PNG：
- reference_full_character.png
- expression_neutral.png
- expression_happy.png
- expression_sad.png
- expression_worried.png
- expression_sleepy.png
- expression_curious.png
- expression_excited.png
- expression_open.png

layers_v2 12 PNG + 1 JSON：
- reference_full_character_1024.png
- head_state_neutral.png
- head_state_happy.png
- head_state_worried.png
- head_state_sleepy.png
- head_state_sad.png
- head_state_curious.png
- head_state_excited.png
- head_state_open.png
- eyelid_left.png
- eyelid_right.png
- mouth_open.png
- layout_manifest.json

## 特别提醒
本资源包已经按 DOG V2 的实现模式预处理，但 `head_state_* / eyelid / mouth` 的最终 overlay geometry 仍应由 Codex 在 iPhone 16 Pro 模拟器上做 identity/alignment QA 后再冻结。猫的高价值行为是“慢眨眼、轻歪头、脸颊贴近”，不要简单复制狗的 bounce / tail-wag 风格。
