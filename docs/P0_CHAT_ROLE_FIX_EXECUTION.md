# P0 聊天历史消息角色修复执行记录

**日期：** 2026-07-18  
**状态：** PASS

## 1. 根因结论

问题不是 MySQL 把“你喜欢做什么？”写成了宠物消息。真实目标记录的数据库角色已经是 `USER`，新手引导和普通聊天也没有两套 HTTP 接口。

实际由三个客户端问题叠加造成：

1. 后端历史 DTO 过去没有返回 `requestId`。Flutter 的流式回复判断直接比较：

   ```dart
   chat.streamingReplyRequestId == message.requestId
   ```

   重新进入聊天页时两边都是 `null`，`null == null` 成立，历史消息因此错误进入 `_StreamingBubble`。该组件固定使用宠物样式 `isUser:false`，所以数据库中的 `USER` 消息也会显示在左侧。刚发送的本地消息有非空 requestId，因此当时方向正常；重新加载历史后才异常。

2. `ChatMessageView.fromJson` 只识别精确大写 `USER`，并把空值静默默认成 `PET`。`user/HUMAN/OWNER`、未知值和缺失值都会被当作宠物或进入宠物分支。

3. `MessageBubble` 原先通过松约束下的 `Align` 定位，短消息的左右对齐可能收缩失效。“你喜欢做什么？”较短，所以视觉问题尤其明显。

本轮修复的是数据契约和结构化角色渲染，没有通过文本、消息顺序、头像、ID 前缀或气泡位置猜测发送方。

## 2. 完整链路审计

```text
新手引导 QuickQuestionChip
→ _FirstChatStep._send
→ ChatState.send(source: ONBOARDING_FIRST_CHAT)
→ ChatSendCommand
→ PetApi POST /api/pets/{petNo}/replies
→ PetController ownership.require
→ PetService.reply
→ GeneralAiReplyWorkflow 或事件建议分支
→ pet_chat_message USER
→ pet_chat_message PET
→ GET /api/pets/{petNo}/chat/history
→ ChatMessageView.fromJson / parseChatRole
→ ChatRole 决定 USER/PET/SYSTEM 布局
```

### 首次聊天与普通聊天

- 新手引导快捷问题和聊天页普通输入都调用 Flutter 的 `ChatState.send`。
- 两者都调用同一个后端 `/pets/{petNo}/replies`。
- 后端内部有两个业务分支：一般/确定事实聊天进入 `GeneralAiReplyWorkflow`；待处理事件建议等进入 `PetService` 原流程。
- 两个分支现在都通过同一个 `ChatRole.USER` 保存用户输入，通过 `ChatRole.PET` 保存宠物回复。
- 失败重试复用相同 requestId；引导来源也随重试保留。
- 事件页跳转后的聊天仍使用同一 `/replies` 写入入口，不存在第三套角色规则。

### 消息字段

| 字段 | 当前事实 |
|---|---|
| `role` | 数据库规范为 `USER/PET/SYSTEM`；Java 使用 `ChatRole` |
| `senderType` | 当前表和 DTO 没有重复的 senderType；不新增语义重复字段 |
| `messageType` | 用户首次聊天为 `NORMAL`；睡眠/建议等可按业务使用现有类型，但不会决定发送方 |
| `userId` | 消息表不重复保存 userId；Bearer 用户通过 `OwnedPetResolver` 校验 pet 所有权 |
| `petNo` | Controller 先校验 petNo，服务层解析为 `pet_id` 外键保存 |
| `requestId` | 用户请求幂等 ID；历史 DTO 现在明确返回 |
| `source` | 新手引导请求保存 `ONBOARDING_FIRST_CHAT` 和 `messageKind=USER_INPUT` 元数据 |

引导页没有额外插入“welcome message”。快捷文案本身就是用户明确点击并发送的输入，不会与宠物欢迎语混合。

## 3. 后端修复

- 新增唯一角色枚举 `com.virtualaipet.chat.ChatRole`：`USER/PET/SYSTEM`。
- `PetService` 和 `GeneralAiReplyWorkflow` 的用户消息写入方法只接受 `ChatRole`，不能再传任意角色字符串。
- 普通输入、快捷问题、引导首次聊天、事件建议和失败重试统一保存为 `USER`；回复保存为 `PET`。
- `PetReplyRequest` 增加受限的可选 `source=ONBOARDING_FIRST_CHAT`。
- 历史查询显式选择并返回 `request_id` 和规范化后的非空角色。
- 后端历史兼容：

  - `USER/user/HUMAN/OWNER` → `USER`
  - `PET/pet/ASSISTANT/assistant` → `PET`
  - `SYSTEM/system` → `SYSTEM`
  - 空值或未知值 → `SYSTEM`

## 4. Flutter 修复

