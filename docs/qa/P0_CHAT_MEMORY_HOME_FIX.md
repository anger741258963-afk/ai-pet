# P0 聊天、记忆与首页修复 QA

## 根因与修复

- “把这件事记下来”被性别确认的宽泛 `记下来` 规则吞掉；共同回忆又把命令文本作为正文。现在仅性别专用确认语进入资料设置；共同回忆引用 15 分钟内最近一条有效用户消息，按该消息 ID 写入 `CHAT_MESSAGE:{id}:COMPANION`。
- 提醒/叫醒请求原本可进入通用表达。现在为确定性 `REMINDER_REQUEST`，只说明能记住计划、不能在 App 外定时叫醒。
- Flutter 重试已复用原 `clientRequestId` 和本地消息；本轮回归确认失败消息原地变为发送/成功，不新增消息。
- `TAKE_HOME`、`KEEP`、`LEAVE` 在 Java 展示边界映射为自然语言；旧领养名与当前名不一致时显示“我以前叫过…”，不在 Flutter 特判。
- 关系提问型 `USER_PREFERENCE` 依据已存 `sourceText` 归入“关于我们”；改名会 trim、连续空白归一、拒绝空名且保留单个合法内部空格。
- 场景页移除 `PetRiveView(showFrame:false)` 的外层深色径向底框，宠物按 SceneSpec 放大约 30%，状态信息成为底部半透明栏。未修改 `pet.riv`；若 artboard 自身有背景，属于资产限制而非 Flutter 遮罩。

## 修改文件

- Java：`ChatIntent*`、`IntentReplyFallback`、`PetReplyOrchestrator`、`GeneralAiReplyWorkflow`、`SharedMemoryService`、`UiFactText`、`PetService`、`RelationshipCoreService` 及对应测试。
- Flutter：`pet_rive_view.dart`、`scene_asset_registry.dart`、`app_components.dart`。

## 数据库与真实验证

未提交数据库迁移，也未修改测试宠物资料。使用 local profile 的真实 MySQL/API 做临时验证后已清理：

- 先发“你现在在哪里？”（用户消息 ID 7412），再发“把这件事记下来”。
- MySQL 生成且仅生成一条：`COMPANION / CHAT_MESSAGE / source_id=7412 / CHAT_MESSAGE:7412:COMPANION`；正文为前一条消息，不含命令文本或内部枚举。
- `GET /pets/{petNo}/memories?type=COMPANION` 立即返回该项；同一 `clientRequestId` 重发后 `memoryCreated=false`，记录数仍为 1。
- 验证后删除 shared_memory 和两条带本轮 requestId 的 chat 消息；复核均为 0。
- 首次尝试因上下文消息未成功写入而引用旧历史，发现后立即删除误生成记录，并将查询收紧为 15 分钟上下文窗口；该修复后的链路如上通过。

## 测试

- Java 定向：`SharedMemoryServiceTest`、`ChatIntentDetectorTest`、`PetProfileSettingsServiceTest`、`UiFactTextTest`、`PetReplyOrchestratorTest` 通过。
- Java 全量：`mvn -f server-java/pom.xml test`，226 passed。
- Flutter：`dart format --set-exit-if-changed . && flutter analyze && flutter test`；格式无变更、analyze 无问题、176 passed。

## 截图与未解决项

场景截图继续使用 `docs/qa/p0-pet-scene-background/` 的 iOS 模拟器证据；本轮未新增 Rive 资源或背景图。Android SDK 和实体 iPhone 仍不在本机，故不把模拟器表述为实体/Android 验收。
