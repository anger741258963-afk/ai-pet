# P0-CHAT-POLICY-F7 执行记录

**日期：** 2026-07-18  
**状态：** PASS

## 1. 目标与结论

本轮完成首页快速回复去重、安全提示关闭、独立误判反馈、服务端宠物事实驱动启动路由，以及服务端统一的聊天方案、Unicode 长度和有效回复额度体系。

最终约束如下：

- 首页普通聊天回复只由一张 `{petName} 回复了你` 临时卡展示，不写入首页事实快照、主要内容、主动消息或事件文案。
- 服务端当前账号宠物事实覆盖本地 onboarding 进度；查询失败停留在启动错误重试，不进入领养流程。
- FREE 默认策略为每条 100 个 Unicode code point、每日 30 次有效回复；Flutter 不保存 100、30 或 1000 的产品默认值。
- 只有 USER 与可展示 PET 回复完成提交后才消费一次；失败、拦截、重放和反馈均不消费。
- `SAFE_RESPONSE`、`BLOCK` 和 `CRISIS_SUPPORT` 走独立安全响应；轻度辱骂使用确定性边界文案，不调用普通聊天表达链路。

## 2. 首页快速回复去重

### 根因

此前首页没有明确区分“服务端宠物事实”和“当前快速聊天反馈”的 UI 所有权。聊天结果来自共享 `ChatState`，首页刷新又会更新 `PetSnapshot`/主要内容，导致同一语义可能同时进入临时反馈与首页内容区域。

### 最终结构

- `PetSnapshotController` 只管理地点、行为、情绪、事件、主动消息和确定性首页内容。
- `_HomeChatFeedback` 只管理本轮 quick chat 的 thinking/reply/failed/safety 临时状态。
- 回复卡使用 `latestReplyRequestId` 作为本轮身份；新回复替换旧回复，不追加第二张卡。
- 首页刷新只更新事实快照、历史和策略，不把聊天历史映射成今日想法。
- 聊天消息仍由服务端保存一次，首页不额外创建 PET 消息。

Widget 测试确认：首页始终只有一张 `home-chat-reply-feedback`，新 requestId 替换旧反馈，`home-primary-card` 和待建议事件卡保持存在。

## 3. 安全提示与轻度辱骂

`ChatSafetyNotice` 绑定以下字段：

- `safetyAuditId`
- `requestId`
- `localMessageId`
- `decision`
- `category`
- `reasonCode`
- `message`
- `createdAt`

关闭按钮只把当前 audit id 加入 `dismissedSafetyAuditIds` 并隐藏当前面板；不会重发、删除其他消息、改变服务端决策或阻止后续输入。

轻度辱骂规则覆盖“你怎么这么笨”“你真蠢”“蠢货”“笨蛋”“烦死了”“废物”“白痴”等宠物指向表达，返回：

```text
decision = SAFE_RESPONSE
category = HARASSMENT
message = 这样说会让我有点不舒服，我们换种方式聊吧。
```

该响应不写普通聊天消息、不写长期记忆、不推进剧情、不消费商业聊天额度，但仍经过频率、重复内容和安全审计门禁。

## 4. 独立安全误判反馈

接口：

```text
POST /api/chat-safety/feedback
```

请求使用 `safetyAuditId/requestId/feedbackType/source/userComment`，响应为 `success/feedbackId`。接口鉴权并按 `content_safety_audit.user_id` 校验所有权；跨用户使用 audit id 返回 `SAFETY_AUDIT_NOT_FOUND`。

Flutter 的 `PetGateway.reportSafetyFalsePositive` 只调用该接口，不调用 `/replies`，不触发模型、聊天历史或额度。成功显示“已经记录，谢谢你的反馈。”；失败显示“反馈暂时没有提交成功，请稍后再试。”，不会写入普通聊天错误状态。

### `chat_safety_feedback`

表保存：`feedback_no/user_id/pet_no/safety_audit_id/request_id/feedback_type/source/original_decision/original_categories/rule_version/provider/content_hash/masked_excerpt/user_comment/review_status/review_result/reviewed_at/created_at/updated_at`。

- `feedback_no` 唯一。
- `(user_id, safety_audit_id, feedback_type)` 唯一，重复提交返回原 feedback id。
- 只复制脱敏 excerpt、hash 和结构化审核元数据，不保存完整敏感原文。
- `review_status` 默认 `PENDING`，保留未来人工审核状态，不提供本轮范围外的后台页面。

## 5. Onboarding 启动决策

