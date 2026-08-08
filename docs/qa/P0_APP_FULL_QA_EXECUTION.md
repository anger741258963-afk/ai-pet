# P0-APP-FULL-QA 执行记录

执行日期：2026-07-19；执行中，禁止据此宣布发布通过。

## 已完成

| 编号 | 场景 | 结果 | 证据 |
|---|---|---|---|
| S-01 | 静态路由、操作、API、数据盘点 | PASS | 本目录四份 inventory |
| B-01 | Profile 关系里程碑深链 | FIXED + PASS | 后端测试 `relationshipTimelineFactHasNoSharedMemoryNavigationTarget` |
| B-02 | 两个本地 QA 账号使用相同密码 | FIXED + PASS | Mock credential key 含 account，真实 `/register` 200/200 |
| R-01 | 真实 MySQL 健康、state、policy、today event | PASS | HTTP 200 |
| R-02 | 无 token / 跨账号 / 缺失事件 | PASS | 401 / 403 / 404 |
| R-03 | 聊天同 requestId 重放 | PASS | 两次 200；USER=1、PET=1、usage=1 |
| R-04 | HEAD 触摸重放/跨账号 | PASS | 两次 200；`pet_touch_interaction`=1；403 |
| R-05 | D01 合法建议并发 | PASS（当前阶段） | 两并发选择均 200，`pet_event_record` 唯一一行，重放 200 |
| E-01 | iOS runtime 发现 | PASS | iPhone 16 Plus, iOS 18.6, booted |
| E-02 | iOS integration test构建 | BLOCKED | Xcode 构建完成，但 Flutter runner 未返回测试结束状态 |
| E-03 | iOS `flutter run` 注入 API_BASE_URL | FIXED + PASS | 移除 Scheme 强制重写后，运行日志为 `http://127.0.0.1:18080/api` |
| A-01 | Java 全量 | PASS | `mvn test`: 189 tests, 0 failures |
| A-02 | Flutter 全量 | PASS | pub get、format、analyze、test：161 tests, 0 failures；clean 后以 `LC_ALL=C LANG=C dart run rive_native:setup --clean --platform macos` 恢复 Rive runtime |

## 未完成/阻断

- 完整 D01-D04 每条分支、历史回顾、主动消息导航、共同回忆/收藏真实写库未完成。
- 关系记忆 confirm/modify/forget 的真实双账号、409 乐观锁并发未完成。
- 429、500、断网、超时、401 后客户端重试/恢复的真实模拟器验证未完成。
- iOS 集成测试与逐页人工黑盒尚未运行，截图目录尚无证据。
- iOS 集成测试命令仍未返回测试结束状态；当前仅确认真实模拟器可按命令行 DART_DEFINES 使用目标地址。
- QA 清理、DevClock reset 和 QA 后端停止要在执行结束时运行；尚未完成。

因此当前门禁：**BLOCKED，不可发布**。

## 收尾结果

- `DELETE /api/dev/clock`：200。
- 删除 `MOCK:qa_full_app_%`：完成；`qa_users=0`、QA orphan pet rows=0。
- QA 后端 18080：已正常停止，端口空闲。
- 8080：执行收尾时同样未监听；QA 没有终止任何预先存在的 8080 进程。
