# VirtualAIPet Chat Logic — Grill Me Audit

审计日期：2026-08-09

## 结论

当前聊天系统已经具备一条可运行且经过较完整回归的主链：输入安全、请求幂等、结构化语义、服务端事实、动作前授权、记忆检索、Provider 生成、输出验证、消息持久化、Flutter 乐观消息与重试恢复均已接入。

本轮 `Chat Semantic Safety & Routing Hardening V1` 的 14 个指定 Gate 均通过，具体见 `docs/CHAT_SEMANTIC_SAFETY_ROUTING_HARDENING_V1.md`。

但扩大到“整个聊天系统是否已经没有问题”时，答案是：**没有**。本审计确认 2 个 P0、8 个 P1、7 个 P2 风险。最优先的问题是 Provider 失败后的跨事务一致性：用户看到消息发送失败，但部分由这条消息触发的数据库状态可能已经提交。

审计性质：代码静态追踪 + 现有/新增自动化测试 + 隔离 MySQL 副作用验证。没有调用外部真实模型，也没有修改生产数据。

## 一、聊天全链路

```mermaid
flowchart TD
    A[Flutter ChatPage] --> B[ChatState optimistic user message]
    B --> C[POST pet reply with requestId and route context]
    C --> D[ChatAbuseGuard and input safety]
    D --> E[PetService reply]
    E --> F{Structured reliable action?}
    F -->|Yes| G[Understanding + Capability + SideEffectSafetyGate]
    G --> H[Execute DB action before success claim]
    F -->|No| I{Authorized story advice?}
    I -->|Yes| J[Story choice matcher + final semantic gate]
    I -->|No| K{Hard fact or general chat?}
    K --> L[GeneralAiReplyWorkflow prepare transaction]
    L --> M[Context + Focus + Memory + Facts]
    M --> N[Provider outside transaction]
    N --> O[ResponseVerifier]
    O --> P[Finalize transaction]
    H --> Q[Reply DTO]
    J --> Q
    P --> Q
    Q --> R[ChatState reconciles local message]
    R --> S[Shared HomeState and ChatPolicy refresh]
```

### 入口与输入保护

- Flutter 生成稳定 `clientRequestId`，失败重试沿用同一个 ID，并保留 source、eventRecordId、notificationId、openTopicId、memoryId、optionCode。
- 服务端先检查额度和输入安全，再做路由。
- `ChatAbuseGuard` 阻止同一进程内同用户并发处理、分钟/小时频率和重复内容。
- `PetService.reply()` 在路由前规范化已到期普通外出，避免聊天基于过期宠物状态回答。

### 路由与业务动作

- `ChatIntentDetector` 仍负责候选意图和旧路由提示。
- 真正的 Recall、普通外出、Care、Rename、显式 Memory Create/Forget/Update 由 `ConversationUnderstandingService` 生成 `ActionRequest`。
- `ReliableActionService` 依次检查 Capability、服务端 Reality、`SideEffectSafetyGate`，成功后先写数据库，再允许回复声称成功。
- Story Advice 还需要当前事件处于可选择状态，并通过现有剧情 choice matcher；Legacy 路由在最终写入前重新授权。

### 普通聊天与 Provider

- `GeneralAiReplyWorkflow.prepare()` 先持久化 USER 消息、PENDING PET 占位、额度 reservation，并构建 Grounded Context。
- Provider 调用刻意放在数据库事务外，避免长事务占锁。
- Provider 成功后经过 `PetReplyOrchestrator` 相关性检查和 `ResponseVerifier`，再由 `finalizeReply()` 写入最终 PET 回复、usage 和 memory used 计数。
- Provider/Verifier 失败时当前实现返回可重试 503，并由 `failReservation()` 删除本轮 USER/PENDING PET 消息、释放 quota reservation。

### Context、Focus 与 Memory

- 当前消息与 previous messages 已分离；SQL 使用 `id < currentMessageId`。
- Focus 对“医院计划 → PET 回应 → 有点紧张”从最近可结构化 USER 消息继承 `USER_HOSPITAL_VISIT`。
- USER 主题在 SQL TopK 前排除 PET_EXPERIENCE、PET_ADVICE、SHARED_IMPORTANT_EVENT。
- 检索只读；Provider 成功后才基于最终回复估算真正使用的 memory IDs 并增加 recall_count。

### Open Topic 与事件闭环

- Open Topic 一次锁定最多 8 个 ACTIVE 候选，在内存按 plan alias 和日期接近度评分。
- 明确医院/面试/考试/答辩/旅行/工作完成语句可以关闭对应实例；高分接近时 fail closed。
- QUESTION 不得关闭 Open Topic，也不得把用户事件结果写成完成。
- completed event 的 read 状态由服务端 `result_read_at` 持久化，Flutter 详情页触发幂等 mark-read。

