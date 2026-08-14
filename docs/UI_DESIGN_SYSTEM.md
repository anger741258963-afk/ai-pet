# VirtualAIPet Flutter UI 基线

当前唯一权威实现为 `flutter-client/lib/core/theme/app_theme.dart`。本文只记录稳定语义，不复制所有组件参数。

## 视觉方向

温暖、安静、低压力的陪伴产品。奶油背景与纸张卡片承载内容，薰衣草紫用于主要动作，珊瑚色只表达有限注意力。宠物和关系事实优先于统计或运营信息。

## 语义 Token

| 语义 | 当前实现 |
| --- | --- |
| 页面背景 | `AppColors.background` / cream |
| 卡片表面 | `AppColors.surface` / paper |
| 主动作 | `AppColors.primary` / lavender |
| 次级强调 | `AppColors.secondary` / coral |
| 主/次/弱文字 | `textPrimary` / `textSecondary` / `textSubtle` |
| 事件关注 | `eventAttention`，不得替代普通状态 |
| 宠物舞台 | `petStageSurface` + `onPetStage` |
| 错误/成功/警告 | `error` / `success` / `warning` |

## 布局与交互

- 间距使用 `AppSpacing`，圆角使用 `AppRadii`，尺寸使用 `AppSizes`；功能页不新增私有常量替代全局语义。
- 主导航高度与 Safe Area 由 Shell 统一处理；小屏页面必须允许滚动，不使用单设备高度假设。
- 卡片整体可点击时不再添加重复 CTA。
- 一页只保留一个明确的视觉主角或大卡；弱信息降低字号和颜色，不以更多卡片制造层级。
- 图标不是唯一线索，关键操作必须有中文标签或可访问语义。
- 动画只表达状态变化；恢复的静态气泡不得触发 Talking，也不得覆盖睡眠、休息或外出事实。

## 禁止

- 不展示内部枚举、关系分数、偏好 score、evidence count、等级或进度条。
- 不用事件关注色覆盖正常 location/behavior。
- 不在 Flutter 根据 event code、认识天数或文案猜事实。
- 不为截图伪造关系阶段、偏好、事件或 Care 可用性。
