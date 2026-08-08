# VirtualAIPet 架构说明

**当前阶段：** S12 / P0-M4C  
**更新日期：** 2026-07-12

## 1. 总体边界

VirtualAIPet 当前采用 Unity 客户端 + Java Spring Boot 服务端 + MySQL 的本地联调架构。

```text
Unity 客户端
→ REST API
→ Spring Boot 服务端
→ MySQL
```

AI 只负责表达增强。事件事实、宠物状态、记忆类型、召回时机、去重和额度控制都由服务端规则决定。

## 2. 服务端模块

| 模块 | 责任 |
| --- | --- |
| `PetController` | REST API 入口 |
| `PetService` | 领养、首页状态、聊天、事件、日记、主动召回编排 |
| `ChatMemoryExtractor` | 从用户聊天中抽取结构化候选记忆 |
| `PetMemoryService` | 记忆入库、去重、生命周期、到期召回查询 |
| `PetOutingDecisionService` | 根据性格、精力、心情和用户建议做外出自主决策 |
| `PetContentService` | AI/模板内容生成入口 |
| `DailyDiaryService` | 日记资格、事实快照、模板、幂等预留与终态化 |
| `HardFactReplyService` | Provider 前的身份、状态、时间、能力与显式记忆确定性回答 |
| `AppClock` | 统一时间来源，支持开发环境时间覆盖 |
| `DevClockController` | 仅开发环境启用的时间覆盖 API |

## 3. P0-M2B 记忆链路

```text
POST /api/pets/{petNo}/replies
→ 保存 USER 聊天消息
→ ChatMemoryExtractor 解析日期、主题、情绪、置信度
→ PetMemoryService 写入或更新 pet_memory
→ 返回普通宠物回复

GET /api/pets/{petNo}/state
→ 按用户时区计算业务日
→ 过期旧记忆
→ 查询到期 ACTIVE USER_UPCOMING_EVENT
→ 检查当天是否已召回
→ 写入 PET/PROACTIVE 聊天消息
→ 更新 last_recalled_at 和 recall_count
→ 返回 proactiveMessage 给 Unity 首页展示
```

## 4. 数据边界

P0-M2B 和 P0-M3A 都不新增数据库表，不引入 Flyway。

复用表：

- `pet_memory`：保存结构化记忆、生命周期、去重键、召回次数
- `pet_chat_message`：保存普通聊天与主动召回消息
- `pet_event_record`：保存外出提议、等待建议、执行中状态和宠物自主决定
- `pet_state`：保存 `HOME_IDLE`、`PREPARING_OUTING`、`OUTING` 当前状态

关键字段：

- `pet_memory.memory_type = USER_UPCOMING_EVENT`
- `pet_memory.memory_status = ACTIVE | CANDIDATE | SUPERSEDED | EXPIRED`
- `pet_memory.valid_from`
- `pet_memory.valid_until`
- `pet_memory.last_recalled_at`
- `pet_memory.recall_count`
- `pet_memory.dedup_key`
- `pet_chat_message.message_type = PROACTIVE`
- `pet_chat_message.request_id`
- `pet_memory.memory_type = PET_ADVICE`
- `pet_memory.related_event_record_id`
- `pet_event_record.status = WAITING_USER_CHOICE | EXECUTING | SKIPPED`
- `pet_event_record.pet_decision = CAREFUL_OBSERVE | DEEP_EXPLORE | STAY_HOME`
- `pet_state.current_status = HOME_IDLE | PREPARING_OUTING | OUTING`

## 4.1 P0-M3A 外出建议链路

```text
GET /api/pets/{petNo}/state
→ 当前状态为 HOME_IDLE
→ 当前章节周期内没有 D01_FOREST_BLUE_LIGHT
→ 创建 WAITING_USER_CHOICE 事件
→ pet_state 进入 PREPARING_OUTING
→ 返回 pendingDecision

POST /api/pets/{petNo}/replies
→ 保存 USER 聊天消息和 requestId
→ 如果存在待决策外出事件，抽取 PET_ADVICE
→ PET_ADVICE 绑定 eventRecordId
→ PetOutingDecisionService 规则决策
→ 事件进入 EXECUTING 或 SKIPPED
→ pet_state 进入 OUTING 或 HOME_IDLE
→ 返回模板回复
```

外出中聊天仍走 `/replies`，但模板会保护事实边界，不提前生成蓝光、小鸟、脚印、NPC 或物品结果。

## 5. 幂等与去重