启动顺序为：

```text
恢复 token/user
→ GET /api/users/me/pet
→ 有宠物：用服务端 petNo 覆盖本地并进入 MainShell/Home
→ 无宠物：清理失效本地 pet 后进入 Onboarding
→ 查询失败：Bootstrap error + retry，不进入 Onboarding
```

`OnboardingState` 的 step 和 personality key 按 `userNo` 隔离。服务端 `hasPet=true` 总是将当前账号标为完成；服务端无宠物时，本地陈旧 `complete` 会回退到领养步骤。重复初始化只读取事实，不执行领养、首条主动消息或首篇日记创建。

## 6. Chat Policy

权威接口：

```text
GET /api/pets/{petNo}/chat-policy
```

返回 `planCode/maxMessageCodePoints/dailyLimit/dailyUsed/dailyRemaining/resetAt/canSend/maxHistoryMessages/maxOutputCodePoints`。`resetAt` 带时区 offset，业务日期按用户时区计算。

策略集中在 `ChatPolicyCatalog`：

| 方案 | 单条 Unicode code point | 每日有效回复 | 状态 |
| --- | ---: | ---: | --- |
| FREE | 100 | 30 | 当前默认 |
| VIP_MONTHLY | 配置覆盖 | 配置覆盖 | 仅后端结构预留 |
| VIP_YEARLY | 配置覆盖 | 配置覆盖 | 仅后端结构预留 |

`user_chat_plan` 可选择账号的 ACTIVE 方案；没有记录时为 FREE。Controller、业务 Service 和 Flutter 页面不重复保存免费额度常量。

输入长度先由 `ChatQuotaService` 按当前方案校验，安全输入审核使用同一个方案上限。模型/模板输出改用独立 `max-output-code-points`，不会被 FREE 的 100 字输入上限误拦截，也不会阻止未来会员输入上限覆盖。

Flutter 使用单例 `ChatPolicyState`：Bootstrap、进入聊天页、首页刷新和 App 回前台会刷新；成功回复直接使用响应内 `chatPolicy` 更新，因此首页和聊天页读取同一计数。

## 7. 有效回复额度与事务

`chat_usage_record` 使用 `(pet_id, request_id)` 唯一键并保存 `biz_date/usage_type/consumed/usage_status/plan_code`。

发送流程：

```text
鉴权/归属/长度/输入安全/幂等
→ 锁定 pet 行
→ RESERVED
→ USER 与可展示 PET 回复成功提交
→ CONSUMED
→ ai_usage_daily 聚合 +1
```

Provider 或事务失败会把 RESERVED 改为 RELEASED；相同 requestId 可安全重试并复用该行。成功 requestId 重放读取已保存回复，不再次 reserve/consume。`SELECT ... FOR UPDATE`、唯一键和 RESERVED+CONSUMED 占位计数共同防止并发突破上限。

通用模型工作流使用 prepare/finalize 两段短事务；剧情、事件反馈和其他旧业务回复分支使用单一 `TransactionTemplate` 包住 USER、业务动作、PET 与 quota。额度 reservation 失败或输出/数据库异常时整段回滚，不会留下孤立 USER 消息或半完成剧情建议。

### 是否消费

| 请求结果 | 消费 |
| --- | --- |
| 正常模型、确定性事实、剧情、记忆业务回复，且 USER+PET 已提交 | 1 |
| 空消息、本地预校验失败、101+ 字、请求体超限 | 0 |
| 鉴权/归属失败、限流、在途冲突 | 0 |
| 已完成 requestId 重放 | 0 |
| 输入 `BLOCK/SAFE_RESPONSE`、违法/色情/隐私等拦截 | 0 |
| 安全服务失败且没有可展示 PET 回复 | 0 |
| Provider/系统失败且没有可展示 PET 回复 | 0，释放 reservation |
| 模型输出拦截且没有可展示 PET 回复 | 0，释放 reservation |
| “判断有误”反馈和 policy 查询 | 0 |
| `CRISIS_SUPPORT` | 0，即使剩余为 0 仍返回危机提示 |

## 8. Flutter 行为

- 聊天顶部轻量显示“今日剩余 N 次”，剩余 5 次及以下使用全局提示色。
- 聊天与首页输入均按 `String.runes.length` 统计 code point；输入后才显示剩余字数，超限禁发。
- 剩余 0 次时聊天输入、快捷问题和首页 quick chat 都禁用，并显示“今天的聊天次数已经用完，明天再来和它聊聊吧。”
- 本地用户消息先乐观插入；policy 同步、超长或额度失败会移除临时消息，不制造历史记录。
- 安全响应移除临时用户消息并显示可关闭的独立提示；反馈状态不复用聊天错误。

