# P0-FLUTTER-HOME-REFINE-F3 / F3.1 执行记录

**日期：** 2026-07-18  
**状态：** PASS

## 1. 结论

本轮已完成 Flutter 首页信息层级、陪伴感和全 App 设计系统一致性收口。首页不再并列展示“今天想说”“当前事件”和三条轮换问题，也不再常驻完整输入框；现在始终只从同一个 `PetSnapshot` 解析出一份主状态、一张主内容卡、最多两条上下文问题和一个默认折叠的聊天入口。

待处理建议是首页最高优先级，直接位于宠物视觉卡下方；事件返回、主动消息、今日想法和确定性兜底按固定顺序互斥展示。未新增业务模块，未修改 Java API、数据库或 Unity。

## 2. 改造前问题定位

改造前首页存在以下真实问题：

- `PetRiveView(size: 245)`、三枚状态标签和大内边距使宠物卡过高，重要事件被推到较深滚动区域。
- “今天想对你说”和 `pendingDecision` 同时出现，待决策事件反而排在主动消息之后。
- 快捷聊天固定显示三条问题和“换一批”，页面选择过多且内容不稳定。
- 完整聊天输入框永久固定在页面底部，与首页主内容长期竞争注意力。
- 主动消息缺失时使用“它正在……”的第三人称猜测文案，与宠物第一人称表达不一致。
- 首页在 Widget 内分别拼接问候、状态、标签、主动消息和事件，没有集中、可测试的内容优先级。
- Rive 文件自身的黑色 artboard 在浅色卡片中形成明显黑方块；原共享容器虽已有深色渐变，但首页卡片底色没有延续该舞台语义。

## 3. 单一快照与真实数据来源

首页只读取 `PetSnapshotController.snapshot`，本次没有新增第二份页面状态或复制业务事实。

| 首页内容 | 来源 | 缺失策略 |
|---|---|---|
| 宠物名 | `PetState -> HomeState.setPetIdentity -> PetSnapshot.petName` | 首页等待快照，不填演示宠物 |
| 地点、动作、心情、外出状态 | `GET /api/pets/{petNo}/state` 对应的 `PetStateView` | 使用既有确定性自然语言映射 |
| 待建议事件 | `PetStateView.pendingDecision` | 缺失时进入下一优先级，不造事件 |
| 事件返回/主动想法 | `PetStateView.proactiveMessage` | 空内容不展示动态事实 |
| 问候 | 客户端当前小时 | 固定时间分段，无随机数 |
| 默认陪伴文案 | 同一快照的地点与动作 | 只描述当前已知状态和用户打开首页这一交互，不虚构经历 |

App 从后台恢复前台时继续由 `VirtualPetApp.didChangeAppLifecycleState` 刷新 `HomeState`。首页解析器随新快照重算；恢复动作不会自动发送聊天，因此不会制造重复用户消息或宠物消息。

## 4. `HomeContentResolver` 决策

新增纯逻辑 `HomeContentResolver`、`HomePresentation`、`HomePrimaryContent` 和结构化状态标签。解析器无网络、Provider、Widget 或随机依赖，可用固定 `PetSnapshot + DateTime` 完整测试。

主内容固定优先级：

1. `pendingDecision`：等待用户建议；
2. `proactiveMessage.type == EVENT_RETURN` 或兼容的事件完成类型：最新事件结果；
3. 重要主动消息；
4. `MEMORY_RECALL`、`THOUGHT`、`DAILY` 等今日想法；
5. 基于当前地点、动作、状态的确定性陪伴兜底。

每次解析只返回一个 `HomePrimaryContent`。待建议事件保留真实 `eventRecordId` 并进入事件详情；其他非兜底主动内容进入聊天页。气泡、文案和问题不从消息位置、卡片顺序或随机数组推断。

状态文案统一为宠物第一人称，例如“我正在湖边小屋考虑要不要外出”；页面标题把同一句结构化状态转换为“栗子正在……”，不会出现标题说休息、宠物卡说外出的冲突。标签固定为地点和心情两枚，动作已经出现在主状态时不会再次以标签重复。

## 5. 首页最终结构

从上到下为：

1. 时间问候；
2. 宠物名 + 当前最重要状态；
3. `PetHeroCard`：Rive、第一人称主状态、地点/心情两枚辅助标签；
4. `PrimaryInteractionCard`：全页唯一主内容；
5. 最多两条与快照相关的问题；
6. 默认折叠的 `CompactChatLauncher`。

