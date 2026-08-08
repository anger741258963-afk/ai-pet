# P0-CHAT-PROACTIVE-NAV-F9 执行记录

## 根因

历史 `PROACTIVE` 聊天消息虽已在 `pet_chat_message.related_event_record_id` 保存关联事件，但聊天历史 DTO 未返回该字段。Flutter 点击卡片时转而读取当前 `PetSnapshot.currentEvent`，再进入只加载今日事件的页面；历史消息因此错误跳转到无关的今日事件并显示技术性空态。

快捷问题本身由 `PetSnapshot.pendingDecision` 生成，但聊天页回到前台只刷新额度，未刷新该快照，导致事件已结束后仍显示出发类问题。

## 实现

- 后端主动消息与聊天历史新增明确 `navigationTarget`：历史事件使用 `HISTORICAL_EVENT + eventRecordId + actionable=false`；没有目标时为 `NONE`。
- 新增 `GET /api/pets/{petNo}/events/{eventRecordId}`，通过记录 ID 且按宠物归属查询，支持历史已完成事件；不存在为 404，控制器先做用户归属校验。事件 DTO 返回 `actionable`，完成事件不会展示建议提交。
- Flutter 新增 `ProactiveMessageNavigationResolver`，仅按结构化目标决定跳转。无有效目标不显示箭头且不可点；同一点击期间阻止重复 push。
- `EventDetailPage` 按路由记录 ID 加载，不再校验“必须等于今日事件”；历史完成事件进入只读结果展示，加载失败使用“这段经历暂时无法打开。”
- 聊天页前台恢复同步刷新 `HomeState`，因此快捷问题会基于最新 `pendingDecision`、地点和活动重新计算。

## 验证

- `flutter pub get` PASS；`dart format .` PASS（78 files，0 changed）；`flutter analyze` PASS；`flutter test` PASS（150 tests）。
- `mvn test` PASS（180 tests）。
- Flutter：历史事件目标解析、无目标不可点击、旧事件页路由与现有事件建议流程回归。
- Java：历史事件端点由宠物归属限制，事件记录查询不再依赖今日进度。

## 不做

未新增剧情、未由 Flutter 推进事件、未改变聊天回复/安全/额度语义。
