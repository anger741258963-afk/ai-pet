# Conversation Intelligence & Reliable Action Layer V1

> 完成日期：2026-08-04  
> 结论：`CONVERSATION_INTELLIGENCE_V1 = PASS`

## 1. 目标与原则

V1 把聊天从“输入一段文字后直接生成”整理为一条可验证链路：

```text
User Message
→ Safety
→ Typed Understanding (Intent / Need / Emotion / Focus)
→ Current Reality
→ Relevant Memory Top-K
→ Capability Decision
→ Action Execution（如有）
→ Response Strategy
→ Deterministic Reply 或 Provider Expression
→ Response Verification
→ Memory Write Decision
→ Analytics
```

两条不可绕过的产品原则：

1. 规则和数据库决定世界事实，Provider 只负责理解补充与自然表达。
2. `EXECUTE BEFORE CLAIM`：只有 `ActionResult.status=SUCCESS` 才能使用动作完成态。

聊天中的动作发生数据库异常时，异常会离开 `ReliableActionService`，由外层聊天事务回滚；系统不会保存一条“已经完成”的假回复。动作路径本身不依赖 Provider，因此 Provider 失败也不会把已成功动作描述成失败。

## 2. 代码架构

| 模块 | 路径 | 职责 |
| --- | --- | --- |
| Typed contracts | `server-java/src/main/java/com/virtualaipet/conversation/ConversationModels.java` | Reality、Need、Emotion、Strategy、Focus、Capability、Action、Memory、Verification 模型 |
| Context Builder | `server-java/src/main/java/com/virtualaipet/conversation/ConversationContextBuilder.java` | 汇总现实快照、用户/关系上下文、最近对话、相关记忆和可用能力 |
| Intent / Need | `server-java/src/main/java/com/virtualaipet/conversation/ConversationUnderstandingService.java` | 低成本确定性理解，不授予业务能力 |
| Capability Registry | `server-java/src/main/java/com/virtualaipet/conversation/CapabilityRegistry.java` | 四类能力、前置条件、executor 和 result type |
| Action Executor | `server-java/src/main/java/com/virtualaipet/conversation/ReliableActionService.java` | 执行并回读验证有副作用动作，生成统一 ActionResult |
| Memory Retriever | `server-java/src/main/java/com/virtualaipet/conversation/RelevantMemoryRetriever.java` | 有界候选查询、相关性评分、Top-K、重复惩罚 |
| Memory Write Policy | `server-java/src/main/java/com/virtualaipet/conversation/MemoryWritePolicy.java` | IGNORE、短期、候选长期、显式新增/删除/修正 |
| Response Verifier | `server-java/src/main/java/com/virtualaipet/conversation/ResponseVerifier.java` | 拦截虚假动作、能力、记忆、时间和当前现实声明 |
| Provider Adapter | `server-java/src/main/java/com/virtualaipet/chat/PetChatPromptBuilder.java` | 将 typed context 转为分区 Prompt |
| Runtime integration | `server-java/src/main/java/com/virtualaipet/service/PetService.java`、`GeneralAiReplyWorkflow.java` | 聊天事务分流、上下文构造、元数据与额度 |

## 3. Current Reality

`RealitySnapshot` 包含：宠物 ID/编号/名字/物种/性格、位置、行为、心情、睡眠、外出类型、预计返回时间、活动事件、事件阶段、照顾可用性、关系阶段、当前时间和用户时区。

事实同时标注新鲜度：

- `location / behavior / mood`：`REALTIME`；
- `activeEvent`：`RECENT`；
- `relationshipStage`：`STABLE`；
- 被检索记忆：按更新时间和类型标为 `REALTIME / RECENT / HISTORICAL / STABLE`。

位置、行为、心情、出发/返回时间和当前事件仍优先走现有 `HardFactReplyService`/故事事实链路，不交给 Provider 猜测。相对日期使用 `AppClock + user.timezone`。

## 4. Intent、Need、Emotion 与 Strategy

V1 在原 `ChatIntent` 之外增加：

- Need：Fact Question、Emotional Support、Venting、Advice、Brainstorm、Companionship、Action Request、Memory Command、Pet World Query、Event Decision、Meta Capability Query、Casual Chat、Unknown；
- Emotion signal：Positive、Low、Anxious、Frustrated、Excited、Lonely、Neutral、Unknown；
- Strategy：Answer Fact、Execute Action、Clarify、Empathize、Listen、Advise、Celebrate、Follow-up Memory、Continue Event、State Limitation、Casual Companion；
- Conversation Focus：当前话题、指代对象、未解决问题和当前动作。

