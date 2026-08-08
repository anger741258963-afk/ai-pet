# 当前聊天规则

本文仅根据当前 Java 聊天主链路代码整理；不代表产品规划。

## 1. 聊天主流程

1. **鉴权与归属** — `PetController.reply` / `OwnedPetResolver.require`；非主人直接拒绝。
2. **请求并发防护** — `ChatAbuseGuard.acquire`；不能取得 lease 时直接返回。
3. **长度与输入安全** — `PetService.reply` 先由 `ChatQuotaService.validateMessage` 检查套餐字数，再由 `ChatSafetyService.reviewInput` 归一、审核；安全不允许时直接返回安全结果，不进入聊天写入或 Provider。
4. **状态推进与入口分流** — `PetService.reply` 推进过期外出状态；有副作用或 Unsupported 请求先进入 `ReliableActionService`，事件建议继续走 Story Router，硬事实候选或普通伴聊进入 `GeneralAiReplyWorkflow`。
5. **General 入口幂等** — `GeneralAiReplyWorkflow.prepare` 先按 `requestId` 查已有用户/宠物回复；命中直接返回。
6. **先写用户消息，再处理规则** — 保存用户 `pet_chat_message`；Action 路径完成额度预占、Capability 校验、真实执行与回读后才保存完成态回复。非 Action 路径继续处理 OPEN_TOPIC、资料、硬事实和故事事实。
7. **确定性或 Provider** — `PetReplyOrchestrator` 对确定性 intent 直接生成规则回复；其余且 Provider 可用时才调用 `PetContentService`。
8. **完成或失败** — `finalizeReply` 写回预留的宠物消息、消耗额度并记录用量；异常时 `failReservation` 释放额度并删除本次预留消息。

## 2. 路由优先级

`PetService` 在输入安全之后先判断“待处理事件建议”；非事件建议时，硬事实候选优先进入 `GeneralAiReplyWorkflow`。在该 workflow 内，优先级为：幂等 → 用户消息写入 → OPEN_TOPIC → 共同回忆命令 → 额度预占 → 性别资料规则 → 硬事实 → 故事事实 → intent 检测/记忆提取 → 确定性或 Provider。

`ChatIntentDetector` 的关键词优先级依次为：性别、关系、情绪支持、出发/返回时间、事件建议、偏好、当前位置/情绪/行为、当前事件/经历、触摸偏好、提醒、记忆命令、普通伴聊。

## 3. 确定性规则表

| 优先级 | 规则 | 典型输入 | 前置条件 | 实际处理 | 写入数据 | 是否调用模型 |
| --: | -- | ---- | ---- | ---- | ---- | -----: |
| 1 | 安全拒绝 | 违规、危机、超长 | 输入审核不允许 | 返回安全结果 | `safety_audit`（需要审计时） | 否 |
| 2 | 额度用尽/处理中 | 达日限额、同 requestId 预占中 | `chat_usage_record` 状态 | 返回 429/409 | 无新增有效聊天 | 否 |
| 3 | 位置、行为、情绪、身份、能力、时间 | “你在哪”“在干嘛”“你叫什么” | `HardFactReplyService` 命中 | 读取宠物/状态/记忆并生成事实回复 | 用户/宠物聊天消息、额度与用量 | 否 |
| 4 | 事件状态/最近经历 | “最近发生什么”“共同回忆” | 事件或日记事实存在 | 事实/故事服务给出已确认内容 | 聊天消息；部分旧事件分支可更新事件状态 | 否 |
| 5 | 事件建议 | “别走太远”“你决定” | `storyRouter.isPendingAdvice` 为真 | 事件路由执行建议 | `pet_event_record`、`pet_state`，可写 `pet_memory` | 否/事件规则 |
| 6 | 明确保存记忆 | “请记住，…” | 硬事实记忆命令格式 | `HardFactReplyService` 保存/确认记忆 | `pet_memory` | 否 |
| 7 | 忘记/拒绝/列出记忆 | “忘掉”“别记”“你记得我什么” | 对应记忆存在或可检索 | 更新、拒绝或列出记忆 | `pet_memory` 状态/内容（视命令） | 否 |
| 8 | “把这件事记下来” | “写下来”“把这件事记下来” | 15 分钟内有前一条用户消息 | `SharedMemoryService` 写 COMPANION；无上下文则追问 | `shared_memory` | 否 |
| 9 | OPEN_TOPIC | 用户对待跟进事项反馈 | 有 ACTIVE `OPEN_TOPIC` | 更新/完成/延后该主题，必要时插入主动宠物消息 | `pet_memory`，可能 `pet_chat_message` | 否 |
| 10 | 宠物性别 | “你是弟弟”“确认性别” | 性别候选状态 | 创建、确认或取消候选 | `pet_profile_change_candidate`、`pet.gender` | 否 |
| 11 | 宠物改名 | HTTP `renamePet` 接口 | 名称合法且变化 | 更新宠物名并写改名记忆 | `pet`、`pet_memory` | 否 |
| 12 | 提醒/闹钟 | “提醒我”“喊我起床” | Capability 命中 | 返回 UNSUPPORTED 和最近可行替代，不声称设置 | 无业务副作用 | 否 |
| 13 | 关系/情绪支持/普通伴聊 | “你爱我吗”“我很难过”、普通对话 | 未被上述确定性规则截获 | 构造上下文后交给 Provider | 聊天消息；可提取 `pet_memory` | 是 |
| 14 | Provider 失败 | Provider 不可用、空回复、相关性不通过 | Provider 调用后失败 | 失败预约清理并返回可重试错误 | 释放 `chat_usage_record`；失败 analytics/日志 | 否（失败后） |
| — | 记忆修改、遗忘 | “不是周五，是周六”“忘掉面试”或专用 API | 当前宠物有匹配 ACTIVE 记忆 | `ReliableActionService` / `RelationshipCoreService` 更新 | `pet_memory` | 否 |
| — | 聊天改名 | “把你改名叫团子” | 名称 1–16 字符 | 先更新 `pet.name` 并回读，再回复成功 | `pet`、`pet_memory` | 否 |

