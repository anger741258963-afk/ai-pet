# P0 观测体系服务端事实事件设计

状态：**IN PROGRESS**。本轮完成服务端事实事件、Provider attempt 成本和可重跑日汇总；未实现 Flutter 埋点、Micrometer、崩溃监控或 SQL 报表页面。

## 表与版本管理

正式升级文件是 `docs/db/migration/V005__p0_analytics_event_service.sql`。项目没有 Flyway/Liquibase，本文件沿用现有版本化 SQL 发布方式，并可在空 schema 或旧 schema 重复执行。

- `analytics_event`：`event_id VARCHAR(160)` 全局唯一；有 `(event_name,event_time)`、`(user_id,event_time)`、`received_at`、`request_id`、`notification_id` 索引。`event_time` 是事实发生 UTC 时间，`received_at` 是服务端落库时间。
- `analytics_user_daily`：`(biz_date,user_id)` 唯一，`(biz_date,is_active)` 索引；包含 chat、事件建议、共同回忆、Provider 调用、已知成本和未知成本次数。
- `provider_call_log`：每一次实际远端 attempt 一行，含 request、用户、feature、Provider/model、token、耗时、状态、错误、retry、整数 `cost_micros`、币种/价格版本和起止时间；有请求、用户时间、feature 时间、Provider/model 时间、状态时间索引。

`AnalyticsSchemaInitializer` 仅在 `local`/`test` profile 且 `virtual-pet.analytics.schema-bootstrap-enabled=true` 时启用。生产默认关闭，不能在运行时改表。

## 写入语义与安全

`AnalyticsEventService` 只接收 `AnalyticsEventType`，业务不能传任意 eventName。属性只能是目录声明的简单值（字符串、数字、布尔、枚举或 null），最大 4 KiB，稳定 JSON 序列化，不保存 Java 类名。

敏感字段按标准化后的字段名检查，黑名单包括 message/content、chatContent、memoryContent、prompt、response、authorization/accessToken/refreshToken、pushToken、phone、email、privateKey。目录中显式允许的 `message_id` 等内部 ID 不会被误判为正文。

业务事务内调用 `recordAfterCommit`：只有核心事务提交后才以独立事务写入 Analytics；失败会记录 `analytics_event_write_failed` 结构化日志，不回滚领养、聊天、记忆或故事事实。Provider 记录同样是旁路，记录失败绝不替换原 Provider 异常。

## 已接入事实点

- 领养成功：`adoption_completed`，幂等键 `adoption_completed:{userId}:{petId}`。
- 聊天：`chat_request_accepted:{messageId}`；最终 `chat_reply_succeeded:{messageId}` 或 `chat_reply_failed:{messageId}`。属性区分 `PROVIDER`/`DETERMINISTIC`，不保存聊天正文。
- 记忆创建：`memory_created:{memoryId}`，仅类型、展示/候选状态和来源类型。
- 通用故事：提交建议 `event_advice_submitted:{eventRecordId}`；完成 `event_completed:{eventRecordId}`；主动消息 `proactive_message_created:{messageId}`；共同回忆 `shared_memory_created:{sharedMemoryId}`。

确定性 ID 原文超过 160 字符时存为 `event_name:sha256:{hash}`；文档和代码保留原始组成规则，绝不以当前毫秒生成幂等事实。

## 日汇总

`AnalyticsUserDailyAggregator.aggregate(date)` 以用户 IANA timezone（非法时回退 Asia/Shanghai）计算当地日的 UTC 窗口。每次从事件和 Provider 日志重新统计后 upsert，不做累加；同日重跑结果相同。`cost_micros IS NULL` 的调用只累计 `unknown_provider_call_count`，不作为零成本混入已知成本。
