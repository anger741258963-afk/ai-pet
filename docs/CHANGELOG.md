# VirtualAIPet 当前变更摘要

## 2026-08-12 — Chat Template 发送修复

- 修复默认 `template` 模式下普通消息被误判为 Provider 故障、连续重试后表现为 429 的问题；规则兜底现在可正常落库并消费一次额度。
- 瞬时 `CHAT_RATE_LIMITED` 保留原消息供重试；每日额度耗尽仍不可重试。

## 2026-08-11 — P0 Release Closeout

- 进入 Feature Freeze：仅允许 BUG、一致性、生产基础设施与发布 QA。
- 首页 Care 与 Event Waiting 解耦；`LAKE_HOUSE + RESTING + AWAITING_ADVICE` 继续按真实 Care State 提供动作。
- 首页/聊天场景状态恢复为真实 Behavior；“等你回应”只由事件气泡、Chat badge 和快捷问题表达。
- Event Fact Question 与 Event Advice 分流。Safety/Reason/Departure Time 等事实问题读取事件记录，未知时明确未知且不推进事件。
- Event Quick Question 增加稳定 `semanticKey`，点击或等价手动输入成功后在当前宠物与事件范围持久去重。
- Touch 正式入口收回首页 Care；Chat Insight 使用结构化类型，不再把普通 Proactive Message 当作 Story Event。
- “我的”页收口为“我们的关系 / 我们的时光 / 关于宠物”，关系阶段、Preview 摘要和 revealed 偏好均读取服务端事实。
- 正式狗角色统一替换为 DOG V2；猫与业务逻辑不变，旧狗仅保留资源备份。
- 文档目录删除阶段计划、执行过程、旧审计、重复报告和过时截图，只保留当前最终规则、数据库契约和最终证据。

## 当前发布说明

自动化与真实 MySQL/模拟器结果记录在 [P0_RELEASE_CLOSEOUT.md](P0_RELEASE_CLOSEOUT.md)。当前仓库仍有凭据扫描阻塞以及外部签名/生产域名事项，不得描述为商店发布完成。
