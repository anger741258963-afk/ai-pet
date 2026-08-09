# Chat Semantic Safety & Routing Hardening V1 Report

## Result

`CHAT_SEMANTIC_SAFETY_V1 = PASS`

本轮将聊天产生业务副作用的授权从关键词候选路由收口到结构化语义与服务端事实：`SpeechAct + Subject + ActionTarget + Capability + Precondition + SideEffectSafetyGate`。真实隔离 MySQL 用例曾复现 Legacy Router 绕过 Gate 的 P0，修复后同一事件下用户自述不再推进剧情，明确宠物建议仍可正常推进。

## P0

- Query triggers recall：`FIXED`
- User statement triggers event advice：`FIXED`
- Raw content in diagnostics：`FIXED`（停止新写入；未对未知环境历史数据执行危险全表更新）

## Semantic Model

- SpeechAct：`server-java/src/main/java/com/virtualaipet/conversation/ConversationModels.java`、`ConversationUnderstandingService.java`
- Subject：`server-java/src/main/java/com/virtualaipet/conversation/ConversationModels.java`、`ConversationUnderstandingService.java`
- ActionTarget：`server-java/src/main/java/com/virtualaipet/conversation/ConversationModels.java`、`ConversationUnderstandingService.java`
- SideEffectSafetyGate：`server-java/src/main/java/com/virtualaipet/conversation/SideEffectSafetyGate.java`
- ReferenceResolver：`server-java/src/main/java/com/virtualaipet/conversation/ReferenceResolver.java`

`ChatIntentDetector` 只产生候选意图。Recall、普通外出、照顾、改名及显式记忆动作必须由 `ConversationUnderstandingService` 生成 `ActionRequest`，再经过 `CapabilityRegistry`、`SideEffectSafetyGate` 和 `ReliableActionService`。剧情建议使用同一 Safety Gate 的 event-advice 分支，并且在最终数据库变更前再次授权，Legacy Router 不能绕过。

## Query vs Action

- “你回来了吗？”：`NO SIDE EFFECT`
- “回来吧”：`RECALL`
- “什么时候回来？”：`NO SIDE EFFECT`
- Soft request（如“你能回来陪我吗？”）：`PASS`

查询类表达被归为 `QUESTION`/世界事实查询。明确祈使或语义请求归为 `COMMAND`/`REQUEST`。V1 对 `QUESTION` 默认禁止业务副作用。

## Event Advice

- User self statement isolation：`PASS`
- Pet advice：`PASS`
- Active event relevance：`PASS`

最终执行必须同时满足：非 USER subject/target、`COMMAND`/`REQUEST`、`PET`/`ACTIVE_EVENT` target、活动事件处于 `WAITING_USER_CHOICE`、现有剧情 choice matcher 接受。服务端 `RealitySnapshot.eventPhase` 已改为读取活动事件真实状态；没有活动事件时才回退到宠物状态。

## Conversation Focus

- Current message excluded from prior：`PASS`
- Multi-turn continuation：`PASS`
- Shared experience：`PASS`
- Pronoun resolver：`PASS`

`ConversationContext` 明确分离 `currentMessage` 与 `previousMessages`。历史查询使用 `id < currentMessageId`，既排除当前消息，也不会在并发请求下把后来的消息错误当成 prior。
承接句会从最近一条可结构化的 USER 历史消息继承主题，而不是把紧邻的 PET 回复误当作主题；已覆盖“医院计划 → 宠物回应 → 有点紧张”。

## Open Topics

- Multi-topic ranking：`PASS`
- Hospital：`PASS`
- Interview：`PASS`
- Defense：`PASS`
- Travel：`PASS`
- Work / Work Event：`PASS`
- Temporal matching：`PASS`
- Ambiguous completion safety：`PASS`

活动话题一次查询后在内存中按语义命中、实体、时间窗口与近期性排序。计划类型统一支持 `HOSPITAL_VISIT`、`JOB_INTERVIEW`、`EXAM`、`DEFENSE`、`TRAVEL`、`WORK_EVENT`。仅“我回来了”不会在多个候选之间猜测完成项；明确“医院回来啦”“答辩结束了”等只关闭对应实例。

## Memory

- Subject filtering：`PASS`
- PET experience isolation：`PASS`
- TopK after filtering：`PASS`
- Recall count only after use：`PASS`
- Provider failure no increment：`PASS`

`RelevantMemoryRetriever` 先按 conversation subject 做 eligibility 过滤，再评分和 Top K；USER 主题默认排除无关 `PET_EXPERIENCE`、`PET_ADVICE`、`SHARED_IMPORTANT_EVENT`。检索阶段只读；只有回复成功且最终回复实际引用候选记忆时才调用 `recordUsed`。

## Retry

- Retry refreshes shared state：`PASS`

