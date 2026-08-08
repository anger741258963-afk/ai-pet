# S7 AI 表达接入

## 实现目标

AI 只改善表达，不参与事实决策。事件分支、地点、道具、状态、记忆事实和宠物决定仍由规则服务确定。

本阶段按新的产品定义调整为：一只有自己生活的陪伴型 AI 宠物。陪伴聊天负责建立即时关系，自主生活负责制造长期回访，记忆系统负责把两者连接起来。

## 接入范围

- 事件回顾与宠物说话
- 每日日记
- 首页直接陪伴聊天
- 最近 10 条聊天历史
- 每日最多 30 条测试期聊天回应
- 聊天候选记忆抽取
- 第 7 天成长描述

## 配置

```env
OPENAI_API_KEY=
OPENAI_BASE_URL=https://api.openai.com
OPENAI_MODEL=gpt-5.4-nano
OPENAI_TIMEOUT_SECONDS=12
OPENAI_INPUT_USD_PER_MILLION=0.20
OPENAI_OUTPUT_USD_PER_MILLION=1.25
```

未配置 `OPENAI_API_KEY` 时服务正常启动，所有内容自动使用模板。

## 数据边界

发送给模型的内容仅包括：

- 宠物名字和物种
- 性格与心情摘要
- 服务端判定的生活状态
- 当前事件事实
- 用户建议和宠物决定
- 最多 6 条相关记忆
- 最近 6 到 10 条聊天上下文
- 输出长度限制

模型输出只写入：

- `pet_event_record.ai_content_json`
- `pet_event_record.ai_generation_status`
- `pet_diary.content`
- `pet_diary.content_source`
- `pet_diary.generation_status`

模型输出不会更新宠物状态、地点、库存、事件分支或结构化记忆。

聊天记忆由服务端规则抽取，不让模型直接决定是否入库。P0 会识别：

- 工作和学习事实
- 重要日期与近期任务
- 用户近期情绪
- 喜好与厌恶
- 对宠物的建议
- 与宠物的承诺或关系表达

## 输出格式

Responses API 使用严格 JSON Schema：

```json
{
  "summary": "",
  "petSpeech": "",
  "diaryDraft": "",
  "emotion": "",
  "suggestedAction": ""
}
```

## 降级条件

以下任一情况立即使用事件模板：

- API Key 未配置
- 网络或请求超时
- OpenAI 返回非成功状态
- 拒绝或无 `output_text`
- JSON 解析失败
- 字段缺失或超过长度
- 动作、情绪不在白名单
- 命中安全短语

降级不回滚事件事实，不重新发起扣费请求。

## 成本记录

每次事件生成和聊天回应都会向 `analytics_event` 写入：

- 生成状态
- 模型
- 输入 token
- 输出 token
- 总 token
- 估算成本（微美元）

同时 `ai_usage_daily` 汇总每日聊天次数、事件生成次数、token 和成本，用于测试期额度控制。

接口：

```text
GET  /api/ai/status
POST /api/pets/{petNo}/replies
GET  /api/pets/{petNo}/chat/history
GET  /api/pets/{petNo}/ai-usage
```

## S7.2 P0-M2B：重要事件记忆与次日主动召回

本阶段完成第一个可感知的记忆闭环：

```text
用户说出明确的明日重要事件
→ 保存为 USER_UPCOMING_EVENT
→ 当天不主动提醒
→ 次日首次进入首页主动提起
→ 主动消息进入聊天历史
→ 同一业务日不重复提起
```

当前规则优先识别：

- 面试：`subject = JOB_INTERVIEW`
- 考试：`subject = EXAM`
- 答辩：`subject = DEFENSE`
- 日期表达：明天、后天、下周几、`yyyy年M月d日`
- 情绪表达：紧张、担心、开心等作为 `emotion`

不确定表达，例如“可能”“也许”“大概”，只保存为 `CANDIDATE`，不触发次日主动召回。

召回规则：

- 只召回 `ACTIVE` 且已进入 `valid_from` 的 `USER_UPCOMING_EVENT`
- 使用用户时区计算业务日
- 当天创建的未来事件不会立即召回
- 同一记忆同一业务日只召回一次
- 召回后更新 `last_recalled_at` 和 `recall_count`
- 主动消息以 `message_type = PROACTIVE` 写入 `pet_chat_message`

模板兜底：

```text
你今天是不是要去面试？昨天你说有点紧张，回来以后告诉我结果吧。
```

前端首页会优先展示 `state.proactiveMessage.content`，并显示“它想起了你昨天说的事”的提示。

## 数据表

S7.1 新增并在服务端启动时自动补齐：