- 集中新增 `ChatRole.user/pet/system` 和 `parseChatRole`。
- 兼容值：

  - `USER/user/HUMAN/OWNER` → `user`
  - `PET/pet/ASSISTANT/assistant` → `pet`
  - `SYSTEM/system` → `system`

- 空值和未知值不再默认成宠物；Debug 环境输出 `[ChatRole] Unknown or empty role ...`，并按 `system` 安全展示。
- 流式回复只有在 `message.requestId != null` 且明确等于当前流式 requestId 时才启用。
- 用户消息使用 `Row(MainAxisAlignment.end)`，宠物消息使用 `Row(MainAxisAlignment.start)`。
- SYSTEM/未知历史消息使用独立居中提示，不使用用户或宠物对话气泡。
- 本地发送消息、响应后的本地回复和重新加载后的历史消息均使用同一个结构化 `ChatRole`。

## 5. 真实 MySQL 审计与迁移决定

### 截图对应记录

真实库中最符合截图的新宠物首条消息为：

| 字段 | 值 |
|---|---|
| messageId | `6984` |
| content | `你喜欢做什么？` |
| role / senderType | `USER` / 无 senderType 字段 |
| messageType | `NORMAL` |
| createTime | `2026-07-18 10:38:56.760` |
| requestId | `a9252a4bebd64c1cb99657c7cb2505a5` |
| onboarding | 旧记录 source 为 NULL；它是该宠物第 1 条消息且内容属于引导选项，因此很可能来自 onboarding，但这是推断，不能作为数据迁移依据 |
| 对应回复 | messageId `6985`，role `PET`，requestId `AI_REPLY:6984` |

全库审计：

- 空、未知或非规范角色：`0` 条。
- 内容为“你喜欢做什么/你喜欢做什么？”：`3` 条。
- 上述 3 条中角色为 USER：`3` 条。
- 明确带 onboarding 来源且角色错误、有对应 PET 回复的记录：`0` 条。

因此没有执行历史 UPDATE：迁移前 `0`，迁移后 `0`。旧行没有来源字段，不能仅根据“第一条”或文本内容批量改成 USER；这样做违反限定条件并可能污染真实宠物消息。未来引导用户输入会保存明确 source，若出现错误即可按来源、`messageKind=USER_INPUT` 和对应回复进行幂等限定迁移。

## 6. 实际修改文件

### 后端

- `server-java/src/main/java/com/virtualaipet/chat/ChatRole.java`
- `server-java/src/main/java/com/virtualaipet/api/ApiModels.java`
- `server-java/src/main/java/com/virtualaipet/service/PetService.java`
- `server-java/src/main/java/com/virtualaipet/service/GeneralAiReplyWorkflow.java`
- `server-java/src/test/java/com/virtualaipet/chat/ChatRoleTest.java`

### Flutter

- `flutter-client/lib/models/api_models.dart`
- `flutter-client/lib/core/api/pet_api.dart`
- `flutter-client/lib/features/chat/chat_state.dart`
- `flutter-client/lib/features/chat/chat_page.dart`
- `flutter-client/lib/features/onboarding/onboarding_pages.dart`
- `flutter-client/lib/core/widgets/app_components.dart`
- `flutter-client/test/models/api_models_test.dart`
- `flutter-client/test/features/chat_state_test.dart`
- `flutter-client/test/widgets/chat_page_test.dart`
- `flutter-client/test/support/fake_pet_gateway.dart`

### 验收

- `tools/p0-chat-role-fix-smoke.sh`
- `docs/P0_CHAT_ROLE_FIX_EXECUTION.md`

## 7. 验证结果

| 验证 | 结果 |
|---|---|
| `dart format --output=none --set-exit-if-changed lib test` | PASS，66 文件，0 变更 |
| `flutter analyze` | PASS，0 issues |
| Flutter 角色/状态/Widget 定向测试 | PASS，16 tests |
| `flutter test` | PASS，60 tests，0 failure |
| `mvn test` | PASS，105 tests，0 failure |
| `BASE_URL=http://127.0.0.1:18080/api ./tools/p0-chat-role-fix-smoke.sh` | PASS，真实 Spring Boot + MySQL |

真实冒烟验证：

- onboarding “你喜欢做什么？”落库顺序严格为 `USER → PET`；
- USER 行保存 source 和 messageKind；
- 同 requestId 重试只保留一组 USER/PET；
- 待处理事件建议走另一服务分支时仍保存 USER；
- 历史 DTO 返回明确 requestId 和规范角色；
- 临时插入 `HUMAN/assistant` 别名后接口分别返回 `USER/PET`；
- 验收账号已清理，独立 18080 测试进程已停止。

本机原有 PID 62948 仍监听 8080，本轮没有擅自停止。该运行中进程需要由使用者重启后才会加载本次后端 class 变更；Flutter 的非空流式 ID 判断和角色解析修复不依赖该重启即可避免旧历史被强制画成宠物气泡。
