# P0 Flutter 聊天消息级失败重试 F8 执行记录

**日期：** 2026-07-18  
**状态：** PASS

## 问题与根因

原实现用 `ChatState.failedMessage` 保存一条全局失败文本，聊天页在气泡下方显示“发送失败 · 重试”，首页快速聊天还会弹出带“重试”的 `SnackBar`。失败状态未绑定到具体 USER 消息，因此无法准确表示哪条消息失败，也会挤占输入区附近空间。

## 最终实现

- `ChatMessageView` 现在包含 `localMessageId`、`serverMessageId`、`clientRequestId`、`deliveryStatus`、`failureType`、`failureCode`、`createdAt` 和来源信息。
- USER 消息的状态机为 `sending -> sent` 或 `sending -> failed`。PET/SYSTEM 不进入用户投递状态。
- `sending` 在用户气泡左侧显示轻量进度；只有可重试的 `failed` 在同一位置显示红色感叹号。点击区为全局 Token 定义的 44×44，颜色使用 `colorScheme.error`，无障碍语义为“消息发送失败，点击重试”。
- 重试复用原 `localMessageId`、内容、`clientRequestId/requestId` 和来源，原地更新同一条消息，不新增气泡；重试中禁止重复点击。
- 首页快速聊天的底部 `SnackBar` 和重试 action 已删除；聊天页不再显示单条消息的全局失败条。页面级历史加载错误仍使用独立网络提示。
- 安全拦截和内容过长会把原文恢复到输入框供编辑，不显示感叹号，不自动重试。

## 错误分类

| 类型 | 前端处理 |
| --- | --- |
| 断网、超时、临时 5xx、`CHAT_PROVIDER_UNAVAILABLE`、`CHAT_SAFETY_SERVICE_UNAVAILABLE`、`CHAT_REQUEST_IN_PROGRESS` | 保留 USER 气泡，显示消息级重试图标 |
| 服务端 `retryable=false` | 不显示重试图标，展示业务提示 |
| 内容过长/参数无效 | 恢复输入供编辑，不原地重试 |
| 安全拦截 | 恢复输入、保留安全提示和“判断有误”流程 |
| 今日额度用完 | 使用现有额度提示，不显示重试图标 |
| 401/权限/宠物不存在 | 交给现有登录失效或业务错误流程，不盲目重试 |

后端统一错误 JSON 新增 `retryable` 字段。Flutter 先信任明确的业务码和 `retryable` 值，仅在旧服务端未返回该字段时使用网络类型/HTTP 5xx 兼容判断。

## 幂等与本地状态

- 后端原有的 USER `request_id` 唯一约束、回复查找和 `chat_usage_record` 预留/消费继续作为权威幂等保护。客户端重试不生成新 requestId，因此不会主动触发第二次扣额、模型调用或剧情副作用。
- 失败消息保存在应用级 `ChatState`，历史重载、Widget 重建、Tab 切换和短暂前后台切换不会丢失。
- 本轮选择“App 完全终止后清理未发送队列”，没有把未成功消息写成服务端历史，也不会伪装成 `sent`。

## 边界

本轮没有修改聊天意图、宠物回复、内容安全决策、额度规则、世界事实或全局主色。

## 验证结果

- `mvn test`：PASS，176 tests，0 failures/errors/skips。
- `flutter pub get`：PASS。
- `dart format .`：PASS，75 files，0 changed。
- `flutter analyze`：PASS，0 issues。
- `flutter test`：PASS，142 tests，0 failures。

自动化覆盖发送中、可重试失败、不可重试错误、额度/内容分类、原地重试、requestId 复用、重复点击防护、失败后继续发送、历史重载保留、USER/PET/SYSTEM 角色隔离、44×44 点击区、无障碍语义、输入恢复以及首页无 `SnackBar` 回归。