- `pet_chat_session`
- `pet_chat_message`
- `ai_usage_daily`

S7.2 不新增数据库表，复用：

- `pet_memory`
- `pet_chat_message`

完整 DDL 见 [ddl.sql](/Users/wangqiang/Documents/projects/VirtualAIPet/docs/ddl.sql)。

## S8 P0-M3A：AI 不参与外出决策

外出提议、建议抽取、宠物自主决策和状态推进全部由服务端规则完成。

AI 不参与：

- 是否创建 `D01_FOREST_BLUE_LIGHT`
- `PET_ADVICE` 是否入库
- 宠物最终选择 `CAREFUL_OBSERVE`、`DEEP_EXPLORE` 或 `STAY_HOME`
- `pet_event_record.status`
- `pet_state.current_status`
- 外出期间是否发现新事实

外出期间聊天使用短模板保护事实边界：

```text
我还在看，等我回去再告诉你。
```

在外出结束和结果落库之前，回复不得提前提到蓝光、小鸟、脚印、NPC、物品或事件结果。

## S9 P0-M3B：完成后 AI 仍不能决定事实

外出到期后，`OutingCompletionService` 先保存 `pet_event_record.structured_result_json`，再写入状态、副作用和模板回家消息。D01 的回家讲述优先使用 `EVENT_RETURN` 模板，故即使 AI 不可用也能完成事件。

事件后追问通过 `WorldFactContext` 回答，允许的地点、发现、物品和线索均来自已完成 D01 的结构化结果与库存。狐狸、未落库 NPC、未知地点、未获得物品和受伤不会进入 AI 自由回复；当前实现使用明确否认模板。

## S10 P0-M4A：用户结果同样受事实保护

用户重要事件结果先经过 `UserEventFeedbackExtractor` 的规则分类，再写入记忆。模板回应不调用 AI：

- `COMPLETED_POSITIVE` 只表示过程感觉不错，`confirmedSuccess=false`
- `SUCCEEDED` 仅接受 offer 或明确通过，`confirmedSuccess=true`
- `FAILED`、`CANCELLED`、`PENDING_RESULT` 保持各自事实边界
- `POSTPONED` 仅在能可靠解析新日期时更新 upcoming 记忆

后续召回只读取 `SHARED_IMPORTANT_EVENT`，因此模型不可把未确认结果补写成成功。

## S11 P0-M4B：DeepSeek Provider 接入

本地默认 `VIRTUAL_PET_AI_MODE=template`。显式设置 `provider` 并配置 API Key、base URL、模型、超时、输出上限、温度与成本费率后，普通陪伴聊天会通过 OpenAI-compatible Chat Completions 调用真实模型。密钥只从环境变量读取，状态接口不返回密钥。

模型仅输出既有 `PetGeneratedContent` JSON。规则路由优先处理世界事实、用户事件、外出建议和记忆查询；自由模型失败、结构不合法或命中安全/事实关键词时使用模板。成功调用的 token 与估算成本写入聊天消息、分析事件和 `ai_usage_daily`。

## S12 P0-M4C：日记表达受事实快照约束

日记 Provider 复用 `PetContentGenerator`，但请求只携带宠物名称、物种、业务日期、允许事实编码、用户事件类型和结构化快照，不携带完整聊天历史。`summary` 映射日记标题，`diaryDraft` 映射正文；正文必须在 80-220 个中文字符内。

生成前先保存安全模板。Provider 输出会校验：狐狸/受伤/生病/未知 NPC、谨慎分支羽毛或树林深处、未确认的通过或 offer、情绪绑架和医疗承诺。任一冲突都保留模板 `FALLBACK`，不会修改世界事实。

日记成功调用只累加 `ai_usage_daily.diary_generation_count` 与 token/费用，不增加 `chat_message_count`；模板调用为 0 token、0 费用。分析事件为 `DIARY_GENERATION_SUCCESS` 或 `DIARY_GENERATION_FALLBACK`。

## S13 P0-M4D：普通聊天不拥有事实决定权

`HardFactReplyService` 在 Provider 前处理宠物姓名与物种、用户资料未知、当前状态、AppClock 时间、能力边界和记忆指令。硬事实回复正常保存到当前宠物聊天历史，但不调用 Provider。普通 Provider 提示包含不可变 `petIdentity`，若输出“我叫”且不等于数据库 `pet.name`，回复降级为模板。

自动记忆继续复用 `pet_memory`：偏好、职业/项目、周期习惯和短期状态；敏感认证信息不保存。`记住`、`忘掉`、`你记得我什么` 都限定当前 `pet_id` 的有效 ACTIVE 记忆。
