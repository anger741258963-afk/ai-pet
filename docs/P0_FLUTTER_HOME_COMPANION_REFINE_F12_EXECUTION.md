# P0-FLUTTER-HOME-COMPANION-REFINE-F12 执行记录

**日期：** 2026-07-19  
**状态：** PASS

## 原因与目标

旧首页把宠物场景、独立“此刻陪在你身边”回复卡、回忆、快捷问题和折叠聊天入口串在同一个滚动列表中。用户先看到长状态文字和连续卡片，必须滑到底部才可聊天；同一状态还会在标题、宠物卡和回复卡中重复出现。

本轮将首页收敛为：简短问候/标题、一个宠物场景、最多一张当前最重要内容卡，以及始终可见的聊天 Dock。没有改动后端世界事实、事件语义或聊天接口。

## 最终结构

```text
时间问候 + 两行以内标题
宠物场景卡（Rive、一个说话气泡、地点/心情）
当前最重要的一件事（可选且只能一张）
固定 Dock：最多两条快捷问题 + 输入框
MainShell 的主导航
```

- 已删除独立“此刻陪在你身边”卡及其专属占位。
- 标题由 `HomeContentResolver` 生成，例如“{宠物名}发现了一件事”“{宠物名}在外面探索”；`Text` 限制为两行并省略长名称。
- `PetHeroCard` 内部同时放置 `PetRiveView`、白色两行气泡（带尾巴）与状态标签；点击气泡进入完整聊天页。
- 场景高度使用全局 `AppSizes.homeSceneHeight = 236`，宠物保持 `Fit.contain`，视觉主体为 176，不裁切。

## HomeViewModel 与内容优先级

`HomeContentResolver` 仅接收当前 `PetSnapshot`、服务端确认的最近共同回忆，以及本次页面内最新快速聊天回复：

1. 主内容：待建议事件 > 事件结果 > 非今日想法的主动消息 > 最近共同回忆 > 隐藏。
2. 气泡：本次快速聊天回复 > 非事件结果的主动消息 > 待建议事件提问 > 今日想法 > 集中状态自然文案。
3. 快捷问题由同一快照重建，最多两条；待建议、外出、回家后不会沿用过期的出发问题。

快速聊天回复只保留在场景气泡，带 `sourceType/sourceId`，不会变成第二张回复卡，也不会被当作服务端主动消息。事件、地点、标签和主要内容均由同一最新快照派生。

## 固定聊天与 Rive 联动

首页内层 `AppScaffold.bottomNavigationBar` 承载 `_HomeChatDock`，外层仍由 `MainShell` 管理真实 `NavigationBar`。因此 Dock 不参与 `home-scroll`，始终位于主导航上方；`SafeArea` 只承担 Dock 的必要内边距，未增加设备固定高度。

键盘指标由 `WidgetsBindingObserver` 重新布局，Dock 从平台 `View` 读取真实 inset：键盘打开隐藏快捷问题、输入框上移；收起后恢复。输入支持 1～3 行、真实宠物名、服务端策略限制和额度禁用。

发送流程为：`thinking` → 服务端确认 → `talking` + 气泡逐字出现 → `happy`。页面销毁或进入后台时会取消/完成定时器；发送失败和安全提示不会另建回复卡。

## 最近回忆与页面密度

最近回忆只在没有待处理事件、结果或主动消息时出现，使用一行标题/摘要的紧凑卡；有更高优先级内容时完全隐藏。无任何主内容时不渲染兜底空卡，滚动区只保留场景所需内容。

本轮只新增并复用全局尺寸 Token：`homePetVisual`、`homeSceneHeight`、`homeSpeechTail`；没有创建首页局部色板、字体、圆角、阴影或动画时间。

## 自动化验证

- `flutter pub get`：PASS。
- `dart format .`：PASS（80 files，0 changed）。
- `flutter analyze`：PASS（0 issues）。
- `flutter test`：PASS（146 tests）。
- `home_content_resolver_test.dart`：覆盖主内容优先级、单一气泡来源、回家后问题刷新、中文标点和状态事实一致性。
- `home_page_test.dart`：覆盖两行标题、独立陪伴卡删除、气泡归属、唯一主卡、固定输入、滚动、键盘、发送回复唯一展示以及 Rive `thinking → talking → happy`。
- `responsive_layout_test.dart`：以 360×800、390×844、430×932 逻辑视口验证输入框位于主导航上方且无 overflow。

## 实机模拟器验收

在 iOS 18.6 iPhone 16 Pro（402×874 逻辑尺寸）用真实 Spring Boot/MySQL 接口运行首页，确认首屏、键盘和快速聊天回复：

- [普通状态首屏](verification/p0_f12_402x874_normal.png)：宠物优先、气泡属于场景、输入框无需滚动即可见。
- [键盘打开](verification/p0_f12_402x874_keyboard.png)：快捷问题隐藏，输入框位于键盘上方，未与导航重叠。
- [快速回复完成](verification/p0_f12_402x874_reply.png)：真实接口回复仅更新宠物气泡，没有独立回复卡。

360×800、390×844、430×932 使用 Flutter Widget 渲染测试覆盖；当前已安装 iOS runtime 的实际测试设备为 402×874，三套逻辑尺寸均无 overflow 且 Dock 与主导航的相对位置一致。

## 尚未完成的问题

无本轮范围内遗留项。F10 的共同回忆/剧情规则工作仍按其自身阶段保持 `IN PROGRESS`，本轮没有将其标记为完成。
