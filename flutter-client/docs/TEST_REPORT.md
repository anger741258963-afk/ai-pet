# Flutter 验证报告

验证日期：2026-08-02

## 结论

宠物运行时视觉已从 Rive 迁移为 Flutter 原生分层动画。DOG/CAT 资源均打包在项目内，业务调用已切换到 `PetAnimationController`，运行时依赖和加载路径已清理。

## 本次验证

| 检查 | 真实结果 |
| --- | --- |
| `flutter pub get` | PASS，Rive 相关包已从依赖解析中移除 |
| `dart format lib test` | PASS |
| `flutter analyze --no-pub` | PASS，`No issues found` |
| `flutter test --no-pub` | PASS，204/204 |
| iPhone 16 Pro 模拟器启动 | PASS，Debug 构建和 App 启动成功 |
| DOG 分层视觉 | PASS，Idle、Happy、Sad、Sleep、Talking 截图核对 |
| CAT 分层视觉 | PASS，Idle 截图核对；无 `mouth_sad` 回退由 Widget 测试覆盖 |
| Blink / Tap | PASS，one-shot 控制信号、睡眠抑制和销毁生命周期由自动化测试覆盖 |

模拟器启动时本地 Java 服务未运行，`127.0.0.1:8080` 返回 connection refused；该外部状态不影响宠物资源加载、原生动画渲染或本轮 Flutter 自动化结果。

旧 `assets/models/pet.riv` 文件仅作为历史资源保留，未在 `pubspec.yaml` 注册，源码和测试均不再加载它。