### Flutter 展示与恢复

- ChatState 先插入本地发送中消息，成功后以服务端 history/reply 对齐，失败保留可重试项。
- Retry 保留原始 requestId 与来源上下文，不重复业务动作。
- 正常发送和 Retry 共用 `_postSuccessRefresh()`，同步 HomeState 与 ChatPolicyState。
- Home/Chat 共享服务端 PetSnapshot；静态历史气泡不触发 Talking，只有新回复 reveal 才触发。

## 二、已确认正确的关键不变量

1. “你回来了吗？”只查询，不召回；“回来吧”真实召回。
2. “我可以去医院”不能推进宠物剧情；当前事件下“可以去”可作为上下文省略建议。
3. 当前消息不进入自己的 prior window，并发时后来的消息也不会混入。
4. 多个医院/面试/答辩话题存在时，明确完成只更新对应 topic；“我回来了”不猜。
5. “医院结束了吗？”、“面试通过了吗？”等问句不写完成状态。
6. 性别设置问句不创建/确认画像变更。
7. USER memory eligibility 在 SQL LIMIT 前执行，高重要度 PET 记忆不能挤掉 USER 工作记忆。
8. Provider failure 不增加 memory recall_count；成功但未判断为使用也不增加。
9. Retry 保留业务上下文并刷新共享首页/聊天状态。
10. 诊断 metadata 的新写入只保存 enum、ID、route、reason 等结构字段，不保存聊天正文或 memory content。

## 三、Grill Me — P0

### P0-1：如果 Provider 失败，这条“失败消息”已经改变了数据库吗？

**答案：可能，已确认。**

`GeneralAiReplyWorkflow.prepare()` 在 Provider 调用前已经执行 Open Topic 更新、显式 shared memory、宠物画像变更和自动 memory upsert。Provider 在另一个事务之外调用。失败处理只释放 quota，并删除 USER/PENDING PET 聊天消息，不补偿上述领域写入。

证据：

- `GeneralAiReplyWorkflow.java:115-127`：prepare commit → provider → finalize/fail 三段式事务。
- `GeneralAiReplyWorkflow.java:156-197`：Provider 前的 topic/profile/memory 写入。
- `GeneralAiReplyWorkflow.java:446-456`：失败仅释放额度和删除聊天消息。

用户影响：用户看到“发送失败，可以重试”，但计划可能已被标记完成、画像候选可能已创建、记忆可能已保存；Retry 又可能基于已经变化的状态执行另一条路径。

建议：P0。将可撤销的 domain mutation 延迟到 finalize，或把 prepare 只做“意图结果预计算 + reservation”，在 provider 成功/确定性 fallback 被用户接收后统一提交。若必须提前写入，应保留 mutation journal 并在 fail transaction 精确补偿，不能只删 chat rows。

### P0-2：相同 requestId 重放时，服务端返回的一定是这条用户消息的 PET 回复吗？

**答案：Legacy 路径不一定，已确认结构性竞态。**

`PetService.duplicateReply()` 通过“USER 消息之后第一条 PET 消息”寻找回复，没有 request/reply correlation。若中间插入主动消息或另一并发回复，重复请求可能拿到错误 PET 消息。

证据：`PetService.java:942-969`。

建议：P0。所有 Legacy PET reply 写入 `request_id = REPLY:<userMessageId>` 或独立 `reply_to_message_id`，duplicate 查询做一对一关联；不要用 `p.id > u.id ORDER BY p.id LIMIT 1` 推断因果关系。

## 四、Grill Me — P1

### P1-1：进程在 PENDING reply 创建后崩溃，quota reservation 会自动释放吗？

**答案：没有证据会释放。**

重复请求发现 stale PENDING 时只把 metadata 改为 FALLBACK，没有 `chatQuota.release()` 或 consume。reservation 可能长期停在 RESERVED，导致 `canSend`/remaining 与真实消息数不一致。

证据：`GeneralAiReplyWorkflow.java:360-370`。

建议：stale normalization 与 quota 状态修复放进同一事务，并增加 MySQL crash-recovery 用例。

### P1-2：代词解析知道用户真正给宠物取的名字吗？

**答案：不知道。**

Resolver 硬编码“小灰”和少量 NPC 词，并把全部 prior 文本拼接后判断是否同时出现 PET/NPC；它没有读取当前 pet name、Focus entity、事件 NPC ID，也不支持需求中列出的“那里/后来”。

证据：`ReferenceResolver.java:11-20`。

建议：输入 typed `ConversationFocus + RealitySnapshot + recent entity mentions`；从近到远解析 entity ID。两者并存时返回带 candidates 的 clarification，而不是只有 UNKNOWN。

