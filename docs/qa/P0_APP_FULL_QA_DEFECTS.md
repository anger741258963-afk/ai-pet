# P0-APP-FULL-QA 缺陷清单

| ID | 等级 | 状态 | 描述 | 处理 |
|---|---|---|---|---|
| QA-001 | P1 | FIXED | 关系记忆成长里程碑使用 `pet_memory.id` 跳共同回忆详情，目标不存在时 404。 | 关系事实不再提供 shared-memory 跳转 id，并新增后端回归测试。 |
| QA-002 | P1（local QA） | FIXED | Mock 密码认证把仅密码摘要放入唯一 `device_id`，不同账号同密码抛 500。 | key 改为摘要加账号，并将并发重复注册映射 409。 |
| QA-003 | Gate blocker | OPEN | 全量真实 D01-D04、越权、并发、清理及 iOS 黑盒尚未完成。 | 继续执行，不得发布。 |
| QA-004 | P1 | FIXED | Xcode Scheme PreAction 每次调用脚本把 Generated.xcconfig 改回 8080，覆盖 `flutter run` 的 Dart defines。 | 移除自动 PreAction；手动 Xcode 启动仍可显式执行准备脚本。运行时已验证 18080。 |

不存在“未实现但通过”的功能：手机号/微信/Apple 登录、完整账号治理、语音/图片/文件/社交/多宠物、照片和外观 DIY、Rive 未支持触摸均为 `NOT_IMPLEMENTED`。
