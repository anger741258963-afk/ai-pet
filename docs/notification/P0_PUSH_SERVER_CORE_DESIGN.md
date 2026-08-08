# P0 主动通知服务端核心设计

状态：**IN PROGRESS**。本轮只实现服务端核心闭环；没有实现 APNs、Android、Flutter 原生回调或客户端深链消费。

## 1. 事实边界与模块

数据库记录和确定性规则决定通知事实，Provider 只负责投递表达。猫和狗共用同一套通知服务、策略、outbox 和 Dispatcher。

核心模块：

- `DevicePushTokenService`：当前用户设备 Token 注册、权限同步、解绑、状态查询。
- `NotificationPreferenceService`：确定性默认偏好、分类/总开关、免打扰、IANA 时区、服务端 daily limit。
- `PushNotificationService`：通知校验、所有权校验、内容约束和 outbox 去重。
- `PushNotificationPolicy`：发送前按固定顺序返回可解释决策。
- `PushNotificationDispatcher`：数据库轮询、租约、Provider 调用、attempt 和状态流转。
- `PushProvider` / `LoggingPushProvider`：投递抽象与 local/test 模拟实现。Logging 的 `SUCCESS` 只表示模拟链路成功，不表示 APNs 已送达。

## 2. 数据库版本管理与实际 DDL

项目没有 Flyway、Liquibase 或其他 migration 框架，也没有引入新框架。正式升级文件是：

`docs/db/migration/V004__p0_push_server_core.sql`

该 SQL 已在空 MySQL schema 连续执行两次、在现有 `ai_pet` 连续执行两次。它用 `information_schema` 条件化补列、索引和外键；基础业务表不存在时先创建四张独立表并跳过外键，基础表存在后重跑会补齐外键。

迁移后实际核心 DDL 不变量如下，完整字段定义以 V004 和 `docs/ddl.sql` 为准：

```sql
device_push_token
  UNIQUE KEY uk_push_user_device (user_id,device_id)
  active_push_token VARCHAR(512) GENERATED ALWAYS AS
    (CASE WHEN status='ACTIVE'
           AND permission_status IN ('authorized','provisional')
           AND push_token<>'' THEN push_token ELSE NULL END) STORED
  UNIQUE KEY uk_push_active_token (active_push_token)
  KEY idx_push_user_status (user_id,status)
  KEY idx_push_status (status)

notification_preference
  PRIMARY KEY (user_id)

push_notification
  UNIQUE KEY uk_push_notification_dedup (dedup_key)
  KEY idx_push_dispatch (status,scheduled_at)
  KEY idx_push_user_status_schedule (user_id,status,scheduled_at)
  KEY idx_push_lease (lease_until)
  KEY idx_push_proactive_message (proactive_message_id)
  KEY idx_push_expire (expire_at)
  KEY idx_push_user_status_sent (user_id,status,sent_at)
  lease_token VARCHAR(64) NULL

push_delivery_attempt
  UNIQUE KEY uk_push_attempt_no (notification_id,attempt_no)
  KEY idx_push_attempt_notification (notification_id)
  KEY idx_push_attempt_token (device_token_id)
```

`active_push_token` 只在记录真正可推送时非 NULL，因此旧用户绑定失效后，同 Token 可安全切换到新用户，同时数据库仍禁止两个有效绑定。

`PushNotificationSchemaInitializer` 现在同时受 `local/test` profile 和显式配置开关限制，只用于新建本地/测试库的 convenience bootstrap。prod profile 无法注册该 Bean，生产 schema 只能通过正式 SQL 修改。

## 3. 当前用户 API

所有路由都经过 Bearer Token 拦截，`userId` 只来自 `CurrentUserContext`，请求 DTO 没有 `userId`。

| 方法 | 路径 | 用途 |
|---|---|---|
| PUT | `/api/notifications/devices/current` | 注册或刷新当前设备 Token |
| GET | `/api/notifications/devices/{deviceId}` | 查询当前设备状态 |
| PATCH | `/api/notifications/devices/{deviceId}/permission` | 同步系统通知权限 |
| DELETE | `/api/notifications/devices/{deviceId}` | 只解绑当前设备 |
| GET | `/api/notifications/preferences` | 查询并确定性创建默认偏好 |
| PATCH | `/api/notifications/preferences` | 更新总开关、分类、免打扰和时区 |
| GET | `/api/notifications/{notificationId}` | 查询当前用户通知状态；跨用户为 403 |

Token 不出现在 API 响应。Logging provider 只记录脱敏通知 ID、脱敏设备/Token 后缀、类型、平台和环境，不记录标题、正文或完整 Token。

## 4. 偏好与时间

默认值只在 `PushNotificationProperties` 管理：总开关及四分类默认开启，免打扰默认 `22:30-08:00`，默认时区 `Asia/Shanghai`，daily limit 默认 3。

- 客户端传入的时区必须是 IANA region ZoneId，固定数字 offset 不接受。
- `quietStart > quietEnd` 表示跨午夜；`quietStart == quietEnd` 在开启免打扰时拒绝。
- 所有 outbox、租约和发送时间以 UTC `DATETIME(3)` 存储；策略在用户时区计算后转回 UTC。
- 系统通知权限只影响有效推送设备，不修改站内主动消息，也不关闭用户偏好。
- `dailyLimit` 每次读取与服务端配置对齐；客户端传不同值会返回 400。

