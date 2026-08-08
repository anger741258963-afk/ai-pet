# P0-CHAT-REPLY-ORCHESTRATION-F6 执行记录

**日期：** 2026-07-18  
**结论：** `P0-CHAT-REPLY-ORCHESTRATION-F6：PASS`

## 1. 原问题与根因

旧链路虽然能守住数据库事实、剧情状态和记忆权限，但存在多个最终文案出口：

- `HardFactReplyService` 同时识别意图、查询事实并直接拼接完整中文回复；
- 剧情建议和剧情事实有各自的最终文案路径；
- Provider 不可用时，大量问题落入同一类通用 companion fallback；
- Runtime Prompt 无法明确区分“可用上下文”和“与当前问题相关的上下文”。

因此，关系问题即使没有伪造事实，也可能被当前位置、当前活动或待处理事件带偏，例如用树林、散步回答“你爱我吗”。问题不是单条文案，而是表达出口分散、意图相关事实没有隔离。

## 2. 最终回复链路

当前统一链路为：

```text
用户输入
→ 输入安全、滥用防护与权限检查
→ ChatIntentDetector
→ 必要时 StoryExecutionRouter / 规则引擎执行业务动作
→ HardFactReplyService.ground / 剧情事实查询
→ GroundedReplyContext
→ PetReplyOrchestrator
→ PetContentService + PetChatPromptBuilder
→ Provider 生成表达
→ 输出安全审核 + 事实/意图相关性检查
→ 保存 PET 消息与非敏感调试元数据
```

Provider 不可用、超时、输出审核失败或相关性检查失败时，`IntentReplyFallback` 按当前意图生成确定性 fallback。业务事实、事件推进、关系变化和记忆写入仍由后端决定。

## 3. 统一结构

### 3.1 意图

`ChatIntent` 统一覆盖：

- `RELATIONSHIP_AFFECTION`
- `RELATIONSHIP_REASSURANCE`
- `USER_EMOTIONAL_SUPPORT`
- `PET_PREFERENCE`
- `CURRENT_LOCATION`
- `CURRENT_MOOD`
- `CURRENT_ACTIVITY`
- `ACTION_TIMING`
- `RETURN_TIMING`
- `CURRENT_EVENT`
- `RECENT_EXPERIENCE`
- `EVENT_ADVICE`
- `MEMORY_COMMAND`
- `OPEN_COMPANION_CHAT`

意图只选择事实、Prompt 重点、fallback 和记忆策略，不绑定唯一最终回复。

### 3.2 事实与动作结果

- `GroundedFactResult` 返回 `intent`、结构化 facts、factIds、`exactAnswerRequired`、confidence、不可改变事实、未知事实和失败 fallback。
- `StoryActionResult` 返回规则引擎已经决定的 `acceptedAdvice`、新阶段、新地点、新活动、结果事实和用户可见摘要。
- `GroundedReplyContext` 汇总用户问题、宠物资料、关系阶段、状态、事件、相关事实、动作结果、相关记忆、最近消息、不可改变事实和未知事实。

`HardFactReplyService.resolve` 仅为现有兼容调用和 Provider 失败保留；主回复流程使用 `ground`，不再让硬事实服务垄断最终 PET 文案。

## 4. Prompt 与上下文隔离

`PetChatPromptBuilder` 统一构建运行时 System Prompt，并明确要求：

1. 第一优先级直接回答用户当前问题；
2. 不为了展示上下文强行提及地点、活动、事件或记忆；
3. 只使用后端提供且与问题相关的事实；
4. 关系问题直接回应喜欢、在意、关系和用户感受；
5. 未知事实明确说不知道或尚未确定；
6. personality 只影响语气，不改变事实；
7. 普通回复为 1～3 句，不解释系统、数据库、模型或记忆机制；
8. 不制造排他性依赖。

关系与情绪支持意图不会把地点、活动、当前事件、相关记忆或最近消息作为可自由发挥的上下文传给模型，从输入侧阻断无关事实污染。

## 5. 模型输出约束

`PetReplyOrchestrator` 是用户可见 PET 回复的统一出口，并在输出审核之后增加轻量事实与相关性校验：

- 关系回复若转向树林、湖边、散步、外出等无关内容，拒绝原输出；
- 关系回复没有直接出现喜欢、在意、重要、想念等关系语义时，拒绝原输出；
- 位置回复缺少已确认地点时，拒绝原输出；
- 后端明确时间未知时，拒绝模型补造具体时刻；
- 宠物身份与已确认名称冲突时，拒绝原输出。

被拒绝的原始模型文案不会写入聊天历史，系统改用当前意图对应的安全 fallback。

## 6. 按意图 fallback

`IntentReplyFallback` 分别处理关系确认、关系安抚、用户情绪支持、偏好、位置、心情、行为、出发时间、返回时间、当前事件和普通陪伴聊天。

- 关系问题不会降级到地点或散步文案；
- 无确定时间时明确说明尚未决定，不伪造时刻；
- personality 可改变表达语气，但所有 personality 使用同一组事实；
- 普通 fallback 会根据当前问题和已确认状态选择相关表达，不再所有问题返回同一句。

## 7. 剧情动作边界

剧情建议只有同时满足以下条件才会执行：

1. `ChatIntentDetector` 识别为 `EVENT_ADVICE`；
2. `StoryAdviceMatcher` 确认文本确实属于当前事件建议。

“为什么想去树林附近？”属于 `CURRENT_EVENT`，只查询事实，不会误推进剧情。

“可以去，但别走太远。”由规则引擎先决定接受建议、新阶段、地点与活动，再将 `StoryActionResult` 交给模型自然表达。模型返回的 suggestedAction 不参与业务状态更新。

## 8. 记忆与安全边界

