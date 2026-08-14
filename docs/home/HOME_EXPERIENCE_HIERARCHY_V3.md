# Home Experience Hierarchy V3

## 最终首页职责

首页只保留三层核心交互：

1. 宠物场景：真实地点、Behavior、心情、宠物气泡；
2. 固定 Care：喂食、摸摸、陪玩、陪它休息；
3. 快捷问题与聊天入口。

事件详情、历史结果、共同回忆和设置继续由二级页面承接。首页不新增 Event Card、成长、纪念、收藏或其他 Section。

## Behavior 与 Event Waiting

场景状态只读取真实 location/behavior。验收状态：

```text
Location = LAKE_HOUSE
Behavior = RESTING
Story = AWAITING_ADVICE
```

必须显示“湖边小屋 · 正在休息”。“有件事等你回应”只通过宠物气泡、Chat badge 和 Event Quick Question 表达，不能替换 Behavior。

## Care

- 四个 Care 入口持续存在；是否可用只服从服务端 `careAvailable` 与 `availableActions`，推荐态只服从 `recommendedActions`。
- Event Waiting、Event Completed Unread、OPEN_TOPIC、Proactive Message 和 Relationship Insight 不能单独禁用 Care。
- 外出、睡眠、疲惫或明确 Event Lock 继续按真实服务端规则限制。
- Flutter 不强制 enable，不根据 story 状态自行覆盖 Care。

## Quick Question

- 待决事件最多展示受控问题，并携带精确 `eventRecordId` 与稳定 `semanticKey` 进入 Chat。
- 点击后进入 Chat 并预填；发送成功后服务端持久化消费事实。
- 手动输入等价问题使用相同 semanticKey；首页和聊天统一过滤。
- 页面返回、前台恢复与刷新必须重新获取最新状态，不能恢复已消费问题。
- Event Fact Question 不推进事件；Advice 仍按 Story matcher 推进。

## 最终验收

- [等待事件、真实休息状态与 Care](../qa/evidence/P0_CARE_EVENT_DECOUPLING/real_home_waiting_safety.png)
- [Safety 事实回答](../qa/evidence/P0_CARE_EVENT_DECOUPLING/real_chat_safety_fact.png)
- [Safety 消费后返回首页](../qa/evidence/P0_CARE_EVENT_DECOUPLING/real_home_safety_consumed.png)

以上截图来自真实 MySQL + API + iPhone 16 Pro Simulator。自动化覆盖 Care/Event 解耦、Behavior 展示、badge/气泡、跨页面语义去重、事实不推进和 Advice 仍推进；总结果见 [../P0_RELEASE_CLOSEOUT.md](../P0_RELEASE_CLOSEOUT.md)。
