# P0-M6 D03: 小翎要走了

## 目标

D03 验证 D02 的结构化结果和 `npc_relation` 能真实影响后续剧情。剧情通过首页状态、主动消息、自由回复和共同日记呈现；不新增场景、模型、NPC、数据库表或字段。

## 触发与数据

仅在以下条件同时成立时创建 `D03_XIAOLING_DEPARTURE`：

- 当前宠物的 D02 `phase=COMPLETED`。
- D02 完成后的用户业务日已过去至少两天。
- 当前 `pet_state.current_status` 为 `HOME_IDLE` 或 `HOME_IDLE_AFTER_EVENT`。
- 没有 `PENDING`、`WAITING_USER_CHOICE` 或 `EXECUTING` 的主线事件。
- 当前 `chapter_cycle` 未创建 D03。
- `npc_relation` 存在 `XIAO_LING` 记录。

服务端以 `currentUserId + petNo` 找到宠物；业务日期来自 `AppClock + user.timezone`。事件实例继续使用 `pet_event_record` 的既有唯一键 `(pet_id,event_id,chapter_cycle)`，phase 写入 `structured_result_json`。

初始上下文只读取 D02 的最终 JSON、`npc_relation.relationship_level`、关系 JSON 中的当前状态/位置、D02 建议和宠物性格。任何自由 Provider 都不参与此过程。

## 状态机

| Phase | event status | pet state | 进入条件 | 副作用 |
| --- | --- | --- | --- | --- |
| `RECOVERY_OBSERVATION` | `EXECUTING` | `HOME_IDLE` | 满足 D03 触发 | 记录“小翎频繁望向树林”，写 `D03_OBSERVATION_READY` |
| `AWAITING_DEPARTURE_DECISION` | `WAITING_USER_CHOICE` | `HOME_IDLE` | 观察到期 | 写 `D03_ASK_USER` 和 pendingDecision |
| `DEPARTURE_ACTION` | `EXECUTING` | `OUTING` | 有效建议 | 保存建议、宠物决定、写 `D03_ACTION_STARTED` |
| `COMPLETED` | `COMPLETED` | `HOME_IDLE_AFTER_EVENT` | 行动到期 | 写最终 JSON、关系、记忆和 `D03_COMPLETED` |

所有推进入口保持相同锁顺序：先锁 `pet_state`，再锁当前 D03 `pet_event_record`，随后更新关系、记忆与主动消息。重复调度读取当前 phase，不重复执行副作用。

## 建议与决策

自由文本和快捷建议归一化为：

- `ACCOMPANY_TO_FOREST`：陪小翎回树林。
- `OFFER_NEARBY_HOME`：告诉小翎可留在小屋附近。
- `WAIT_MORE`：继续观察。
- `FOLLOW_YOUR_JUDGMENT`：宠物自行决定。

规则优先级为：硬约束、用户建议、D02 分支、当前关系值、宠物性格。规则不得随机，AI 不参与选择。

- 小翎当前状态不允许离开，或建议为 `WAIT_MORE`：`CONTINUE_RECOVERY`。
- `ACCOMPANY_TO_FOREST` 且可离开：`RETURN_TO_FOREST`。
- `OFFER_NEARBY_HOME` 仅在 D02 非 `OBSERVE_FROM_DISTANCE`、关系值达到门槛且状态允许离开时生成 `STAY_NEAR_LAKE_HOUSE`。
- `OFFER_NEARBY_HOME` 不满足硬约束时回退为 `RETURN_TO_FOREST` 或 `CONTINUE_RECOVERY`，必须在表达中说明宠物尊重小翎的节奏。
- `FOLLOW_YOUR_JUDGMENT` 按现有性格维度作稳定选择。

## 最终事实

最终 JSON 至少保存 `userAdvice`、`petDecision`、`xiaolingChoice`、`finalResult`、变更前后关系值、NPC 状态/位置和蓝色线索。

- `RETURN_TO_FOREST`：`RETURNED_TO_FOREST` / `FOREST_EDGE`，关系中等或较高；只允许“精神更好、短距离移动、陪走一段”。
- `STAY_NEAR_LAKE_HOUSE`：`STAYING_NEAR_HOME` / `LAKE_HOUSE_OUTSIDE`，关系最高；不表示进入小屋或成为被控制的家庭成员。
- `CONTINUE_RECOVERY`：`CONTINUING_RECOVERY` / 沿用 D02 位置，关系较低；是有效结局，不让 D03 长期挂起。

行动中可写一个未归因的线索：`PALE_BLUE_THREAD`，位置 `FOREST_EDGE`，来源 `UNKNOWN`。不能把它归因给小翎、蓝光魔法或未来角色。

## 事实问答与日记

`XiaolingDepartureFactReplyService` 必须在 Provider 前处理 D03 问题。回答只读取 D03 JSON、D02 JSON 和当前关系记录：不保证再次出现，不把回树林解释为不喜欢宠物，不称完全康复，也不解释蓝线来源。

共同日记标题建议为“`小翎的选择`”。模板只记录观察、用户建议、宠物行动、最终选择、关系和未知细线；禁止小翎内心独白、魔法解释、告别承诺和未发生内容。

## TEXT_FIRST

首页复用现有猫狗锚点、`displayState`、`proactiveMessage`、`pendingDecision`、输入框和共同日记：

- 观察：`它在湖边小屋附近观察小翎。`
- 等建议：`小翎开始频繁望向树林。`
- 行动：`它正在陪小翎做出自己的选择。`
- 完成：`已经回家` 并显示 D03 完成讲述。

不加载树林场景，不显示小翎、物品或细线模型。

## 验证设计

新增 S15 应覆盖三种结果、同 requestId 幂等、不同建议竞争、观察/行动/结算并发、关系增量一次、跨用户访问拒绝、日记幂等和 DevClock 清理。现有 S7-S14 必须回归。

## 非目标

不实现 D04、不新增 NPC、不新增数据库结构、不引入随机数、Provider 世界决策、Redis、MQ、向量库、模型或场景。
