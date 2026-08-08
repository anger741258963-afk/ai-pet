# P0-FLUTTER-UX-FIX-F1 执行记录

**执行日期：** 2026-07-18  
**结论：** PASS

## 1. 范围与原则

本轮只处理 Flutter 聊天、事件建议、导航、状态一致性和题目指定的 UI/UX 问题。没有新增 D05、剧情、宠物模型、支付、语音 RTC 或新会员逻辑；没有修改 Unity `ThirdParty` 内容。规则和 MySQL 仍然是世界事实的唯一决定者，Flutter 与 AI 不伪造剧情结果。

## 2. 开始前审计与根因

| # | 审计项 | 审计结果与根因 |
|---|---|---|
| 1 | Flutter 路由方案 | 使用 `go_router` 的 `StatefulShellRoute.indexedStack`，四个主页为 `/home`、`/chat`、`/diary`、`/profile`。 |
| 2 | 主导航/二级层级 | 主页在四分支 shell 内保留状态；日记详情使用 root navigator，其他二级页是 root `GoRoute`。旧代码多处用 `go` 直达，没有栈时默认 leading 不会出现。 |
| 3 | AppBar/SafeArea/返回 | 事件、日记及商业二级页没有统一 scaffold；深链直达时 `canPop=false`，导致无返回按钮。 |
| 4 | 聊天调用链 | `ChatPage/HomePage -> ChatState.send -> PetGateway.reply -> PetApi.reply -> POST /pets/{petNo}/replies -> GeneralAiReplyWorkflow`。 |
| 5 | 请求正文字段 | 后端现有规范是 `message` + `requestId`；现在由 `ChatSendCommand.content/clientRequestId` 一对一写入，不再依赖隐式默认值。 |
| 6 | clientRequestId 生成 | 每条新消息生成新 UUID（去连字符）。 |
| 7 | requestId 复用 | 新消息不复用；仅对同一条失败消息重试时保留原 ID，以获得幂等。 |
| 8 | 聊天响应缓存 | Flutter 没有缓存固定答案；旧逻辑在收到回复后立即重载历史，会丢失本地 request 归属和打字机状态。 |
| 9 | userId/petNo 结果缓存 | 未发现只按 userId 或 petNo 缓存回复的实现。账号 reset 会递增请求版本，旧异步结果无法回填。 |
| 10 | 快捷问题文本 | 按钮文本直接传给 `send`。修复后三条固定为地点、心情、最近事件，每条是完整且不同的内容。 |
| 11 | 确定性事实路由 | `GeneralAiReplyWorkflow` 先调用剧情事实路由，导致“现在在哪里”可能返回历史 D01 地点；`HardFactReplyService` 又将地点/心情/行为合并成同一类答案。 |
| 12 | Provider 回退 | Provider 未配置或失败时最终落到固定句“我听见啦…”，这是“不管问什么都同一句”的直接根因。 |
| 13 | 事件按钮回调 | 按钮已有 `onPressed`和后端调用，但界面没有选中/失败/重试反馈，也没有客户端 requestId，用户观感为“点击无反应”。 |
| 14 | canSubmit/loading/completed | `submitting` 存在，但未与选中项、`enabled`、失败命令和已完成态完整建模。 |
| 15 | 事件 API/DTO | 现有 API 为 `POST /pets/{petNo}/events/{recordId}/choice`，body 是 `optionId`；旧 DTO 无 `requestId` 和选项 `enabled`。 |
| 16 | 点击遮挡 | 未发现 `IgnorePointer`、`AbsorbPointer`、`ModalBarrier`、透明全屏层或未关闭 loading overlay。根因不是手势被遮挡，而是缺少可见交互状态和幂等请求。 |
| 17 | 各页宠物状态来源 | 首页读 `HomeState.state`，聊天顶部和事件页也间接读它；但 `PetStateView.statusLine` 把 OUTING 地点硬编码为薄雾树林，与同一对象里的 `location/action` 可矛盾。 |
| 18 | 多份状态缓存 | 类名 `HomeState` 使权威边界不清，页面又可以单独 load event。缺少显式的不可变 `PetSnapshot` 和防旧请求覆盖机制。 |
| 19 | SnackBar/Overlay 生命周期 | 首页直接根据全局 `chat.latestReply` 渲染持久回复条，它不是短时 SnackBar，因而会长期遮挡事件和输入区。 |
| 20 | Rive 容器 | 审计真实 `.riv` 后确认黑色方形来自 Rive artboard 内部，不是 Flutter 黑色 Container；`showFrame=false` 旧实现又移除了裁切和过渡背景，因而在奶油色页面上格外突兀。 |

## 3. 三个 P0 用户反馈的修复

### 3.1 聊天固定回复

