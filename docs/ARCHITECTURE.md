# VirtualAIPet 当前架构

**更新日期：** 2026-08-11

## 1. 系统边界

```text
Flutter 客户端（当前产品客户端）
        │ HTTPS / JSON / Bearer Token
        ▼
Spring Boot 3.5 / Java 21 单体服务
        │ JDBC + 事务 + 行锁
        ▼
MySQL

可选 OpenAI-compatible Provider
只用于受控自然表达，不写世界事实
```

`client-unity` 保留为历史兼容与表现参考，不是当前产品文档的客户端基线。项目不使用微服务、MQ、Redis或向量数据库。

## 2. 权威边界

- MySQL 与服务端规则拥有宠物位置、行为、情绪、Care、事件、关系、记忆、偏好和已读/消费状态。
- Flutter 展示服务端 DTO、提交用户意图并做本地交互状态；不得按事件 code、认识天数或文案猜世界事实。
- Provider 只能润色允许自由表达的回复。硬事实、事件事实、事件建议、能力边界和持久化副作用走确定性规则。
- 猫狗共享业务逻辑、事件和数据模型，只允许展示层差异。

## 3. 服务端模块

| 模块 | 当前职责 |
| --- | --- |
| `api` / `auth` | REST、鉴权、宠物归属、production 启动保护 |
| `service` / `conversation` / `chat` | 聊天编排、意图、事实优先、额度、安全、幂等与 Provider 受控表达 |
| `story` / `story.engine` | D01-D04 事件定义、状态推进、建议与事实查询 |
| `care` | Care 可用性、需求、动作、冷却、重复衰减和确定性反馈 |
| `memory` / `diary` / `timeline` | 关系记忆、共同回忆、日记、成长轨迹与已读/收藏 |
| `relationship` | 关系状态、触摸习惯、稳定偏好和一次性 Insight |
| `outing` | 普通外出、召回与预计返回事实 |
| `analytics` / `notification` | 服务端事件与通知基础设施；真实生产 Push 尚未完成 |

## 4. Flutter 信息架构

主导航固定为三个 Tab：

```text
首页 /home
聊天 /chat
我的 /profile
```

共同回忆、事件、成长详情、资料、设置、隐私与偏好均为二级路由。登录、领养与 production/local 环境入口由路由守卫控制。

## 5. 关键一致性链路

### Care 与事件

`GET /care-state` 只按真实宠物位置、行为、睡眠/疲惫和明确锁定状态计算。待回应事件不单独关闭 Care。Flutter 只使用 `careAvailable`、`availableActions` 和 `recommendedActions`。

### Event Fact 与 Advice

```text
用户消息
→ 安全、鉴权、幂等
→ 事件事实问题：读取 pet_event_record / structured_result_json，回答且不推进
→ 事件建议：规则 matcher 接受后才推进状态
→ 硬事实 / 记忆 / 普通陪伴
→ 必要时 Provider 表达
```

Quick Question 的 `semanticKey` 写入聊天消息 metadata，并以当前宠物和 `eventRecordId` 为范围查询。等价手动输入与点击建议共享消费事实。

### 关系与喜好

关系阶段由 `pet_relationship_state` 决定；相伴天数由真实领养时间决定，两者互不推导。稳定喜好只来自已落库 Care/Touch 证据，Flutter 仅展示 revealed 结果。

## 6. 数据库与迁移

`docs/ddl.sql` 是完整建库基线；`docs/db/migration` 保存当前必须保留的增量 SQL。项目当前没有自动迁移框架，发布时必须显式审查并执行增量 SQL。生产环境不得依赖 local/test schema bootstrap。
