# P0 Analytics MySQL 测试报告

日期：2026-07-19（Asia/Shanghai）  
阶段：**IN PROGRESS**

## 已执行

- `mvn -f server-java/pom.xml test`：211 tests，0 failures，0 errors，0 skipped。
- `bash tools/p0-analytics-event-service-mysql.sh`：真实 MySQL 8.0.46，3 tests，0 failures，0 errors，0 skipped。
- V005 在现有 `ai_pet` 连续执行两次：PASS。
- V005 在临时空 schema 连续执行两次：PASS；三张表均创建后已删除临时 schema。

## 真实 MySQL 覆盖

| 用例 | 结果 |
|---|---|
| 20 线程同 eventId | PASS：最终仅 1 条 |
| 同一业务事实重试 | PASS：不重复统计 |
| Provider 失败 + retry 成功 | PASS：2 个独立 attempt、各有状态与成本 |
| Provider 成功/失败事件 | PASS：2 条目录事件 |
| 已知价格与未知价格 | PASS：unknown 调用不混入 known cost |
| 同日汇总连续执行两次 | PASS：行内容完全一致 |
| 敏感 `chatContent` | 单元测试 PASS：写入前拒绝；数据库无正文落点 |

测试前后清理 `P0ANALYTICS-*` 用户、对应日汇总、`it:*` 事件和 Provider 行。没有使用 H2 或 Mock 冒充 MySQL。

## 尚未实现

- Flutter 客户端批量上报、push opened/replied 可信回调；
- Micrometer 指标、Sentry/崩溃监控；
- SQL 报表及可视化页面；
- 日记等非聊天 Provider 路径的统一 attempt recorder。

## 已有 smoke

local template server（端口 18081）启动：PASS。`p0-flutter-product-cleanup-f2-smoke.sh`：PASS。

`s17-story-engine-migration-smoke.sh` 实测 FAILED：D01/D02 推进后停在 `AWAITING_HELP_DECISION`，脚本期望 D03 的 `AWAITING_DEPARTURE_DECISION`。服务端日志无 Analytics 写入错误；本轮不修改故事流程或 smoke 夹具，因此该既有失败不计为通过。