已删除“换一批”和问题批次状态。快捷问题点击后执行现有安全发送链路；聊天入口点击后才展开输入框并请求焦点，空内容失焦或成功发送后重新折叠，发送失败则保留输入以便重试。展开后调用 `Scrollable.ensureVisible`，键盘出现时由 Scaffold 的默认 inset 和 ListView 滚动共同保证输入区域可见。

430×932 Widget 布局测试验证宠物卡和唯一主内容卡相邻，主内容进入首屏可见区域；长宠物名不溢出。宠物模型尺寸由 245 调整为共享 token `AppSizes.petHero = 184`，约缩小 24.9%，`Fit.contain` 保持完整比例，不裁切耳朵或尾部。

## 6. 共享组件与 Rive 处理

新增或完成以下共享组件，均位于 `core/widgets/app_components.dart`，不再作为首页私有 Widget：

- `PetHeroCard`
- `PetStatusSummary`
- `PrimaryInteractionCard`
- `CompactChatLauncher`

Rive 审计沿用真实资源结论：`assets/models/pet.riv` 的 artboard 为 `Catbot`，包含 9 个 animation、1 个 state machine；黑色底是资源自身视觉的一部分，不是 Flutter 临时黑色 `Container`。处理方式为：

- 不篡改 `.riv` 文件和状态机；
- `PetRiveView` 保持 `Fit.contain`、圆角裁切和统一内边距；
- 将深紫舞台的渐变颜色移入 `AppColors.petStageHighlight/petStageShadow`；
- 首页整个宠物卡使用 `petStageSurface`，使 artboard 黑底自然融入深紫容器；
- 点击宠物复用 `PetVisualController.showHappy()`，由真实 `Reset` input 与 Flutter 外层 token 化缩放动效提供反馈。

## 7. 设计系统审计

本轮只在 `app_theme.dart` 定义全局语义 token，没有在首页新增私有颜色、阴影、圆角、动画时长或动画曲线：

- 颜色：`background/surface/surfaceMuted/primary/secondary/text*`；
- 事件：`eventAttention/eventAttentionContainer`；
- 心情：`moodPositive/moodCalm/moodNeedsCare`；
- 宠物舞台：`petStageSurface/petStageHighlight/petStageShadow/onPetStage`；
- 动画：`AppMotion` + `AppCurves`；
- 尺寸：`AppSizes.petHero/compactControl/inlineProgress/statusIcon/actionIcon`。

语义 token 复用原有奶油、薰衣草紫、珊瑚橙和文字色值，因此没有用首页局部样式破坏聊天、日记、我的和二级页面。新增全局 smoke 按路由实际渲染首页、聊天、日记、我的、事件详情、日记详情、收藏和成长页，均无布局或运行时异常。

## 8. 自动化验证

| 命令/范围 | 结果 |
|---|---|
| `flutter pub get` | PASS；依赖解析成功，8 个可升级版本受当前约束限制，不影响构建 |
| `dart format .` | PASS；69 files，0 change（最终检查） |
| `flutter analyze` | PASS；`No issues found` |
| `flutter test test/features/home_content_resolver_test.dart test/widgets/home_page_test.dart` | PASS；22 tests |
| `flutter test` | PASS；78 tests，0 failure |

解析器单元测试共 12 个场景，覆盖待建议优先级、事件返回、重要主动消息、今日想法、无动态内容、时间问候、准备外出、外出、休息、两枚非重复标签、最多两条问题和长名称。

首页 Widget 测试覆盖唯一主卡与首屏层级、默认折叠/点击展开、成功发送后折叠、空输入失焦折叠、390×844 软键盘可见性、宠物点击反馈、事件返回、无事件兜底、前后台刷新不重复发消息、长名称和局部接口失败。另有 360×800、390×844、420×912 响应式回归、八类页面设计系统 smoke 及完整登录—领养—首页—聊天—事件—日记旅程回归。

## 9. 文件清单

