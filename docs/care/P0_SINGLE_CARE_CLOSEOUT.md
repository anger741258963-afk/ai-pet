# P0 单人 Care 最终规则

## 可用性

- 服务端 `CareAvailabilityResolver` 与 `PetCareService` 是唯一权威。
- 普通在家状态按真实 need、behavior、sleep/tired 和冷却返回 `careAvailable`、`availableActions`、`recommendedActions`。
- 外出或明确锁定可以禁用；Event Waiting、未读事件、OPEN_TOPIC、Proactive Message 和 Relationship Insight 不构成锁定。
- Flutter 始终保留四个首页入口，只按服务端 action 列表决定 enabled，不强制打开。

## 动作与反馈

- FEED、PLAY、KEEP_COMPANY、TOUCH_HEAD、TOUCH_CHEEK 复用现有事务、幂等、冷却、重复衰减和每日关系收益上限。
- Touch 复用 `pet_touch_interaction/pet_touch_preference`，不复制证据。
- 反应文案来自服务端确定性规则；不展示数值、内部重复阶段或 `+1`。
- Care 操作不能推进或完成待回应事件。

## 验收状态

`LAKE_HOUSE + RESTING + AWAITING_ADVICE` 下 Care 区仍存在，TOUCH/KEEP_COMPANY 在现有规则允许时可执行；场景继续显示正在休息，事件等待保持不变。自动化、真实 MySQL 和模拟器结果见 [../P0_RELEASE_CLOSEOUT.md](../P0_RELEASE_CLOSEOUT.md)。
