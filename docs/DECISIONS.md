# VirtualAIPet 稳定决策

本文件只保留仍约束当前实现的决策。历史执行顺序不在此记录。

## 产品与事实

1. 规则和数据库决定世界事实，AI 只改善表达。
2. 猫狗共用业务、事件与数据模型，只允许展示差异。
3. P0 是轻量单人陪伴闭环，不使用关系数值、等级、经验或离线惩罚。
4. 当前客户端基线是 Flutter；Unity 仅保留历史兼容与参考。

## 客户端与服务端

1. 首页、聊天和“我的”是三个主 Tab，其他能力全部使用二级路由。
2. Flutter 不从内部枚举、事件 code、认识天数或展示文案推导状态。
3. Care Availability 只由服务端真实宠物状态决定；Event Waiting 不构成 Care Lock。
4. Behavior 与 Story Status 分离：场景显示 Behavior，事件提醒使用气泡、badge 和 Quick Question。
5. Event Fact Question 只读事件记录和事实快照；只有 Advice 可以进入剧情推进规则。
6. Quick Question 使用稳定 `semanticKey`，在 `pet + eventRecordId` 范围持久去重。
7. 相伴天数与关系阶段分别读取领养时间和 `pet_relationship_state`，互不推导。
8. 稳定偏好只来自持久化 Care/Touch 证据；只向客户端暴露 revealed 自然文案。

## 数据与基础设施

1. 使用 Spring Boot 单体、Java 21、JDBC 与 MySQL；不引入微服务、MQ、Redis 或向量数据库。
2. `docs/ddl.sql` 是完整建库基线，`docs/db/migration` 是显式增量 SQL；当前没有自动迁移框架。
3. 生产凭据只允许由环境注入，production 缺少安全配置必须 fail-fast。
4. Provider 不得处于数据库事务内，不得写世界事实；失败必须有确定性、可测试的边界。
5. Feature Freeze 期间只允许 BUG、一致性、生产基础设施与发布 QA。