- `flutter-client/lib/features/home/home_content_resolver.dart`
- `flutter-client/lib/features/home/home_page.dart`
- `flutter-client/lib/core/widgets/app_components.dart`
- `flutter-client/lib/core/theme/app_theme.dart`
- `flutter-client/lib/shared/rive/pet_rive_view.dart`
- `flutter-client/test/features/home_content_resolver_test.dart`
- `flutter-client/test/widgets/home_page_test.dart`
- `flutter-client/test/widgets/commercial_pages_test.dart`
- `flutter-client/test/support/app_flow_scenario.dart`
- `flutter-client/test/widgets/profile_page_test.dart`
- `docs/P0_FLUTTER_HOME_REFINE_F3_EXECUTION.md`
- `docs/CURRENT_STAGE.md`

## 10. 边界与例外

- 本轮不修改后端 API、数据库和业务规则，事件/主动消息完全使用当前服务端字段；因此无需新增 Java 或 MySQL 迁移测试。
- 本轮未新增聊天、事件、日记、成长或个人中心产品功能。
- iOS Simulator SDK 门禁是既有本机环境问题，与本轮 Flutter 源码、分析和自动化回归无关，仍按 `flutter-client/docs/IOS_DEVICE_RUN.md` 处理。

综上，`P0-FLUTTER-HOME-REFINE-F3：PASS`。

## 11. F3.1 小范围收口

**状态：** PASS  
**范围：** 仅 Flutter 首页、安全区、共享组件和全局 Design Token；未增加后端、数据库或剧情功能。

### 11.1 底部聊天入口与真实导航高度

- `NavigationBarTheme.height` 不再使用局部字面值，统一引用 `AppSizes.primaryNavigationBar`；Shell 中实际 `NavigationBar` 使用同一全局 token。
- 主 Shell 继续由 `Scaffold.bottomNavigationBar + SafeArea(top: false)` 按真实布局占据底部区域，页面没有自行猜测设备或机型高度。
- 首页末尾为 `CompactChatLauncher` 增加 `SafeArea(top: false)` 和全局间距 token 作为最小安全距离。没有写入 iPhone、Android 或某一屏幕的固定补偿高度，也没有重复预留一整段底栏高度。
- Widget 测试直接读取实际 `NavigationBar` 的位置与尺寸，验证紧凑入口和展开输入区均位于底栏上方。
- 360×800、390×844、430×932 均覆盖折叠状态、键盘弹出和键盘收起；三种尺寸无导航遮挡、无溢出、无异常。

### 11.2 宠物主卡压缩与 Rive

- 宠物主体继续使用 `AppSizes.petHero = 184`，没有再次缩小；`PetRiveView.fit` 保持 `Fit.contain`。
- `PetHeroCard` 上下 padding 从 `sm + sm` 收为 `xxs + xxs`，两处纵向间距从 `sm` 收为 `xxs`，总计减少 32 逻辑像素的无意义竖向留白；相对 F3 卡片高度约压缩 10%～12%。
- 深色 Rive 容器移除外层明显描边，内部 padding 从 12 收为 4；固定 184 容器内的宠物实际可用区域反而增大，不会裁切耳朵或尾部。
- 430×932 Widget 测试验证主卡高度小于 300、主体尺寸仍为 184、`Fit.contain` 未改变且外层 border 为 null。

### 11.3 集中状态自然语言

新增集中 `HomePetStatusResolver`，由状态和动作结构化生成第一人称文案，`HomeContentResolver` 不再自行拼接生硬短语。

| 状态/动作 | 首页自然语言 |
|---|---|
| `PREPARING_OUTING` | 我在湖边小屋休息，正想着要不要出去走走。 |
| `OUTING / EXPLORING` | 我正在对应地点慢慢探索，想看看周围有什么。 |
| `HOME_IDLE_AFTER_EVENT` | 我已经回到对应地点，正在安静休息。 |
| `RESTING` | 我在对应地点休息，正在慢慢恢复精神。 |
| `SLEEPING / SLEEP` | 我正在对应地点睡觉，想安静地休息一会儿。 |
| `WALK / OBSERVE / SIT / fallback` | 分别生成散步、观察、安静待着或休息文案。 |

状态解析始终使用同一个 `PetSnapshot` 的地点、状态和动作，不从消息内容推断世界事实。确定性默认主内容复用完整状态句，避免出现连续两个句号。

### 11.4 事件语义、Typography 与标点