## 4. Provider 调用规则

Provider 只在 `PetReplyOrchestrator` 收到非确定性 intent 且 `PetContentService.available()` 时调用。普通伴聊、关系亲密/安抚和部分情绪支持可进入该路径。

调用前上下文按 IDENTITY、CURRENT_REALITY、USER_NEED、RESPONSE_STRATEGY、RELEVANT_MEMORIES、RECENT_CONVERSATION、ACTION_RESULT、AVAILABLE_FACTS、CONSTRAINTS 分区。最近消息最多 8 条，相关结构化记忆最多 4 条，并经过资格、相关性、时效和重复惩罚筛选。

位置、行为、情绪、时间、事件事实、事件建议、记忆命令、提醒、性别、触摸偏好等确定性 intent 不调用模型。Provider 结果会做相关性/身份/未知时间检查及安全处理，再写宠物回复；Provider 不能直接修改事件、记忆、资料或提醒，写入由规则服务在调用前或事件分支中完成。失败返回 `CHAT_PROVIDER_UNAVAILABLE` 并释放本次额度预占。

## 5. 数据写入规则

| 触发行为 | 写入表 | 写入内容 | 幂等键或去重方式 |
| ---- | --- | ---- | -------- |
| 正常 General 聊天 | `pet_chat_message`、`pet_chat_session` | 用户消息、预留/最终宠物回复、元数据、token | 用户 `request_id`；宠物回复 `AI_REPLY:{userMessageId}` |
| 聊天额度 | `chat_usage_record`、`ai_usage_daily` | RESERVED/CONSUMED/RELEASED、每日计数 | `(pet_id, request_id)` |
| 提取用户事实/计划/习惯 | `pet_memory` | 类型、subject、JSON、来源消息、状态 | `dedup_key` |
| 明确共同回忆 | `shared_memory` | `COMPANION`、`CHAT_MESSAGE`、前一条用户消息内容 | `CHAT_MESSAGE:{sourceId}:COMPANION` |
| 已完成事件/事件建议 | `pet_event_record`、`pet_state`、`pet_memory` | 决策、状态、结果、相关记忆 | 事件记录/建议规则自身键 |
| OPEN_TOPIC | `pet_memory`，可选 `pet_chat_message` | 主题状态、跟进次数/时间，可能主动消息 | 主题 memory 的 `dedup_key` |
| 性别资料 | `pet_profile_change_candidate`、`pet` | 性别候选、确认状态、gender | 候选键 `GENDER:{sourceMessageId}` |
| 改名 | `pet`、`pet_memory` | 新名字、改名前后历史 | `PET_RENAMED:{petId}:{old}:{new}` |
| 关系记忆操作 | `pet_memory` | confirm/update/forget/important | memory id + version（修改时） |
| 分析与 Provider 观测 | `analytics_event`、`provider_call_log` | 聊天/记忆事件、Provider 调用状态、用量 | analytics deterministic id；provider request id |

## 6. 关键词与状态依赖

- **事实问答**：位置、行为、心情、名字/物种、日期时间、能力边界、当前/最近事件、共同回忆、触摸偏好等中文同义短语。
- **事件建议**：如“可以去”“别去”“别走太远”“早点回来”“你决定”；必须同时有 pending advice 状态才执行事件动作。
- **性别**：提议“弟弟/妹妹”，确认仅“确认设置/确认性别/就这样设置”；依赖 `pet_profile_change_candidate.status=PENDING`。
- **共同回忆**：“记下来/写下来/记住今天/别忘了这件事”等；依赖前一条 15 分钟内用户消息，非空且不是另一条记忆命令。
- **提醒**：“提醒我/叫我起床/设闹钟/定时叫醒”；当前只做能力边界回复。
- **OPEN_TOPIC**：依赖 ACTIVE 的 `pet_memory.memory_type=OPEN_TOPIC` 及其 JSON 中的时间/状态。
- **候选记忆**：`memory_status=CANDIDATE` 只在关系记忆专用接口中确认；ACTIVE 才作为可用长期记忆。

## 7. 可能重叠的规则

- “记住/记下来”可同时被 `ChatIntentDetector` 的 MEMORY_COMMAND、`HardFactReplyService` 的明确保存格式和 `SharedMemoryService` 的共同回忆请求识别；workflow 中共同回忆请求先于硬事实和通用 intent。
- “回家/早点回来”可同时是位置/返回时间问题或事件建议；`PetService` 仅在 pending advice 时将 EVENT_ADVICE 作为事件执行。
- “明天”可进入提醒、未来计划提取、日期事实或普通对话；提醒关键词优先于一般记忆命令，但不创建可执行提醒。
- 性别确认词在有候选时可完成资料设置；“把这件事记下来”已不再属于性别确认词。
- 关系问题含“喜欢”可被偏好提取和关系 intent 同时涉及；intent 检测先识别关系安抚/亲密。

## 8. 尚未实现的聊天能力

- 可执行的定时提醒、系统外定时叫醒：`NOT_IMPLEMENTED`。
- 自由聊天文本标记“重要”关系记忆：`NOT_IMPLEMENTED`（继续使用关系记忆专用接口）。