- 将当前硬事实路由提前到历史剧情事实之前。
- 拆分地点、心情、行为、最近事件、小翎 NPC、最近日记、偏好和用户称呼意图，事实均从当前状态或 MySQL 记录读取。
- 新增 `ContextualChatFallback`：Provider 不可用时按问题和当前上下文回退，不再返回统一句，也不伪造记忆。
- Flutter 新增 `ChatSendCommand`，新消息独立 ID，失败重试复用原 ID，本地用户消息按 requestId 去重。新回复不再立即被历史重载覆盖。

### 3.2 事件建议无反应

- `EventOption` 使用后端 `optionId/text/enabled`，Flutter 不再自行决定可提交选项。
- `EventAdviceCommand` 完整携带 `petNo/eventRecordId/adviceCode/clientRequestId`；网络 body 按现有后端规范发送 `optionId/requestId`，recordId 位于 URL。
- 点击后记录选中项，禁用其他按钮，显示 loading；成功显示“已告诉它你的想法”和事件结果；失败保留选中项并可用相同 ID 重试。`/events/:id` 和 `/today` 两个入口状态一致。
- 成功结果先通过 `useState` 原子替换权威快照，再从服务端刷新；快速重复点击只发送一次。

### 3.3 二级页无返回

新增共享 `SecondaryPageScaffold`，统一 SafeArea、AppBar、深色状态栏、明确返回按钮和 `PopScope`。`canPop` 时 pop；深链无栈时回到明确的 `/home`、`/diary`、`/profile`、`/membership` 或 `/auth`。

已收口的现有二级路由：

- 日记详情；
- 成长记录；
- 会员中心及权益对比；
- 商店、互动预览、语音预览；
- 事件通知、事件详情、今日事件；
- 设置；
- 隐私政策和用户协议。

当前工程没有独立的“记忆中心/消息中心/通知设置/编辑宠物/隐私设置/账号设置”路由，本轮遵守“不新增页面”，因此没有伪造这些页面。

## 4. 状态一致性与 UI 收口

### PetSnapshot

`PetSnapshotController` 是首页、聊天顶部和事件详情的共享权威状态。不可变 `PetSnapshot` 包含 `petNo/petName/location/activity/mood/outingStatus/currentEvent/updatedAt/revision`，并保留同一次服务端 `PetStateView` 作为 source。所有地点、行为、情绪和当前事件都来自这一 source。

`_requestVersion` 保证较旧的异步请求无法覆盖较新快照。聊天成功、事件提交、首页下拉刷新和 App 恢复前台均刷新快照。事件接口返回的新 state 会立即替换旧快照，不依赖重启整个 App。

### 其他 UI/UX

- 移除首页持久 `latestReply` 条；聊天回复只在聊天/引导语境中展示。
- 首页标题改为“`${pet.name} 正在等你`”，长名称不溢出；Rive 和状态文字之间增加安全间距。
- 快捷问题改为横向可滚动区，左右 padding 对称，最后一项可完整滚入，点击高度至少 48dp。
- 浅色页统一 `SystemUiOverlayStyle.dark`；列表使用 SafeArea 和足够底部 padding，避免底部导航和 Home Indicator 遮挡。
- 日期集中到 `AppDateFormatter`，中文完整时间固定为 `yyyy年M月d日 HH:mm`，不使用 AM/PM。
- 替换事件页面的开发说明文案；个人中心不再显示完整内部 `userNo`。

## 5. Rive 背景处理

资源审计确认 artboard 名为 `Catbot`，有 9 个 animation、1 个 state machine；黑色背景形状是用户指定 Rive 资源的内容一部分。本轮不替换或修改 Rive 文件，而是在共享 `PetRiveView` 中使用深色径向渐变、统一圆角、边框、内边距和裁切，使黑色 artboard 成为有意设计的视觉容器，同时保持 `Fit.contain`，不拉伸、不裁掉宠物。

## 6. API 和 DTO 变更

| 层 | 变更 |
|---|---|
| Flutter | 新增 `ChatSendCommand(petNo, content, clientRequestId)` 和 `EventAdviceCommand(petNo, eventRecordId, adviceCode, clientRequestId)`。 |
| Flutter | `PetGateway.reply/choose` 改为接收 command；`PetApi` 显式发送 `message/requestId` 和 `optionId/requestId`。 |
| Backend | `ChoiceRequest` 增加可选 `requestId`，保留旧客户端单字段构造兼容。 |
| Backend | `EventOption` 增加 `enabled`，未返回该字段的老数据按 `true` 兼容。 |

## 7. 主要修改文件

### Flutter