- 同一用户事件使用稳定 `dedup_key`，例如 `USER_UPCOMING_EVENT:JOB_INTERVIEW`
- 新事实覆盖旧事实时，先将旧记忆标记为 `SUPERSEDED`，再插入新的 `ACTIVE` 记忆
- 主动召回使用稳定 `request_id = PROACTIVE:{memoryId}:{businessDate}`
- 首页重复加载不会在同一业务日创建多条主动召回消息
- 用户时区来自 `user.timezone`，缺省使用 `Asia/Shanghai`
- 外出事件使用稳定 `idempotency_key = {petNo}:{chapterCycle}:D01_FOREST_BLUE_LIGHT`
- `uk_pet_event_cycle` 保证同一宠物同一章节周期只有一个 D01 主线事件
- 并发首页冲突后使用 `FOR UPDATE` 当前读重新读取已创建事件
- 用户聊天可传 `requestId`，同一 `requestId` 只写一条 USER 消息
- `PET_ADVICE` 使用 `PET_ADVICE:D01_FOREST_BLUE_LIGHT:{eventRecordId}` 去重，同事件只保留一条 ACTIVE 建议

## 6. Unity 客户端展示

首页状态接口返回：

```json
{
  "proactiveMessage": {
    "messageId": 1,
    "type": "MEMORY_RECALL",
    "content": "你今天是不是要去面试？昨天你说有点紧张，回来以后告诉我结果吧。",
    "relatedMemoryId": 1,
    "createdAt": "2026-07-12T08:10:00"
  }
}
```

Unity 首页优先展示 `proactiveMessage.content`，同时保留输入框、今日事件、日记和刷新入口。

P0-M3A 首页状态接口还可返回：

```json
{
  "pendingDecision": {
    "eventRecordId": 1,
    "eventId": "D01_FOREST_BLUE_LIGHT",
    "type": "OUTING_PROPOSAL",
    "content": "我想去树林附近看看，你觉得呢？",
    "deadlineAt": "2026-07-11T10:30:00",
    "quickReplies": [
      {"code": "EXPLORE_CAREFULLY", "text": "可以去，但要小心"},
      {"code": "DO_NOT_GO_TOO_FAR", "text": "别走太远"},
      {"code": "STAY_HOME", "text": "今天先别去了"}
    ]
  }
}
```

Unity 只展示和提交建议，不直接修改 `pet_state` 或决定事件结果。

## 7. 开发测试时间

本地和自动化测试可以通过开发时间覆盖验证跨日逻辑：

```text
POST   /api/dev/clock
DELETE /api/dev/clock
```

该接口仅在 `local`、`dev`、`test` profile 且 `virtual-pet.dev-clock.enabled=true` 时启用，生产环境不会创建 Controller Bean。

## 8. P0-M3B：外出完成与事实受限追问

```text
GET state / POST replies
→ AppClock 判断 OUTING 是否到期
→ OutingCompletionService 锁定 pet_state 与 EXECUTING D01
→ 写入 structured_result_json 和 COMPLETED
→ 执行库存、记忆、建议过期、副作用
→ pet_state = HOME_IDLE_AFTER_EVENT
→ 以 EVENT_RETURN:{eventRecordId} 写入一条 PROACTIVE 回家消息
→ StateView 优先返回 EVENT_RETURN
```

结算事务不调用外部 AI。`WorldFactReplyService` 只加载最近已完成 D01 的 `structured_result_json`，构造 `WorldFactContext`：`knownLocations`、`knownNpcs`、`ownedItems`、`completedFacts`、`unresolvedClues`。事件后地点、发现、物品、建议、狐狸和受伤问题均由模板回答；未知 NPC、地点和物品不会交给自由生成。

并发安全依赖 `SELECT ... FOR UPDATE` 的当前读：状态锁串行化结算，事件状态限制为 `EXECUTING -> COMPLETED`，库存按 `source_event_record_id` 幂等，记忆使用确定性 dedup key，回家消息使用稳定 request id。

## 9. P0-M4A：用户重要事件结果回访

```text
POST /replies
→ 保存 USER 消息和 requestId
→ 锁定当前 ACTIVE + UPCOMING 的 USER_UPCOMING_EVENT
→ UserEventFeedbackExtractor 识别明确结果
→ 更新原记忆的 eventStatus，并使其 EXPIRED
→ 使用稳定 dedup key 写入 SHARED_IMPORTANT_EVENT
→ 返回模板回应
```

`memory_status` 表示记忆生命周期，`structured_content.eventStatus` 表示用户现实事件状态，二者独立。当前支持 `UPCOMING`、`COMPLETED`、`CANCELLED` 与 `POSTPONED`。延期仅更新原 upcoming 的日期和召回窗口，不创建已完成共享事件。