- 待建议事件按钮由“去看看这件事”改为“告诉它你的建议”。
- 事件图标由警报铃改为对话气泡，继续使用现有 `eventAttention` 颜色 token，没有新增首页颜色体系。
- 页面唯一主标题继续使用全局 `headlineMedium`。
- 全局 `TextTheme` 新增 `titleSmall` token；`PrimaryInteractionCard` 使用 `titleSmall`，共享 `SectionHeader` 从 `titleLarge` 降为 `titleMedium`，降低“想听听你的建议”和“想多了解我一点？”的视觉权重。
- 因 `SectionHeader` 是共享组件，全量回归覆盖聊天、日记、我的、事件详情及既有八类页面设计系统 smoke；未发现布局回归。
- 首页固定中文文案和问题统一使用 `？`、`。`，测试确认不包含英文 `?` 或 `AM/PM`。

### 11.5 F3.1 状态与测试矩阵

集中解析器与 Widget 测试覆盖：

- 待用户建议；
- 事件结果；
- 重要主动消息；
- 普通今日想法；
- 无动态内容默认状态；
- 外出/探索；
- 休息；
- 睡眠；
- 普通静坐动作；
- 成长进度与聊天额度等非核心模块部分加载失败。

最终命令：

| 命令 | F3.1 结果 |
|---|---|
| `flutter pub get` | PASS；依赖解析成功，8 个较新版本不满足当前约束，不影响本轮 |
| `dart format .` | PASS；69 files，0 changed |
| `flutter analyze` | PASS；0 issues |
| 首页解析器、首页与响应式定向测试 | PASS；28 tests |
| `flutter test` | PASS；83 tests，0 failure |

综上，`P0-FLUTTER-HOME-REFINE-F3.1：PASS`。

## 12. 首页快速聊天反馈闭环修复

**日期：** 2026-07-18  
**状态：** PASS

### 12.1 根因

首页的快捷问题和紧凑输入框都正确复用了 `ChatState.send`，请求成功后用户消息与宠物回复也已经进入 `ChatState.messages` 和聊天历史。问题位于首页展示层：

- 发送前只调用 `PetVisualController.showThinking()`，但首页没有与本次请求绑定的文字或加载反馈；Rive 动画不明显或测试/降级渲染时等同于无反馈。
- 请求成功后只切换 `showTalking/showHappy` 并刷新 `HomeState`，没有读取和展示 `ChatState.latestReply`。
- 紧凑输入框内部虽有发送按钮 spinner，但快捷问题没有同等反馈；成功后输入框立即折叠，回复在首页完全不可见。

因此后端请求、消息角色和聊天历史都正确，不能通过重复发送、修改后端回复或重新拉取历史来掩盖问题。

### 12.2 修复

首页发送链路增加一个只属于当前页面展示状态的反馈闭环，不创建第二套聊天数据：

1. 请求开始：显示“宠物名正在想…”、进度指示和“稍等一下，我正在认真想怎么回答你。”；
2. 请求成功：直接读取本次 `ChatState.latestReply.reply`，用真实宠物回复替换思考状态；
3. 请求失败：思考状态替换为失败提示，保留原有 SnackBar 重试和输入内容；
4. 每次状态变化调用 `Scrollable.ensureVisible`，保证快捷问题和键盘输入两种入口都能看到反馈；
5. 请求进行中继续由 `ChatState.sending` 禁用快捷问题和发送按钮，防止用户因等待而重复提交。

反馈卡复用现有 `AppCard`、Typography、颜色、间距和动画 token。没有新增后端字段、接口、聊天角色、消息类型或历史同步逻辑；一条首页发送仍只产生一个 `ChatSendCommand`。

### 12.3 验证

新增 Widget 场景：

- 快捷问题在后端请求被阻塞时显示思考状态；
- 思考期间快捷问题禁用，重复点击不会产生第二个请求；
- 请求完成后思考状态消失，并展示 `latestReply` 的真实内容；
- 手动输入发送同样经历思考状态，成功后显示真实回复且输入框正常折叠；
- 请求失败后显示可重试反馈，不会残留“正在想”。

最终结果：

| 命令 | 结果 |
|---|---|
| `flutter pub get` | PASS |
| `dart format .` | PASS；69 files，0 changed |
| `flutter analyze` | PASS；0 issues |
| `flutter test test/widgets/home_page_test.dart` | PASS；14 tests |
| `flutter test` | PASS；86 tests，0 failure |

该修复未修改 Java 后端、数据库、聊天语义或剧情功能。