### P1-3：代词歧义时，系统真的会问“你指谁”吗？

**答案：通常不会。**

当前 UNKNOWN 会让副作用 fail closed，这是安全的；但 `clarificationAppropriate` 主要由 ActionRequest 缺参数触发。普通事实问句“它回来了吗？”在双实体语境下没有结构化 clarification payload，最终容易退化成泛化回答。

建议：新增 `ReferenceResolution {resolvedEntityId, candidates, confidence, needsClarification}`，并让 HardFact/Provider route 都尊重它。

### P1-4：“忘掉工作”会只删一条明确记忆吗？

**答案：不会保证。**

Forget 使用 `%query%` 匹配 subject 或整段 JSON，最多选择 8 条并批量设为 FORGOTTEN；Correct 同样最多修改 8 条。回复文案却说“这条记忆”。

证据：`ReliableActionService.java:211-264`。

建议：0 条报未找到，1 条直接执行，2 条及以上返回候选列表/确认 token；确认时按 memory ID 更新，禁止二次模糊 LIKE。

### P1-5：recall_count 真能代表“模型实际用了这条记忆”吗？

**答案：只能近似。**

当前用固定词表检查 memory 文本和 reply 是否共享“医院/面试/喜欢”等词。它会漏掉“程序员/广告项目”等实际引用，也可能因通用词“喜欢”误记使用。

证据：`GeneralAiReplyWorkflow.java:459-465`。

建议：Provider structured output 返回 `usedMemoryIds`，服务端校验其必须属于本次 selected IDs；确定性 fallback 明确登记自己的 source IDs。

### P1-6：Subject isolation 对 PET 和 SHARED 同样完整吗？

**答案：不完整。**

SQL 前置 eligibility 目前只对 USER 做严格排除；PET/SHARED/UNKNOWN 均允许全部 memory 类型进入 48 个候选，仍可能被不相关的高 importance USER memory 挤占。

证据：`RelevantMemoryRetriever.java:46-66,110-115`。

建议：建立 Subject × MemoryCategory eligibility 表，并直接体现在 SQL namespace 条件中，再评分、TopK。

### P1-7：Open Topic 注入上下文时会跳过不可展示的 top1 吗？

**答案：不会。**

`context()` 先 `ORDER ... LIMIT 1`，之后才检查 JSON status。若 top1 是 ACTIVE row 但内部 status 不可展示，较低优先级的合法 PENDING topic 也不会进入上下文。

证据：`OpenTopicService.java:122-132`。

建议：在 SQL 中用 JSON status 过滤，或读取小批候选后选首个 displayable topic。

### P1-8：Verifier 拒绝了错误回复，会展示它提供的安全 fallback 吗？

**答案：不会。**

`ResponseVerifier` 返回了 reasonCode 和 safeFallback，但 `PetReplyOrchestrator` 只取 reasonCode 并抛 503。Provider 本身不可用时也直接 503，即使已经生成 deterministic fallback。

证据：`ResponseVerifier.java:36-77`、`PetReplyOrchestrator.java:38-58`。

建议：把“Provider 网络失败”“结构输出失败”“语义 verifier 拒绝”分开；对后两者可持久化经过 input/output safety 的 deterministic fallback，并标记 FALLBACK，而不是全部伪装成 provider unavailable。

## 五、Grill Me — P2

### P2-1：Story 合法事实会不会被过宽的输出黑名单误杀？

**答案：会有风险。**

Provider 输出禁词包含“狐狸、受伤、生病、新的城市”，而这些也可能是服务端已确认剧情/用户事实。合法复述会被当成 safety violation。

证据：`OpenAiPetContentGenerator.java:39-40,225-239`。

建议：把依赖/操控类安全短语与世界事实词分开；剧情事实使用 allowed fact IDs，而不是全局词级封禁。

### P2-2：生成长度的“字数”与产品 code point 限制一致吗？

**答案：不一致。**

输入额度使用 code points，Provider 输出校验使用 Java UTF-16 `String.length()`；emoji/部分扩展字符会按两个单位计算。

证据：`ChatQuotaService.java:41-43`、`OpenAiPetContentGenerator.java:225-231`。

建议：统一使用 code point 计数，并对中文、emoji、组合字符建立边界测试。

### P2-3：自动记忆写入全部经过同一个 Safety Gate 吗？

**答案：显式 Memory Action 经过；自动提取没有经过同一个 Gate。**

General workflow 依赖 `MemoryWritePolicy`，Legacy general route 则在生成成功后直接 extractor + upsert。两条自动记忆路径的准入语义和事务行为不同。

