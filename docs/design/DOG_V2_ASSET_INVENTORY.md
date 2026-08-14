# DOG V2 素材清单

更新时间：2026-08-13  
Flutter 目录：`flutter-client/assets/pets/dog_v2/`

## 结论

| 分类 | 数量 | 说明 |
| --- | ---: | --- |
| 仓库内 DOG V2 文件 | 57 | 包括正式素材、原始分层、参考图、图集和配置 |
| `pubspec.yaml` 正式声明 | 22 | 21 张 PNG + 1 个 JSON，约 2.5 MB |
| 当前运行时实际选择或绘制 | 19 | 正式角色、头像、状态头、眨眼和说话素材 |
| 已打包但当前未直接选择 | 3 | `expression_open`、`head_state_open`、`layout_manifest` |
| 仓库保留但未打包 | 35 | 原始 Rig 分层、参考视图、pose sheet、atlas 等 |

当前 DOG V2 使用两套统一注册表：

- `DogAssetRegistry`：静态全身图、头像和头像表情。
- `DogAssetRegistryV2`：首页、Touch/Care 等大尺寸角色的 Flutter 混合分层渲染。

## 一、当前运行时实际使用的素材

### 1. 静态全身与头像

目录：`assets/pets/dog_v2/`

| 文件 | 尺寸 | 用途 |
| --- | --- | --- |
| `reference_full_character.png` | 240x325 | 静态全身基准；头像或分层加载失败时的 DOG V2 fallback |
| `expression_neutral.png` | 155x200 | 默认头像、聊天 Header/气泡、我的页和宠物资料 |
| `expression_happy.png` | 155x200 | 开心、摸头、摸脸头像 |
| `expression_sad.png` | 155x200 | 难过头像 |
| `expression_worried.png` | 155x200 | 担心头像 |
| `expression_sleepy.png` | 165x200 | 困倦、睡眠、陪伴、进食头像 |
| `expression_curious.png` | 154x200 | 好奇、行走头像 |
| `expression_excited.png` | 160x200 | 兴奋、陪玩头像 |

### 2. Flutter 大角色混合分层

目录：`assets/pets/dog_v2/layers_v2/`，所有 PNG 都是 1024x1024 RGBA 对齐画布。

| 文件 | 用途 |
| --- | --- |
| `reference_full_character_1024.png` | 当前正式下半身轮廓、尾巴和全身 fallback；保证角色比例与身份稳定 |
| `head_state_neutral.png` | 默认、进食头部 |
| `head_state_happy.png` | 开心、摸头、摸脸头部 |
| `head_state_worried.png` | 担心头部 |
| `head_state_sleepy.png` | 困倦、睡眠、陪伴头部 |
| `head_state_sad.png` | 难过头部 |
| `head_state_curious.png` | 好奇、行走头部 |
| `head_state_excited.png` | 兴奋、陪玩头部 |
| `eyelid_left.png` | 左眼眨眼覆盖层 |
| `eyelid_right.png` | 右眼眨眼覆盖层 |
| `mouth_open.png` | 不规则说话节奏的张嘴覆盖层 |

当前正式 renderer 没有使用独立 `body_base.png` 和 `tail.png`。视觉 QA 发现其拼接会改变锁定轮廓并产生颈部/尾根接缝，因此改用正式参考图的遮罩下半身和尾巴。

## 二、已打包但当前没有业务状态直接选择

| 文件 | 当前状态 | 建议 |
| --- | --- | --- |
| `expression_open.png` | 在头像资源集合和 `pubspec.yaml` 中，但 `avatarAsset()` 没有状态映射 | 可保留为后续说话头像；若继续 Feature Freeze，可在发版包体优化时移除 |
| `layers_v2/head_state_open.png` | 在运行时资源集合中，但 `headFor()` 没有状态映射；当前说话使用 `mouth_open.png` | 不要与嘴型覆盖层同时启用，避免整头切换抖动 |
| `layers_v2/layout_manifest.json` | 已打包，测试会验证；renderer 当前使用代码内的已审计几何值 | 保留作素材版本和坐标追溯依据 |

## 三、仓库保留但未进入正式 App 包的源素材

这些文件用于后续美术修订、Rig 或身份核对。当前 `pubspec.yaml` 没有声明它们。

### 1. 原始 Rig 分层（22 张）

```text
body.png
head.png
ear_left.png
ear_right.png
eyebrow_left.png
eyebrow_right.png
eye_left.png
eye_right.png
pupil_left.png
pupil_right.png
eyelid_left.png
eyelid_right.png
mouth_neutral.png
mouth_happy.png
mouth_open.png
mouth_sad.png
paw_front_left.png
paw_front_right.png
paw_back_left.png
paw_back_right.png
tail.png
bandana.png
```

注意：这套根目录分层与 `layers_v2/` 不是同一运行时坐标系统，不能跨目录混拼。

### 2. 参考与制作文件（11 个）

```text
reference_front.png
reference_3q.png
reference_side.png
reference_back.png
expression_sheet.png
pose_sheet.png
asset_atlas.png
manifest.json
animation_spec.json
asset_report.json
README.txt
```

`pose_sheet.png` 中虽然有横卧候选，但未能可靠保持正式蓝色领巾和角色身份，所以当前没有从中截取假睡姿。

### 3. `layers_v2` 中未打包的候选层（2 张）

```text
layers_v2/body_base.png
layers_v2/tail.png
```

两张文件继续保留给未来 Rig，但当前生产代码不加载。

## 四、状态到素材映射

| DOG 状态 | 大角色头部 | 头像 |
| --- | --- | --- |
| `neutral` | `head_state_neutral` | `expression_neutral` |
| `happy` | `head_state_happy` | `expression_happy` |
| `excited` | `head_state_excited` | `expression_excited` |
| `worried` | `head_state_worried` | `expression_worried` |
| `sad` | `head_state_sad` | `expression_sad` |
| `curious` | `head_state_curious` | `expression_curious` |
| `sleepy` / `sleeping` | `head_state_sleepy` | `expression_sleepy` |
| `walking` | `head_state_curious` | `expression_curious` |
| `playing` | `head_state_excited` | `expression_excited` |
| `eating` | `head_state_neutral` | `expression_sleepy` |
| `headTouch` / `cheekTouch` | `head_state_happy` | `expression_happy` |
| `keepCompany` | `head_state_sleepy` | `expression_sleepy` |

所有大角色状态共同使用 `reference_full_character_1024.png` 的正式下半身和尾巴；眨眼只叠加左右 eyelid，说话只叠加 `mouth_open.png`。

## 五、使用位置

- 领养页 DOG 预览：大角色混合分层。
- 首页三类场景：大角色混合分层 + 场景共享背景。
- Touch / Care / Interaction：大角色混合分层。
- 事件正式角色展示：大角色混合分层，状态由业务 presentation 决定。
- 聊天 Header、聊天气泡头像：静态 expression 头像。
- 我的页关系卡、宠物资料：静态 expression 头像。
- 共同回忆或列表中的紧凑 DOG thumbnail：静态 expression 头像。

湖边小屋、薄雾森林、睡觉角落背景位于 `assets/backgrounds/scenes/`，由猫狗共享，因此不计入 DOG 专属素材数量。

## 六、正式资源入口

```text
flutter-client/pubspec.yaml
flutter-client/lib/pet/config/dog_asset_registry.dart
flutter-client/lib/pet/animation/dog/dog_asset_registry_v2.dart
flutter-client/lib/pet/animation/dog/dog_layered_view.dart
```

新增或替换 DOG 素材时应先更新统一 registry 和 `pubspec.yaml`，不要在具体页面硬编码路径。
