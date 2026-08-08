# P0-APP-FULL-QA 测试计划

## 环境

- 真实 MySQL 8.0.46：`ai_pet`。
- 独立 QA 后端：local profile、template AI、端口 18080；不复用或停止原有 8080 进程。
- iOS：Xcode 16.4、iOS 18.6 iPhone 16 Plus（已启动）；Flutter 3.44.6 / Dart 3.12.2。
- Rive：现有 Flutter asset，实机/模拟器需验证加载和 fallback。

## 执行阶段

1. 静态盘点：路由、操作、API、数据库副作用，并确认所有正式入口可到达。
2. 自动化：`mvn test`、`flutter pub get`、`dart format --set-exit-if-changed .`、`flutter analyze`、`flutter test`，并执行现有 iOS `integration_test/app_flow_test.dart`。
3. 真实 HTTP/MySQL：双账号、401/403/404、正常写入、requestId 重放、并发事件建议、触摸重放及数据库计数。
4. 真实模拟器：冷启动、领养、首页、聊天、事件、共同回忆、成长、我的、关系记忆、互动、异常/恢复；截图放至 `evidence/P0_APP_FULL_QA/`。
5. 清理：删除 `MOCK:qa_full_app_%` 用户，复核所有级联表；重置 DevClock；停止 QA 18080；不得停止用户原有 8080 进程。

## 通过准则

仅当任务附件列出的 29 个发布门禁都具备实际证据时才标记 PASS。没有完整 D01-D04 真实分支、iOS 黑盒截图或 P0/P1 为零时，结论必须是 BLOCKED/FAIL，不能以单测替代。