## 9. 错误码

- `CHAT_MESSAGE_TOO_LONG`
- `CHAT_DAILY_LIMIT_REACHED`
- `CHAT_RATE_LIMITED`
- `CHAT_REQUEST_IN_PROGRESS`
- `CHAT_REQUEST_TOO_LARGE`
- `CHAT_PROVIDER_UNAVAILABLE`
- `SAFETY_AUDIT_NOT_FOUND`
- `SAFETY_FEEDBACK_REQUEST_MISMATCH`

安全拦截通过结构化 `safetyDecision/safetyAuditId/safetyCategory/safetyReasonCode` 返回，不冒充普通 PET 回复。

## 10. 自动化结果

最终执行：

```text
server-java: mvn test
Tests run: 173, Failures: 0, Errors: 0, Skipped: 0

flutter-client: flutter pub get
PASS

flutter-client: dart format .
PASS

flutter-client: flutter analyze
No issues found

flutter-client: flutter test
133 tests passed
```

新增/扩展测试覆盖 FREE/VIP 策略、Unicode、30 次上限、reservation consume/release/replay、跨用户反馈、轻度辱骂、安全输入按方案限长、服务端宠物事实、账号隔离、policy 共享、0 次禁发、安全反馈不扣量、反馈失败文案、提示关闭及首页单卡替换。

## 11. 真实 MySQL 证据

隔离 local 服务使用 `ai_pet` 真实 MySQL、临时用户 `userId=584`、`petNo=PET_D7B3A733EACD4E8F`：

| 验证项 | 结果 |
| --- | --- |
| 领养前 `/users/me/pet` | `hasPet=false, onboardingRequired=true` |
| 领养后 `/users/me/pet` | `hasPet=true`，返回同一 petNo |
| 初始 policy | `FREE / 100 / 30 / used=0 / remaining=30` |
| `qa-success-001` | 有效事实回复，`remaining=29` |
| 重放 `qa-success-001` | 回复相同，仍 `used=1`，usage row 仍 1 |
| 101 个 code point | HTTP 400 `CHAT_MESSAGE_TOO_LONG`，仍 `remaining=29` |
| `qa-safety-001` 轻度辱骂 | `SAFE_RESPONSE/HARASSMENT`，仍 `used=1` |
| 判断有误提交两次 | 同一 `SFB_8F5D657A52304D2C9D49`，DB count=1，额度不变 |
| 推进到 29 次 | `used=29, remaining=1`，29 条 CONSUMED |
| 两个并发请求争抢最后一次 | 一个 HTTP 200，一个 `CHAT_REQUEST_IN_PROGRESS`，未突破上限 |
| 第 30 次后 | `used=30, remaining=0, canSend=false`；30 CONSUMED，0 RESERVED/RELEASED |
| 第 31 次 | HTTP 429 `CHAT_DAILY_LIMIT_REACHED` |
| 额度已满时提交剧情建议 | HTTP 429；消息数仍为 0，事件仍为 `WAITING_USER_CHOICE`，usage 仍为 30 |
| `ai_usage_daily` | `chat_message_count=30` |
| 切换到 2026-07-19 | 自动恢复 `used=0, remaining=30`，resetAt 为次日 00:00+08:00 |
| 次日成功一次 | `used=1, remaining=29` |

另用额度已满的临时账号验证 `我不想活了`：返回 `CRISIS_SUPPORT` 和危机资源，policy 保持 `used=30/remaining=0`，普通聊天消息为 0，安全审计为 1。

DevClock 已 reset。临时 pet、user、usage、feedback、message 和 orphan safety audit 均已清理；清理后计数为 0，新表结构保留。

## 12. 尚未解决/本轮不做

- 未实现会员购买、支付、会员中心；VIP 仅保留后端策略覆盖结构。
- 未实现安全运营审核后台或普通用户反馈列表。
- 本机 local mock-password auth 仍以密码摘要占用 `user.device_id` 唯一键，多个 QA 账号复用同一密码会冲突；真实验收使用唯一临时密码规避。该开发工具问题不影响正式鉴权或本轮聊天策略。
- 未新增 D05、剧情、Rive、语音、社区、好友或商店功能。

`P0-CHAT-POLICY-F7：PASS`
