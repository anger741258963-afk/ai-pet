# 当前阶段

**日期：** 2026-08-11

**阶段：** `P0_RELEASE_CLOSEOUT` / Feature Freeze

**状态：** 发布阻塞

Feature Freeze 期间只接受 BUG、一致性、生产基础设施和发布 QA。禁止新增产品功能、剧情、页面和 UI 重构。

## 当前结论

- Flutter、Java 和真实 MySQL 的 P0 主链已完成回归；最终数字以 [P0_RELEASE_CLOSEOUT.md](P0_RELEASE_CLOSEOUT.md) 的最近一次实跑为准。
- 首页保持“宠物场景 + 固定 Care + 快捷问题/聊天”层级；`AWAITING_ADVICE` 不覆盖真实 Behavior，也不单独禁用 Care。
- Event Fact Question 与 Event Advice 已分流。事实问题只读取事件记录和快照，不推进事件；建议才允许进入剧情规则。
- Event Quick Question 使用 `pet + eventRecordId + semanticKey` 持久去重，首页和聊天读取同一消费事实。
- “我的”页保持“我们的关系 / 我们的时光 / 关于宠物”三层结构，设置位于二级页。

## 发布阻塞

1. 当前凭据扫描仍命中 `tools/start-server.sh`。必须移除仓库中的 Provider 凭据、在 Provider 控制台轮换，并重新执行发布门禁。
2. Android Release 仍需要完整 SDK、license 和外部 release keystore。
3. 商店发布仍需要真实 HTTPS API 域名、Apple 发布签名与最终签名产物验证。

在这些事项关闭前，不得将项目描述为“商店发布完成”。
