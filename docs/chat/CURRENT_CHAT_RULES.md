# 当前聊天规则

本文描述当前 Java/Flutter 主链，作为聊天最终语义基线。

## 主流程

```text
鉴权与宠物归属
→ 并发、长度、额度与输入安全
→ requestId 幂等
→ 可靠业务动作
→ Event Fact Question
→ Event Advice
→ OPEN_TOPIC / 记忆命令 / 硬事实
→ 普通陪伴与受控 Provider 表达
→ 输出安全、落库、额度提交
```

确定性事实和业务动作先于 Provider。Provider 不修改事件、宠物状态、关系、偏好、资料或记忆。

## Event Fact 与 Advice

### Event Fact Question

Safety、Reason、Departure Time 以及其他事件事实追问只读取 `pet_event_record`、绑定 definition version、`structured_result_json` 和已确认线索。规则：

- 即使事件处于 `AWAITING_ADVICE`，事实问题也不能被 pending-advice 路由劫持；
- 已确认事实使用确定性自然文案；未知事实明确“不确定/尚未确认”；
- 不写用户建议，不改变事件阶段、位置、行为或结算结果；
- 不交给模型补齐未知事实。

### Event Advice

“别过去”“小心靠近看看”“你自己决定”等命令/建议，只有在当前活动事件确实等待建议且 Story matcher 接受时才推进。事件规则决定接受结果与副作用，模型最多润色已决定的回复。

## Quick Question 消费

当前稳定 key：

- `EVENT_SAFETY`
- `EVENT_REASON`
- `EVENT_DEPARTURE_TIME`

点击快捷问题或手动发送等价问题并成功处理后，服务端在用户聊天消息 metadata 写入 `eventRecordId + semanticKey`。状态接口按当前 `pet + eventRecordId` 返回已消费 key；首页和聊天都过滤同一 key。不得只比较完整字符串，也不得只在 Flutter 临时移除。

## 硬事实与记忆

- 身份、位置、行为、情绪、时间、能力、当前/最近事件、记忆命令和 revealed 偏好由规则回答。
- 明确记住、修改、忘记与关系记忆操作由服务端服务执行并持久化。
- OPEN_TOPIC 只处理当前 ACTIVE 主题，状态与时间窗来自数据库。
- Provider 上下文只包含当前宠物可用的受控事实和最近消息；候选/过期/其他宠物数据不可进入。

## 安全、额度与失败

- 被安全规则拒绝的输入不进入 Provider 或业务副作用；危机支持不因额度不足而消失。
- 用户消息与宠物回复使用 requestId 和预留/提交状态保证重放幂等；无有效回复时释放额度。
- 明确的 `template` 模式使用受规则约束的自然兜底，保证本地默认环境可聊天；配置为 `provider` 却不可用时返回明确错误，不伪造 Provider 成功。
- Provider 超时、截断、空响应或输出审核失败返回明确错误；瞬时发送限流保留原消息供稍后重试，每日额度耗尽仍不可重试。
- Flutter 的失败重试复用原 requestId，不插入第二条用户消息。

## Insight 与导航

Insight 使用服务端结构化 `insightType/sourceType/sourceId/navigationTarget`。普通 `PROACTIVE` 不等于 Story Event；只有真实 `STORY_EVENT` 使用 Event Card。事件 Quick Question 进入 Chat 时携带精确 `eventRecordId` 和 draft，聊天页/首页恢复后重新拉取服务端状态。

## 明确未实现

- 可执行的系统闹钟或系统外提醒；
- Provider 自主创建记忆、偏好、关系阶段或事件事实；
- 通过自由文本绕过专用授权/归属规则。