证据：`GeneralAiReplyWorkflow.java:193-197`、`PetService.java:1036-1042`。

建议：统一为 `MemoryPersistenceDecision`，包含 subject、speechAct、sensitivity、source、confidence、transaction phase；两条 route 共用。

### P2-4：“把这件事记住”一定记的是用户眼前选中的那条吗？

**答案：不一定。**

Shared memory 显式请求只查 15 分钟内上一条 USER 消息，不使用 Flutter 已有 memoryId/openTopicId/eventRecordId，也不要求紧邻 turn。中间存在多条用户消息时可能记错。

证据：`SharedMemoryService.java:87-113`。

建议：优先显式 target ID；没有 ID 时仅允许紧邻可见 turn，并在有多个候选时确认。

### P2-5：每次聊天成功后的刷新成本是多少？

**答案：当前至少 5 个请求。**

`_postSuccessRefresh()` 调 HomeState 和 ChatPolicy；HomeState 又并行请求 state、care、progress、aiStatus，ChatPolicy 再请求 policy。Reply DTO 已经携带 policy，因此存在重复请求。

证据：`chat_page.dart:178-182`、`home_state.dart:59-100`。

建议：回复 DTO 的 policy 直接 hydrate ChatPolicyState；根据 action result 定向刷新 state/event/care，保留一次兜底 full refresh。

### P2-6：Event mark-read 失败用户能知道吗？

**答案：不能。**

Flutter 捕获所有异常并返回 false，没有 error 状态、提示或后台重试。服务端读状态正确，但网络失败会让提醒继续出现而没有解释。

证据：`event_state.dart:48-59`。

建议：保留幂等 ID，展示非阻塞错误并在页面恢复/下次进入时重试一次。

### P2-7：限流与并发锁在多实例部署中一致吗？

**答案：不一致。**

ChatAbuseGuard 的 buckets、activeUsers、seenRequestIds 全在 JVM 内存。进程重启会清空，多实例各自计数。当前项目若坚持单实例可接受，但不能把它当成全局强保证。

证据：`ChatAbuseGuard.java:16-64`。

建议：在不引入 Redis/MQ 的项目约束下，用 MySQL 短期 request/usage 表和唯一索引承担强幂等；内存 guard 只做快速 UX 限流。

## 六、路由层的长期结构风险

当前同时存在：

1. `ChatIntentDetector` 候选意图；
2. `ConversationUnderstandingService` 结构语义；
3. `PetService.routeFor()` Legacy contains 路由；
4. `ReliableActionService` 动作路由；
5. Story matcher；
6. `GeneralAiReplyWorkflow` 独立的 hard fact/profile/open-topic/memory 分支。

这不是立即 P0，因为关键动作已有最终 Gate；但它已经真实产生过 Legacy Router 绕过 Gate 的回归。继续增加词条会让不同路由对同一句话产生不同结论。

建议的收口方向不是引入 Agent Framework，而是形成一个服务端 `ChatDecision`：

```text
ChatDecision
  currentMessageId
  semantic { intent, subject, speechAct, target, confidence }
  referenceResolution
  selectedRoute
  selectedCapability
  selectedEventRecordId / topicId / memoryIds
  sideEffectDecision
  groundedFactIds
  responseMode { DETERMINISTIC, PROVIDER }
```

所有 executor 只接收这个 immutable decision；Legacy route 只能是候选，不再独立解释原始文本。

## 七、优先修复顺序

1. P0 Provider failure 的领域写入一致性。
2. P0 Legacy duplicate reply 一对一关联。
3. P1 stale PENDING 与 quota reservation normalization。
4. P1 memory forget/update 多候选确认。
5. P1 typed reference resolution 与 clarification。
6. P1 verifier fallback 分级处理。
7. P1 PET/SHARED memory namespace filter。
8. P2 自动记忆准入统一、定向刷新和 read 重试。

## 八、验证结果

- Backend JUnit：273 passed，0 failed。
- 隔离 Real MySQL：12 passed，0 failed。
- Conversation Eval：147/147。
- Companion Style：25/25。
- Focus/State：31/31。
- Semantic Safety Matrix：50/50。
- Flutter format：105 files，0 changed。
- Flutter analyze：No issues found。
- Flutter tests：222 passed，0 failed。
- `git diff --check`：通过。

测试通过证明当前覆盖的不变量成立，不等于未覆盖的跨事务崩溃、并发主动消息插入、模糊多记忆修改等风险不存在；这些已在上面的 Grill Me 中单独列出。

## 九、最终判定

- `CHAT_SEMANTIC_SAFETY_V1 = PASS`
- `CHAT_END_TO_END_CORRECTNESS = PARTIAL`
- `CHAT_GRILL_ME_OPEN_ISSUES = 17`