- 关系问题不直接触发 `ChatMemoryExtractor`，避免把临时安抚问题错误沉淀为用户事实；
- 是否写记忆、是否生成日记仍由现有后端策略决定；
- 输入安全拦截仍早于模型，输出审核仍早于落库；
- 安全拦截的调试路径记录为 `SAFETY_RESPONSE`，不会伪造 PET 回复。

## 9. 可观测性

每条最终回复保存以下非敏感元数据：

- `requestId`
- `detectedIntent`
- `replyPath`
- `requestedReplyPath`
- `modelInvoked`
- `modelSucceeded`
- `fallbackType`
- `groundedFactIds`
- `storyActionExecuted`
- `safetyDecision`
- `providerLatencyMs`
- `generationStatus`
- `source`

`replyPath` 支持 `STORY_ACTION_LLM`、`GROUNDED_FACT_LLM`、`GENERAL_COMPANION_LLM`、`INTENT_FALLBACK` 和 `SAFETY_RESPONSE`。

本地、dev、test 环境且启用 dev auth 时，可通过已鉴权且校验宠物归属的接口查询：

```text
GET /api/dev/chat-debug/pets/{petNo}/replies/{requestId}
```

接口不返回完整用户消息、System Prompt 或敏感记忆；生产 profile 不注册该控制器。

## 10. 自动化测试

新增或扩展测试覆盖：

- 关系确认与关系安抚意图优先于偏好和普通聊天；
- 关系 Prompt 不包含地点、活动和事件污染；
- Provider 成功时使用统一 LLM 出口；
- 关系模型输出跑题时拒绝并使用关系 fallback；
- 输出安全审核失败时不保留原始输出；
- 已知位置必须出现在位置回复；
- 未知出发/返回时间不得补造具体时刻；
- StoryActionResult 只作为已确定事实传给模型；
- 不同 personality 只改变 fallback 语气；
- `HardFactReplyService.ground` 返回结构化事实和 factIds；
- D01 事件原因查询不推进剧情并返回已确认原因。

最终门禁：

| 命令 | 结果 |
| --- | --- |
| `cd server-java && mvn test` | PASS，161 tests，0 failure，0 error |
| `cd flutter-client && dart format .` | PASS，72 files，0 changed |
| `cd flutter-client && flutter analyze` | PASS，0 issues |
| `cd flutter-client && flutter test` | PASS，120 tests |

Flutter 本轮没有业务代码修改；仍执行完整客户端回归，确认聊天历史、状态机、时间、角色和页面布局没有受到响应元数据变更影响。

## 11. 真实 HTTP 验收

使用本地 Spring Boot、真实 MySQL、独立性格测试宠物依次发送九条消息。当前机器没有 `VIRTUAL_PET_AI_API_KEY` 或 `OPENAI_API_KEY`，因此本次真实 HTTP 验收如实验证 Provider 不可用链路，`modelInvoked=false`；Provider 成功与输出拒绝路径由 mock Provider 自动化测试覆盖。

| 用户消息 | detectedIntent | replyPath | groundedFactIds | 最终回复摘要 |
| --- | --- | --- | --- | --- |
| 你爱我吗？ | RELATIONSHIP_AFFECTION | INTENT_FALLBACK | PET_RELATIONSHIP.STAGE | 直接说明在意，并保留健康边界 |
| 你是不是不喜欢我？ | RELATIONSHIP_REASSURANCE | INTENT_FALLBACK | PET_RELATIONSHIP.STAGE | 直接否定担忧，不转向地点或事件 |
| 我对你重要吗？ | RELATIONSHIP_AFFECTION | INTENT_FALLBACK | PET_RELATIONSHIP.STAGE | 直接回答重要性 |
| 你会想我吗？ | RELATIONSHIP_AFFECTION | INTENT_FALLBACK | PET_RELATIONSHIP.STAGE | 直接回应关系感受 |
| 你喜欢做什么？ | PET_PREFERENCE | INTENT_FALLBACK | PET_PROFILE.PREFERENCE | 回答偏好，并只引用已有生活事实 |
| 你现在在哪里？ | CURRENT_LOCATION | INTENT_FALLBACK | PET_STATE.CURRENT_LOCATION | 返回真实地点“湖边小屋” |
| 你什么时候回来？ | RETURN_TIMING | INTENT_FALLBACK | PET_STATE.RETURN_PLAN | 说明当前没有未完成外出计划和确定返回时间 |
| 为什么想去树林附近？ | CURRENT_EVENT | INTENT_FALLBACK | STORY_FACT.D01_FACT | 回答已观察到蓝光且来源未知，不推进剧情 |
| 可以去，但别走太远。 | EVENT_ADVICE | INTENT_FALLBACK | STORY_ACTION.906 | 表达规则引擎已接受建议并前往树林边缘 |

最后一条消息后数据库状态为 `OUTING / MIST_FOREST / WALK`，证明剧情结果来自规则引擎。验收创建的临时用户和宠物数据已删除，临时 18080 服务已停止；原有 8080 进程未被修改。

## 12. 本轮未做与后续环境项

- 未改变 Flutter 聊天功能或视觉；
- 未删除安全审核、事件规则引擎或记忆策略；
- 未引入微服务、MQ、Redis 或向量数据库；
- 未开始 D05 或新增剧情；
- 如需验证真实外部 Provider 的最终中文表达，需要在本地配置有效 AI API Key 后重复第 11 节验收。该环境项不影响统一出口、关系相关性防护和按意图 fallback 的代码门禁。

## 13. 最终结论

统一模型表达出口、结构化事实、规则动作边界、关系类问题、意图 fallback、输出审核和可观测性均已落地并通过自动化与真实 fallback 验收：

`P0-CHAT-REPLY-ORCHESTRATION-F6：PASS`
