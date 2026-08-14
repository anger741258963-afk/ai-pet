# P0 Release Closeout

**Feature Freeze：** 2026-08-09 起

**最近更新：** 2026-08-12

**范围：** Spring Boot 单体后端、MySQL 与 Flutter 客户端

**总状态：** BLOCKED

## 发布门禁

| 门禁 | 当前状态 | 说明 |
| --- | --- | --- |
| 仓库凭据扫描 | **BLOCKED** | 当前扫描仍命中 `tools/start-server.sh`；必须移除并轮换 Provider 凭据 |
| Java 单元/集成测试 | PASS | 304 项，0 failure、0 error、0 skipped |
| Flutter Analyze/Test | PASS | Analyze 0 问题；274 项测试全部通过 |
| 真实 MySQL 主链 | PASS | Conversation/Preference/Care/Event Waiting gates 已通过，临时数据已清理 |
| Event Waiting 模拟器 | PASS | iPhone 16 Pro，真实 API + MySQL；Safety 消费后事件仍等待且 Care 仍按真实状态可用 |
| production 安全默认值与 fail-fast | PASS | production validator、健康检查、CORS 与 Flutter production URL 校验有自动化覆盖 |
| Android Release | **BLOCKED** | 需要完整 Android SDK/license 与外部 release keystore |
| iOS 商店签名 | **BLOCKED** | 需要真实 API 域名、Apple 发布证书与 provisioning profile |
| 最终签名商店产物 | **BLOCKED** | AAB/Archive/IPA 尚未以生产配置完成最终验证 |

## 当前 P0 一致性基线

- Care Availability 不读取 `AWAITING_ADVICE`、`EVENT_COMPLETED_UNREAD`、`OPEN_TOPIC` 或普通 Proactive 状态作为锁定条件。
- `LAKE_HOUSE + RESTING + AWAITING_ADVICE` 显示“湖边小屋 · 正在休息”；事件等待由气泡、Chat badge 与 Quick Question 表达。
- Safety/Reason/Departure Time 属于 Event Fact Question：只读当前事件事实，不推进事件；Advice 仍由事件规则推进。
- Quick Question 使用稳定 `semanticKey`，按 `pet + eventRecordId` 从聊天 metadata 持久去重；首页恢复会刷新服务端状态。
- 默认 `template` 模式使用规则兜底完成普通聊天；只有配置为 `provider` 但不可用时才返回 Provider 错误。
- 关系、相伴天数、共同回忆 Preview 和 revealed 偏好均由服务端 DTO 提供，Flutter 不推导事实。

## 最终验收证据

- [等待事件且 Care 可用](qa/evidence/P0_CARE_EVENT_DECOUPLING/real_home_waiting_safety.png)
- [Safety 事实回答](qa/evidence/P0_CARE_EVENT_DECOUPLING/real_chat_safety_fact.png)
- [返回首页后 Safety 已消费](qa/evidence/P0_CARE_EVENT_DECOUPLING/real_home_safety_consumed.png)
- [Touch 入口](qa/evidence/P0_TOUCH_INSIGHT_CLOSEOUT/after_home_touch_sheet.png)
- [Touch 反馈](qa/evidence/P0_TOUCH_INSIGHT_CLOSEOUT/after_home_touch_feedback.png)
- [结构化 Chat Insight](qa/evidence/P0_TOUCH_INSIGHT_CLOSEOUT/after_chat_insight_semantics.png)
- [DOG V2 iPhone 16 Pro 验收](qa/evidence/DOG_V2/dog_v2_home_lake_house.png)

## 最近一次自动化结果

- `mvn -f server-java/pom.xml test`：PASS，304 项。
- `cd flutter-client && flutter analyze`：PASS，0 个问题。
- `cd flutter-client && flutter test`：PASS，274 项。
- DOG V2 iPhone 16 Pro `flutter drive`：PASS，2 项流程、6 张截图。
- docs 相对链接检查：PASS，0 个缺失目标。

## 发布前必须完成

1. 从 `tools/start-server.sh` 移除凭据，轮换已暴露的 Provider Key，确认 `tools/p0-release-closeout.sh` 的凭据扫描通过。
2. 提供真实 production HTTPS API，并以 production Flutter defines 重新执行完整门禁。
3. 安装 Android SDK、接受 license、提供外部 keystore，生成并核验签名 AAB。
4. 使用 Apple 发布签名生成并核验 Archive/IPA。
5. 在干净 checkout 上复跑 Java、Flutter、真实 MySQL 和最终产物验证。

上述事项全部关闭前，只能说明 P0 业务回归通过，不能宣称发布完成。
