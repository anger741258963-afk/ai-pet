# P0 单人照顾闭环 QA

状态：PASS（2026-07-23）

## 已通过

- 真实 MySQL：`pet_care_state` 在同一刷新窗口保持确定性；`HUNGRY`、`WANTS_PLAY`、`WANTS_COMPANY` 的推荐动作由服务端返回。
- 幂等：同一 `requestId` 重放不会新增 `pet_care_interaction`。
- 并发：20 个并发、相同 `requestId` 的 `KEEP_COMPANY` 请求均返回 200；MySQL 仅有 1 行、1 次有效互动，需求从 `WANTS_COMPANY` 变为 `NONE`。
- 所有权：另一账号读取该宠物照顾状态返回 403。
- 触摸：照顾触摸继续写入 `pet_touch_interaction`；照顾日收益封顶后仍保留触摸记录和偏好学习，但不再绕过关系收益上限。
- 每日上限：6 次真实 `KEEP_COMPANY` 都作为有效互动落库，关系 `comfort` 仅从 6 增至 11（+5）；第 6 次没有额外关系收益。
- 习惯：DevClock 驱动 12 次真实 `TOUCH_CHEEK`，分布 6 个日期；`pet_touch_preference` 达到 `PREFERRED`，`pet_memory` 仅生成 1 条 `INTERACTION_HABIT:CHEEK`。
- DevClock：将时钟推进到下一刷新窗口后，`pet_care_state.next_refresh_at` 从过期值刷新至 `2026-07-24 06:00:00`，读取接口和数据库一致。
- iPhone 16 Pro 模拟器：首页真实展示当前需求和后端推荐的动作；FEED、PLAY、KEEP_COMPANY，以及 HEAD 的首次、重复、饱和反馈均已完成。

## 自动化结果

- `mvn -f server-java/pom.xml test`：227 passed。
- `flutter analyze`：passed。
- Flutter 定向：`api_models_test.dart` + `home_page_test.dart`，20 passed。
- Flutter 全量：179 passed（本机 Rive Native 库恢复后）。

## 已修复的验收问题

`CareStateView` 曾用对象数组解析器读取 `recommendedActions`（字符串数组），导致 API 正确返回 `FEED` 时首页没有任何操作芯片。现改为现有 `_stringList`，并添加模型回归测试。

## 截图

- `docs/qa/p0-care/home-hungry.png`
- `docs/qa/p0-care/action-select-feed.png`
- `docs/qa/p0-care/feed-first-feedback.png`
- `docs/qa/p0-care/home-wants-play.png`
- `docs/qa/p0-care/home-wants-company.png`
- `docs/qa/p0-care/play-complete.png`
- `docs/qa/p0-care/keep-company-complete.png`
- `docs/qa/p0-care/touch-head-first.png`
- `docs/qa/p0-care/touch-head-repeat.png`
- `docs/qa/p0-care/touch-head-saturated.png`

## 待完成

无。