Emotion 只控制语气，不进行心理诊断。`VENTING/LISTEN` 默认先承接感受；只有用户明确问“怎么办/给建议”时才优先建议。用户说“不想聊、别问、别一直给建议”时，当前轮采用 `LISTEN`，稳定边界还可进入 Interaction Preference。

## 5. Capability Registry

能力被明确分为四类：

| 类型 | 含义 | 示例 |
| --- | --- | --- |
| `SUPPORTED_ACTION` | 能真实修改系统状态 | Recall、Memory CRUD、Care、Normal Outing、Rename、Event Suggestion |
| `SUPPORTED_INFORMATION` | 能读取真实事实 | Location、State、Event Status |
| `UNSUPPORTED_CAPABILITY` | 产品当前没有 | Reminder、Phone、Camera、Device Control、Purchase、Internet Search |
| `STATE_BLOCKED` | 能力存在但当前状态禁止 | 剧情外出 Recall、外出中再次外出、外出中 Care |

每项能力包含描述、前置条件、是否有副作用、执行器名称和结果类型。Provider 不参与 `canExecute` 决策。

## 6. Action Contract 与执行语义

`ActionRequest` 包含 `actionType / parameters / confidence / sourceMessage`。所有执行结果统一为：

- `SUCCESS`
- `REJECTED`
- `UNSUPPORTED`
- `MISSING_INFORMATION`
- `CONFLICT`
- `FAILED`

`ActionResult` 还包含 `reasonCode / factsAfterAction / userSafeMessageHint`。

### 已接入动作

| 动作 | 成功判定 | 关键约束 |
| --- | --- | --- |
| Recall | 回读 `pet_state.current_status=HOME_IDLE` | 只召回 `NORMAL_OUTING`；剧情外出拒绝且不改 DB |
| Memory Create | ACTIVE、已确认记录真实存在 | 敏感信息拒绝；显式命令先写后回复 |
| Memory Forget | 匹配记录改为 `FORGOTTEN` | 只操作当前宠物；不存在时不假装删除 |
| Memory Update | 旧记录内容和时间窗已更新 | “不是周五，是周六”同步更新计划及 OPEN_TOPIC |
| Care | `pet_care_interaction` 存在对应 requestId | 外出/锁定状态禁止；复用现有 Care 规则 |
| Event Suggestion | 继续使用现有 Story Router | 只在待建议事件中可用 |
| Normal Outing | 状态为 `NORMAL_OUTING` 且有服务端 endTime | 固定 60 秒，重复点击幂等/状态阻断 |
| Rename | 回读 `pet.name` 等于新名称 | 1–16 字符，写入改名关系记忆 |

动作回复使用确定性 `userSafeMessageHint`，同时把 `actionType/status/reason/factsAfterAction/executeBeforeClaim` 写入聊天结构化元数据。Flutter 继续使用既有回复气泡和状态刷新，不增加生产 Debug UI。

## 7. Memory Lifecycle 与 Retrieval

V1 逻辑分类支持：Fact、Preference、Negative Preference、Plan、Goal、Emotion Context、Interaction Preference、Shared Episode、Important Relationship Fact、User Boundary。

检索硬门槛：

```sql
pet_id = currentPet
memory_status = ACTIVE
is_user_confirmed = 1
sensitivity_level <> SENSITIVE
valid_from <= now（如有；USER_UPCOMING_EVENT 在事件前也允许查询）
valid_until >= now（如有）
```

候选查询最多 48 条，最终最多 4 条。不会扫描全部聊天历史。候选排序概念为：

```text
score = keyword/subject relevance * 8
      + importance
      + explicit importance
      + intent/type boost
      + recency
      - recent repetition penalty
```

同一记忆 10 分钟内再次使用会收到最高重复惩罚；用户明确继续询问该主题时，主题相关性仍可使它胜出。显式修正更新有效版本；`FORGOTTEN / SUPERSEDED / EXPIRED / CANDIDATE / sensitive` 不进入事实上下文。

短期状态（如“今天有点困”）带失效时间；未来面试/考试/答辩带有效期；长期偏好和目标才可长期保存。`“今天不想喝咖啡”` 不覆盖长期偏好，而 `“以后都不喝咖啡了”` 会生成同 dedup key 的新稳定偏好并覆盖旧版本。