- `lib/models/api_models.dart`
- `lib/core/api/pet_gateway.dart`、`lib/core/api/pet_api.dart`
- `lib/features/chat/chat_state.dart`、`lib/features/chat/chat_page.dart`
- `lib/features/events/event_state.dart`、`lib/features/events/event_pages.dart`、`lib/features/events/today_event_page.dart`
- `lib/features/home/home_state.dart`、`lib/features/home/home_page.dart`
- `lib/core/widgets/app_components.dart`、`lib/core/theme/app_theme.dart`、`lib/app.dart`
- `lib/shared/rive/pet_rive_view.dart`
- `lib/core/formatters/app_date_formatter.dart`
- 日记、成长、会员、商店、互动、语音、设置、法律页与个人中心的页面文件。

### Backend

- `server-java/src/main/java/com/virtualaipet/service/HardFactReplyService.java`
- `server-java/src/main/java/com/virtualaipet/service/GeneralAiReplyWorkflow.java`
- `server-java/src/main/java/com/virtualaipet/service/ContextualChatFallback.java`
- `server-java/src/main/java/com/virtualaipet/api/ApiModels.java`

### 验证

- `flutter-client/test/core/pet_snapshot_test.dart`
- `flutter-client/test/core/app_date_formatter_test.dart`
- `flutter-client/test/features/chat_state_test.dart`
- `flutter-client/test/core/commercial_architecture_test.dart`
- `flutter-client/test/widgets/chat_page_test.dart`
- `flutter-client/test/widgets/home_page_test.dart`
- `flutter-client/test/widgets/commercial_pages_test.dart`
- `flutter-client/test/support/fake_pet_gateway.dart`
- `server-java/src/test/java/com/virtualaipet/service/HardFactReplyServiceTest.java`
- `server-java/src/test/java/com/virtualaipet/service/ContextualChatFallbackTest.java`
- `server-java/src/test/java/com/virtualaipet/api/CommercialPetApiModelsTest.java`
- `tools/p0-flutter-ux-f1-smoke.sh`

## 8. 自动化验证结果

| 命令 | 真实结果 |
|---|---|
| `flutter pub get` | PASS；依赖解析成功。提示 8 个新版本与当前约束不兼容，不影响本轮。 |
| `dart format .` | PASS；70 个文件，0 个需修改。 |
| `flutter analyze` | PASS；0 issues。 |
| `flutter test` | PASS；50 tests，0 failure。 |
| `mvn test` | PASS；97 tests，0 failure，0 error，0 skipped。 |

Flutter 覆盖了三条快捷问题的内容与独立 ID、失败重试去重、回复归属、共享快照、旧请求隔离、事件单次提交/参数/loading/成功/失败/重试、全部 13 条现有二级路由的返回按钮、四个主页无返回按钮、深色状态栏、中文 24 小时日期、首页无持久 overlay、长名称与完整用户流。

Backend 覆盖了地点、心情、当前行为、最近事件、NPC、最近日记、同义问法、Provider 不可用回退、DTO 兼容以及现有事件幂等/越权/非法选项回归。

## 9. 真实 Spring Boot + MySQL 冒烟

使用 `VIRTUAL_PET_AI_MODE=template` 重启本轮 Spring Boot 代码，连接本机真实 `ai_pet` MySQL，执行：

```bash
CLEANUP=1 ./tools/p0-flutter-ux-f1-smoke.sh
```

结果：`PASS P0-FLUTTER-UX-FIX-F1 real MySQL chat/event smoke`。

实际验证包含：

- 先在 MySQL 中创建首份共同回忆和今日事件，再依次提问题目指定的 8 个问题。
- 8 个 requestId 全部不同，8 条回复语义全部不同，并分别命中湖边小屋、心情、门外蓝色微光、当前行为、小翎、我们认识的第一天、偏好和“测试旅人”。没有返回旧固定句。
- 事件选项由服务端返回且 `enabled=true`；首次提交进入 `COMPLETED`。
- 相同 requestId 重试返回相同结果，关联 `pet_memory` 数量不增加。
- 已完成事件提交另一选项返回 HTTP 409；其他账号提交该宠物事件返回 HTTP 403。
- 冒烟数据默认自动清理。

导航冒烟由 Flutter widget 环境逐一打开全部现有二级路由，验证显式返回和深链 fallback；并验证四个主页不产生返回按钮或重复主页。

## 10. 尚未解决问题

本任务范围内无未解决的功能、测试或 MySQL 冒烟问题。

与 F1 功能无关的本机 iOS Simulator 完整 build 环境门禁仍保留：当前 Xcode/Simulator runtime 组合未满足旧商业 UI 任务的 iOS 构建门禁，处理步骤见 `docs/IOS_DEVICE_RUN.md`。题目明确允许本轮暂不做完整真机构建，因此不影响 `P0-FLUTTER-UX-FIX-F1：PASS`。