`SHARED_IMPORTANT_EVENT` 的结果记忆包含 `eventType`、`eventDate`、`outcome`、`confirmedSuccess`、`summary`、`emotion` 与 `sourceMessageId`。后续“还记得我的面试吗”优先读取该记忆，避免自由 AI 把“感觉不错”扩写为成功。

`HOME_IDLE_AFTER_EVENT` 只保留首次回家展示：同一业务时刻的并发首页仍可读到 `EVENT_RETURN`；之后的交互由服务端收口为 `HOME_IDLE`，不再重复返回回家提示。

## 10. P0-M4B：真实 Provider 但不拥有世界事实

`PetContentGenerator` 是现有 Provider 抽象：`TemplatePetContentGenerator` 用于稳定降级，`OpenAiPetContentGenerator` 使用 OpenAI-compatible `/chat/completions` 协议。`VIRTUAL_PET_AI_MODE=template` 永不出网；`provider` 且配置完整时才调用外部模型。

聊天先进入确定性服务，再由 `ChatRoute` 决定是否可走 `GENERAL_COMPANION_CHAT`。世界事实、用户事件、外出建议和记忆查询不会交给自由模型。Provider 输出为 JSON，解析、枚举、安全关键词和基础事实检查失败时返回模板；`pet_chat_message` 仍是单条回复的唯一落库位置。

## 11. P0-M4C：共同生活日记

```text
GET /diaries 或 GET /diaries/{date}
→ AppClock 按 user.timezone 计算业务日期
→ 21:00 后当天可生成；次日最多回填 3 天
→ 事务一：按 pet_id + biz_date 预留 PENDING，写入安全模板和内部事实快照
→ 事务外：PetContentGenerator 仅接收宠物摘要与事实快照
→ 校验后写 SUCCESS 或 FALLBACK，并按幂等口径记录 token/analytics
```

`pet_diary.related_event_ids` 保存内部 JSON：`factSnapshot`、事件/记忆/消息来源引用和生成元数据；该字段不返回 Unity。第二个并发请求只读取同一篇安全模板或终态，不能重复调用 Provider。模板模式 token 与费用均为 0，不增加 `chat_message_count`。

## 12. P0-M4D：聊天事实与隔离

`PetService` 在自由聊天前将硬事实候选交给 `GeneralAiReplyWorkflow` 内的 `HardFactReplyService`。USER/PET 消息仍使用同一 `requestId` 幂等保存路径，但身份、状态、时间、能力和记忆指令不会调用 Provider。所有 Provider 上下文、最近消息与记忆均由当前 `pet_id` 查询构成，服务 Bean 不保存当前用户、宠物或可变会话对象。

## 13. 最小认证与宠物归属

设备登录使用 HMAC-SHA256 Bearer Token，payload 只含服务端签发的 `uid` 与过期时间；签名密钥只从 `VIRTUAL_PET_AUTH_SECRET` 环境变量读取。`AuthInterceptor` 拦截 `/api/pets/**` 与开发日记接口，`OwnedPetResolver` 以 `user_id + pet_no + status` 验证归属。无 Token、伪造或过期 Token 返回 401；访问非本人宠物返回 403，且不会进入消息、记忆、事件、库存或日记写入流程。

## 14. TEXT_FIRST 表现层

`VIRTUAL_PET_PRESENTATION_MODE` 默认 `TEXT_FIRST`。`pet_state`、`current_location` 和结构化事件仍决定事实，但 `StateView.displayState` 将其转换成标题、自然语言描述与预计返回提示。Unity 固定展示当前猫狗模型，不因 location 加载场景；提议、行动、回家结果和追问全部在聊天链路中呈现。

## 15. P0-M5 D02 小翎两次行动

`XiaolingStoryService` 复用 `pet_event_record` 的 `status` 与 `structured_result_json.phase` 管理 `DISCOVERY_OUTING -> AWAITING_HELP_DECISION -> HELP_ACTION -> COMPLETED`。D02 创建、第一次外出状态和 departure 主动消息同事务写入；两次到期推进都锁定 `pet_state` 和事件记录。最终结算写入结构化事实、`npc_relation(XIAO_LING)`、`PET_EXPERIENCE`、`NPC_RELATION` 记忆、建议过期和唯一的 `D02_FINAL_RETURN:{eventRecordId}`。

小翎问答在 Provider 前由确定性服务处理，未发现、发现等待、帮助中和三个完成分支都只读取当前 D02 JSON 与关系记录。共同日记只消费完成分支事实；Unity 只复用首页 `displayState`、主动消息、快捷建议、输入框与日记。