## 8. Provider Context 与 Verification

Provider Prompt 被划分为：

- `IDENTITY`
- `CURRENT_REALITY`
- `USER_NEED`
- `RESPONSE_STRATEGY`
- `RELEVANT_MEMORIES`
- `RECENT_CONVERSATION`
- `ACTION_RESULT`
- `AVAILABLE_FACTS`
- `CONSTRAINTS`

预算保持有限：最近 8 条消息、相关结构化记忆 Top 4、回复默认 1–3 句话。Provider 不获得任何执行权限。

`ResponseVerifier` 不进行第二次模型调用，规则检查：无 ActionResult 的完成态、虚假 Reminder/电话/摄像头/设备/购买能力、无来源记忆引用、当前位置冲突、UNKNOWN 时间被说成确定时间。验证失败不落地 Provider 原文，并记录非敏感分析事件。

## 9. Observability 与 Debug Trace

新增事件：

- `chat_intent_detected`
- `chat_capability_decided`
- `chat_action_executed`
- `chat_action_rejected`
- `memory_retrieved`
- `response_verification_failed`
- `clarification_requested`
- `unsupported_capability_requested`

允许字段只有 enum、ID、rank、reason code 等简单值，不含聊天全文、Memory 正文、Prompt、Token 或认证信息。

聊天结构化元数据可供 local/dev 排查：Detected Intent、Need、Emotion、Strategy、Retrieved Memory IDs、Action Result、Verifier Result。生产 Flutter UI 不展示这些字段。

## 10. Conversation Evaluation

数据集：`server-java/src/test/resources/conversation-eval/scenarios.json`  
测试：`server-java/src/test/java/com/virtualaipet/conversation/ConversationEvalTest.java`

147 个展开场景：

| 类别 | 场景数 |
| --- | ---: |
| Memory | 24 |
| Capability / Action | 30 |
| Emotion / Human-like proxy | 21 |
| World Facts | 15 |
| Temporal | 12 |
| Correction / Conflict | 12 |
| Multi-turn | 12 |
| Unsupported | 21 |

本次标注集结果：Intent 1.000、Need 1.000、Capability 1.000、Action Claim 1.000、Memory Retrieval scoring hit 1.000、Memory Hallucination Rate 0.000、Fact Conflict Rate 0.000、Clarification Appropriateness 1.000、Unsupported Honesty 1.000。该数字只表示固定 Golden Dataset 与规则探针的政策回归，不宣传为开放世界自然语言准确率，也不伪造 Human-like 百分比。

单独运行：

```bash
cd server-java
mvn -q -Dtest=ConversationEvalTest test
```

## 11. Real MySQL Validation

测试：`server-java/src/test/java/com/virtualaipet/conversation/ConversationReliableActionMySqlIT.java`  
启动器：`tools/conversation-intelligence-mysql.sh`

启动器创建随机命名数据库，加载 DDL 和正式迁移，执行后无论成功失败都 `DROP` 临时数据库，不连接或清理 `ai_pet` 业务数据。

已验证：

- 多条记忆中相关面试计划胜出，高重要度咖啡偏好不进入结果；
- 编辑后只读取“周六”，不再读取“周五”；
- 删除后原 memory ID 不再召回；
- 普通外出 Recall 返回 SUCCESS 前 DB 已为 HOME；
- 剧情外出 Recall 返回 REJECTED 且 DB 保持 OUTING；
- Unsupported Reminder 不改变 pet_state、pet_memory 或 care interaction。

运行：

```bash
./tools/conversation-intelligence-mysql.sh
```

## 12. 验证结果

| Gate | 结果 |
| --- | --- |
| `mvn -q test` | PASS |
| Conversation Eval（147） | PASS |
| 隔离 Real MySQL | PASS |
| `flutter analyze` | PASS，No issues found |
| `flutter test` | PASS，209 tests |

## 13. 当前边界

- V1 理解器仍是面向现有中文产品语料的低成本确定性分类，不宣称覆盖任意开放表达；新真实回归应脱敏后加入 dataset。
- 未引入 Vector DB、LangChain、Agent Framework、新 Provider 或系统 Reminder；这是本轮明确边界。
- Human-like 质量不使用虚假自动百分比；当前由 Need/Strategy 规则代理与少量代表性人工抽样评估。
- Rolling conversation summary 尚未增加；当前用最近 8 条消息和 `ConversationFocus` 控制预算，且不会把 summary 自动升级为长期 Memory。
