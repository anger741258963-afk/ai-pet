# P0 照顾闭环：外出状态展示

## 数据来源

- `care-state` 读取 `pet_state.current_status`、`current_action` 和已持久化的 `state_expected_end_at`。
- `state_expected_end_at` 由既有外出/事件状态推进流程写入；读取 `care-state` 不会重新计算、延长或随机生成外出时间。
- 时间以宠物所属用户的时区通过 `AppClock` 读取，并以带偏移量的 `expectedReturnAt` 返回给客户端。

## 返回时间优先级

1. 外出状态有尚未过期的 `state_expected_end_at`：返回 `ESTIMATED` 和该时间。
2. 外出状态没有该时间，或该时间已过：返回 `UNKNOWN`，时间为 `null`。
3. `PREPARING_OUTING` 是事件锁定而不是已经外出：返回 `EVENT_LOCKED`、`NOT_APPLICABLE`，不伪造返回时间。

当前表中没有独立的确认返家时间字段，因此本轮不会输出 `CONFIRMED`；后续若真实状态新增该字段，可在同一解析器中置于 `state_expected_end_at` 前。

## care-state DTO

除现有字段外，接口增加：

- `unavailableReason`: `PET_OUTING`、`EVENT_LOCKED` 或 `null`。
- `expectedReturnAt`: 用户时区的 ISO-8601 带偏移量时间，未知时为 `null`。
- `returnTimeStatus`: `ESTIMATED`、`UNKNOWN` 或 `NOT_APPLICABLE`。

## Flutter 展示规则

- 场景标签是地点、行为和心情的唯一展示位置。真实外出动作仍是 `WALK`，所有外出展示统一为“散步”，不把它扩写为新的“探索”事实。
- `PET_OUTING` 时使用紧凑的“外出中”卡片，只展示预计返回时间和“回来后再陪陪它吧。”；未知时展示“它还没有确定什么时候回来，有计划后会告诉你。”
- 返回时间保留服务端用户时区的墙上时间，并用中文显示：当天夜间为“预计今晚 22:30 回来”，次日早间为“预计明天上午 8:30 回来”；不输出 `AM/PM`。
- 外出时不渲染任何照顾动作，仍保留既有的当前位置相关快捷聊天。
- `careAvailable=true` 后，既有首页刷新、下拉刷新和 App 恢复逻辑会重新读取 `care-state`，照顾动作自然恢复；外出说明不被缓存为本地状态。
- 不展示内部枚举、空值或倒计时，也不由 Flutter 推测返回时间。

## 测试结果

- Java：`CareAvailabilityResolverTest` 覆盖有返回计划、无计划、过期计划、事件锁定、在家恢复和只读稳定性；`mvn -f server-java/pom.xml test` 通过（242 项）。
- Flutter：模型解析和首页组件测试覆盖中文预计返回、未知返回、外出紧凑卡、外出隐藏动作、保留快捷聊天及在家动作入口；`flutter analyze` 无问题，`flutter test` 通过（196 项）。

## 未解决项

- 现有外出数据只有预计结束时间，没有独立的“确认返家时间”，因此不会把任何预计时间标记为 `CONFIRMED`。