## 5. 通知创建与去重

统一入口：

```java
createNotification(CreatePushNotificationCommand command)
```

校验包括：用户存在、主动消息/CHAT/EVENT/MEMORY 目标归属、通知类型/分类/目标白名单、标题 128 code points、正文 256 code points、deep link 白名单、有效时间窗口、禁止内部 JSON、禁止正文等于完整站内主动消息原文。

结果为 `CREATED`、`DUPLICATE` 或 `SUPPRESSED`。`PUSH_ENABLED=false` 时仍原子写入一条 `SUPPRESSED/PUSH_DISABLED` 审计记录；创建时已过期写入 `EXPIRED` 并返回 `SUPPRESSED`。

去重键是全局数据库唯一键。并发插入使用单条 MySQL `INSERT ... ON DUPLICATE KEY UPDATE`；连接内 marker 区分创建与重复，`LAST_INSERT_ID(existing_id)` 返回稳定现有 ID，避免 `REPEATABLE READ` 下捕获 DuplicateKey 后看不到胜出行。

## 6. 策略顺序

`PushNotificationPolicy` 严格按以下顺序：

1. 记录存在且状态为 `PENDING/FAILED_RETRYABLE`；
2. 未过期；
3. 存在 `ACTIVE + authorized/provisional + nonblank token` 设备；
4. 总开关开启；
5. 分类开关开启；
6. 不在免打扰，或返回 `DELAY_QUIET_HOURS`；
7. 数据库当日 `SENDING + SENT` 计数未达上限；
8. 同类型冷却期已过；
9. 未被其他实例持有有效租约。

决策包含 `ALLOW`、`DELAY_QUIET_HOURS`、五类 `SUPPRESS_*`、`EXPIRED`、`SKIP_NOT_SENDABLE` 和 `SKIP_LEASED`，不是 boolean。

每日上限并发控制在数据库完成：有效设备用 locking read 避免提前建立旧快照，然后锁用户行序列化额度申请；计数包含已预留额度的 `SENDING`，因此 Provider 尚未返回时也不会突破上限。

## 7. 租约、状态机和重试

Dispatcher 先无锁批量读候选 ID，再逐条事务：`SELECT ... FOR UPDATE`、处理过期租约、执行策略、以当前状态条件更新为 `SENDING`，写入随机 `lease_token` 和 `lease_until` 并提交。之后才调用 Provider。Provider 返回后开启新事务，只有仍持有相同 `lease_token` 的 worker 能写 attempt 和最终状态。

```text
PENDING -> SENDING -> SENT
PENDING -> SUPPRESSED
PENDING -> EXPIRED
SENDING -> FAILED_RETRYABLE -> SENDING
SENDING -> FAILED_FINAL
```

`SENT/FAILED_FINAL/SUPPRESSED/EXPIRED` 不在候选查询中。过期 `SENDING` 先条件更新到 `FAILED_RETRYABLE`，再重新获取新租约。fencing token 防止旧 worker 覆盖新 worker 结果。

退避由服务端集中配置：第 1 次失败 1 分钟，第 2 次 5 分钟，第 3 次 30 分钟；`PUSH_MAX_RETRIES=3` 表示初次尝试后最多安排三次重试，第 4 次失败进入 `FAILED_FINAL`。

外部推送本质是 at-least-once：如果进程在 Provider 已接受后、attempt 落库前崩溃，租约恢复可能再次调用未来的真实 Provider。P0 没有把 Logging 模拟描述成 exactly-once 或 APNs 送达。

## 8. 真实业务 outbox

已接入 `EVENT_AWAITING_ADVICE`：GenericStoryEngine 的 D02 `D02_DISCOVERY_RETURN`、D03 `D03_ASK_USER`、D04 `D04_ASK_INVESTIGATION` 在插入 `pet_chat_message(PROACTIVE)` 后，以同一个 `StoryExecutionRouter` 数据库事务调用通知创建服务。

```text
插入站内 proactive message
-> 创建 EVENT_AWAITING_ADVICE push_notification
-> 外层事务提交
```

通知正文使用固定摘要，不复制完整主动消息；deep link 指向 `/events/{eventRecordId}`；dedup key 为确定性的 `EVENT_AWAITING_ADVICE:{eventRecordId}`。通知重复返回 `DUPLICATE`，不会令站内消息回滚；通知异常会向外传播并回滚整个业务事务。事务内从不调用 `PushProvider`。

本轮没有继续接 `EVENT_COMPLETED` 或 `SHARED_MEMORY_CREATED`，避免扩大真实业务改动范围。

## 9. 配置与未实现项

配置：`PUSH_ENABLED`、`PUSH_PROVIDER`、`PUSH_DISPATCHER_ENABLED`、`PUSH_BATCH_SIZE`、`PUSH_LEASE_SECONDS`、`PUSH_MAX_RETRIES`、`PUSH_DAILY_LIMIT`，另有轮询间隔和冷却时间配置。

未实现：真实 APNs、APNs credential、Android transport、Flutter 权限回调、Flutter Token 上报、客户端 deep-link handler。当前阶段仍为 **IN PROGRESS**。
