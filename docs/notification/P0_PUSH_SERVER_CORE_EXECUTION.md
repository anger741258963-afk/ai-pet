# P0 主动通知服务端核心执行记录

状态：**IN PROGRESS**。

## 已完成

- [x] 审计 Flyway/Liquibase/其他 migration：项目没有 migration 框架，本轮未引入。
- [x] 新增 `docs/db/migration/V004__p0_push_server_core.sql`，可在空 schema 执行并可重复执行。
- [x] 将完整四表 DDL 同步到 `docs/ddl.sql`。
- [x] `PushNotificationSchemaInitializer` 限制为 local/test + 显式开关；prod profile 单测确认无 Bean。
- [x] 修复 Token 有效状态唯一约束、通知去重、租约/主动消息/过期索引和 attempt 唯一约束。
- [x] 独立实现 `DevicePushTokenService`、`NotificationPreferenceService`、`PushNotificationService`、`PushNotificationPolicy`、`PushNotificationDispatcher`、`PushProvider`、`LoggingPushProvider`。
- [x] 新增当前设备和当前用户偏好 REST API，并纳入认证拦截器。
- [x] 实现 UTC + 用户 IANA ZoneId 免打扰计算，覆盖跨午夜。
- [x] 实现数据库 daily count、同类型 cooldown、租约 fencing、有限重试。
- [x] 接入真实业务 `EVENT_AWAITING_ADVICE` outbox（D02/D03/D04 Generic waiting-for-advice 主动消息）。
- [x] 新增真实 MySQL 专项和一键脚本 `tools/p0-push-server-core-mysql.sh`。
- [x] local profile 在无 APNs 配置下使用 Logging provider 正常启动。

## 并发问题与修正

真实 MySQL 首轮测试发现并修正：

1. 20 路同用户设备注册会在偏好时区同步处死锁。修正为稳定的 `user -> preference -> token rows` 锁顺序。
2. 捕获唯一键冲突后，MySQL `REPEATABLE READ` 事务快照可能看不到并发胜出行。修正为原子 upsert + 连接内 duplicate marker + `LAST_INSERT_ID(existing_id)`。
3. 多个成功 attempt 先插入外键子行，再更新同一个设备父行，会形成共享锁升级死锁。修正为 finalize 事务先锁设备父行，再插 attempt。
4. 每日限额查询在等待用户锁前做普通设备读取会提前建立旧快照。修正为设备 `FOR SHARE` locking read，等待用户锁后才建立当日计数快照。
5. 过期租约恢复时把 `scheduled_at` 重写为“当前纳秒时间”，落入 `DATETIME(3)` 后偶尔会舍入到下一毫秒并被本轮判成尚未到期。恢复现在保留原本已经到期的 schedule，只清理旧租约；专项连续 5 次恢复回归通过。测试 profile 同时将 scheduler 初始延迟设为一小时，避免后台轮询与显式 Dispatcher 用例竞争。

这些修正均由真实 MySQL 并发用例复现并验证，没有在测试端添加重试来隐藏问题。

## API 实测

local server 端口 18080 实测：

```json
{
  "registeredStatus": "ACTIVE",
  "environment": "sandbox",
  "defaultTimezone": "Asia/Shanghai",
  "updatedTimezone": "America/Los_Angeles",
  "unbindHttp": "204"
}
```

## 本轮明确未做

- [ ] APNs 与真实 delivery receipt。
- [ ] Android 推送。
- [ ] Flutter 修改、原生通知回调、Token 上报和深链消费。
- [ ] `EVENT_COMPLETED`、`SHARED_MEMORY_CREATED` 业务 outbox。
- [ ] D05 或任何新剧情。

## 当前阶段

服务端 P0 核心闭环和规定的真实 MySQL 专项已实现；由于 APNs、Flutter 和客户端深链仍未实现，整体主动通知能力保持 **IN PROGRESS**，不标记为真实推送 PASS。
