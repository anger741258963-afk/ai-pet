# P0 主动通知服务端核心测试报告

日期：2026-07-19（Asia/Shanghai）  
阶段：**IN PROGRESS**

## 1. 数据库与 migration

环境：MySQL 8.0.46，schema `ai_pet`。

| 验证 | 结果 |
|---|---|
| 临时空 schema 第 1 次执行 V004 | PASS |
| 同一空 schema 第 2 次执行 V004 | PASS |
| 现有 `ai_pet` 第 1 次执行 V004 | PASS |
| 现有 `ai_pet` 第 2 次执行 V004 | PASS |
| `environment` 旧 `development` 默认移除 | PASS；实际 default 为 NULL |
| `status` 新默认 | PASS；实际 default 为 `INACTIVE` |

临时验证 schema `ai_pet_push_migration_test` 在验证后已删除。实际 `SHOW CREATE TABLE` 的约束/索引清单见设计文档“实际 DDL”；完整可执行 DDL 是 `docs/db/migration/V004__p0_push_server_core.sql`。

## 2. Maven 单元与回归

命令：`mvn -f server-java/pom.xml test`

```text
Tests run: 202, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

本轮新增单测覆盖：

- IANA timezone 合法/非法；
- 普通免打扰与跨午夜免打扰；
- 推迟超过过期时间；
- deep link 白名单；
- 内部 JSON 拒绝；
- 通知时间窗口；
- 1/5/30 分钟退避；
- prod profile 禁止 Java push schema initializer。

## 3. 真实 MySQL 专项

命令：

```text
./tools/p0-push-server-core-mysql.sh
```

直接执行测试类的最近结果：

```text
Tests run: 10, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

租约恢复用例在最终修正后另行连续运行 5 次，5/5 PASS。

覆盖矩阵：

| 场景 | 断言 | 结果 |
|---|---|---|
| 20 线程同 userId + deviceId 注册 | 1 行、1 个 ACTIVE | PASS |
| Token 切换用户 | 旧行 INVALID、新行 ACTIVE、active token 仅 1 | PASS |
| 当前设备解绑 | 仅当前设备变 INACTIVE | PASS |
| 20 线程同 dedupKey | 1 行、1 CREATED、19 DUPLICATE | PASS |
| 两个 Dispatcher 同批抢占 | Provider 1 次、attempt 1 行 | PASS |
| SENDING worker 中断/租约过期 | 新 attempt 恢复并 SENT | PASS |
| 每日上限 10 路并发 | SENT=3、DAILY_LIMIT=7、Provider=3 | PASS |
| 总开关/分类/无设备/cooldown/过期 | 各自显式原因 | PASS |
| 重试/最终失败/无效 Token | 1/5/30、第四次 FINAL、Token INVALID | PASS |
| 主动消息 + outbox 原子性 | 通知失败则消息回滚；重复通知不回滚消息 | PASS |
| Token/通知跨用户 API | HTTP 403 | PASS |
| 偏好跨用户隔离 | 修改 A 不影响 B | PASS |

测试使用真实 MySQL/Hikari 连接池和真实 Spring 事务，没有使用 H2 替代。Provider 仅为可控测试实现，不代表 APNs。

## 4. local 启动和 API smoke

local profile 使用 `PUSH_PROVIDER=LOGGING`、无 APNs 配置启动：PASS。设备注册、默认偏好、时区更新和解绑 API smoke：PASS。

## 5. 既有后端 smoke

按要求实际执行了两个既有 smoke：

```text
BASE_URL=http://127.0.0.1:18080/api CLEANUP=1 ./tools/p0-flutter-product-cleanup-f2-smoke.sh
BASE_URL=http://127.0.0.1:18080/api CLEANUP=1 ./tools/s17-story-engine-migration-smoke.sh
```

两者都在既有 analytics 写入处失败，错误相同：

```text
Field 'event_id' doesn't have a default value
```

调用栈分别是既有 `DailyDiaryService.recordUsage` 和 `PetService.recordAiUsage` 向当前 `analytics_event` 表写旧字段集。本轮没有修改这两个服务或 analytics DDL；推送 local 启动、API smoke、单元测试和真实 MySQL 专项均不受影响。依据“本轮只做 P0 推送核心闭环”约束，没有越界修复该历史 schema/code mismatch。因此既有全量 smoke 的真实结果是 **FAILED（pre-existing analytics blocker）**，不能报告为 PASS。

## 6. 未验证/未实现

- 未接真实 APNs，Logging `SUCCESS` 不是真实发送。
- 未修改或验证 Flutter 原生通知权限、Token 回调和 deep link handler。
- 未实现 Android transport。
- 当前阶段仍为 **IN PROGRESS**。