正常发送与 Retry 共用 `ChatPage._postSuccessRefresh()`，同时刷新 `HomeState` 与 `ChatPolicyState`。Widget 回归验证 Retry 成功后重新请求服务端状态并立即更新 Chat Header；首页、事件呈现和快捷问题共享同一 `HomeState` 快照。

## Event Read

- `COMPLETED_UNREAD`：`PASS`
- `COMPLETED_READ`：`PASS`
- Read persistence：`PASS`

复用并验证现有 read lifecycle：数据库 `pet_event_record.result_read_at`；服务端 ownership 校验和 `COALESCE(result_read_at, ...)` 幂等写；Flutter Event API、Gateway、`EventState`、详情页 mark-read 与 Home refresh 已接通。只有 unread completed result 产生首页提醒。

## ResponseVerifier

- Known forest regression：`PASS`
- General subject isolation：`PASS`
- No keyword-only verifier：`PASS`

保留森林事故回归，同时增加通用 claim-type 隔离：USER life 主题且允许来源不含 `PET_EVENT`/`STORY` 时，拒绝宠物第一人称“我去了/我刚从……回来/我看见/我发现/我遇到/我在外面”等体验声明。Verifier 使用 subject、response strategy、fact provenance 与允许的 context source，不新增第二个 LLM verifier。

## Privacy

- Raw chat in structured metadata：`NO`（当前新写入路径）
- Raw memory in diagnostic metadata：`NO`

最终与 `PENDING` metadata 只保留结构字段和 ID：intent、subject、speechAct、actionTarget、topicType、confidence/route、fact IDs、memory IDs、reason/status。已移除 `oldConversationFocus`、`newConversationFocus` 及可还原的 `ROLE: content`。`topicType` 仅允许大写结构编码；无法结构化时退化为 Subject enum，而不是保存原文。

历史数据处理原则：本轮没有对未知生产数据执行全表清理。可先在目标环境做只读审计，再决定是否对已确认 local/dev 数据做范围受控清理：

```sql
SELECT id, pet_id, created_at
FROM pet_chat_message
WHERE JSON_CONTAINS_PATH(structured_metadata_json, 'one',
  '$.oldConversationFocus', '$.newConversationFocus');
```

## Evaluation

- Previous conversation scenarios：`147/147`
- Style：`25/25`
- Focus：`31/31`
- New semantic safety：`50/50`
- Semantic scenario total：`253/253`
- Backend JUnit：`273 passed, 0 failed`
- Additional isolated MySQL：`12 passed, 0 failed`
- Flutter：`222 passed, 0 failed`
- Executed automated test cases total：`507 passed`（273 Backend + 12 MySQL + 222 Flutter）

## Side Effect Tests

- Query no mutation：`PASS`
- Recall mutation：`PASS`
- User plan no event mutation：`PASS`
- Pet event advice mutation：`PASS`

新建 `ChatSemanticSafetyTest` 提供 50 条 Sentence × Context × Expected Side Effect 交叉矩阵；隔离 MySQL 进一步断言真实 `pet_state`、`pet_event_record` 与 `pet_memory.recall_count`。

## Real MySQL

- Query vs recall：`PASS`
- Event advice isolation：`PASS`
- Multi-plan completion：`PASS`
- Memory recall count：`PASS`
- Diagnostic metadata serialization：`PASS`
- Temporary DB cleanup：`PASS`

命令：`./tools/conversation-intelligence-mysql.sh`。脚本创建唯一临时数据库并在结束后清理；本次最终运行 12/12 通过。

## Flutter

- Retry refresh：`PASS`
- Event read refresh：`PASS`
- `dart format lib test`：`PASS`（105 files，0 changed）
- `flutter analyze`：`PASS`（No issues found）
- `flutter test --reporter compact`：`PASS`（222/222）

## Validation Commands

```text
cd server-java && mvn test
./tools/conversation-intelligence-mysql.sh
cd flutter-client && dart format lib test
cd flutter-client && flutter analyze
cd flutter-client && flutter test --reporter compact
git diff --check
```

## Final Gate

1. 问句不能误执行业务动作：`PASS`
2. 用户自述不能误推进宠物剧情：`PASS`
3. 本轮聊天动作副作用经过统一 Safety Gate：`PASS`
4. 当前消息与 prior context 明确分离：`PASS`
5. Shared conversation 正确识别：`PASS`
6. pronoun 不再固定映射 NPC：`PASS`
7. 多 Open Topic 能安全匹配：`PASS`
8. 所有支持的 Plan 类型闭环一致：`PASS`
9. Memory Retrieval 有 subject isolation：`PASS`
10. Provider fail 不污染 recall_count：`PASS`
11. retry 成功刷新共享状态：`PASS`
12. diagnostic metadata 不保存原始聊天正文：`PASS`
13. Real MySQL P0 验证通过：`PASS`
14. 所有旧 Regression 不回归：`PASS`

`CHAT_SEMANTIC_SAFETY_V1 = PASS`
