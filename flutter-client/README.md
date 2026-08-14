# Virtual AI Pet Flutter Client

这是 VirtualAIPet 的独立 Flutter 客户端，与 `../client-unity` 共用现有 Spring Boot 后端。Flutter 不嵌入 Unity；宠物视觉由 Flutter 原生 AnimationController、Transform、Opacity 与分层 PNG 驱动。

## 运行

```bash
flutter pub get
flutter run \
  --dart-define=APP_ENV=local \
  --dart-define=API_BASE_URL=http://127.0.0.1:8080/api
```

Android 模拟器访问宿主机时使用：

```bash
flutter run -d android \
  --dart-define=APP_ENV=local \
  --dart-define=API_BASE_URL=http://10.0.2.2:8080/api
```

`APP_ENV` 支持 `local`、`dev`、`test`、`production`。只有前三者显示 mock 账号、DevClock、推进时间、Health、日记生成和用量检查。production 不提供这些入口。

## 已迁移能力

- 启动加载、Token 恢复、认证校验与错误重试
- 设备登录，以及仅 local/dev/test 显示的 mock 账号登录/注册
- 统一宠物领养、中文名字、16 字符校验、草稿和防重复提交
- DOG/CAT 原生分层宠物、心情/睡眠/说话状态、眨眼和点击反馈
- 首页自然语言状态、精力/心情、主动消息、pendingDecision 快捷建议
- 首页原地直聊、“正在想……”、回复气泡、失败重试和剩余额度
- 聊天历史、日期分隔、左右气泡、剧情消息卡片和稳定去重
- 今天事件的建议选择与完成结果
- 共同日记列表、空/错/加载态与长文详情
- 安全退出/切换账号并清空用户作用域状态
- Android、iOS、macOS 工程与响应式 Safe Area/键盘布局

## 依赖

| 依赖 | 用途 |
| --- | --- |
| `dio` | REST 请求、超时和拦截器 |
| `go_router` | 认证、领养与业务页面路由 |
| `provider` | 轻量 ChangeNotifier 状态管理 |
| `flutter_secure_storage` | Bearer Token 的 Keychain/Keystore 安全存储 |
| `shared_preferences` | 设备 ID、userNo、petNo、测试账号和名字草稿 |
| `uuid` | 设备标识与聊天 requestId |
| `intl` | 日期分隔与开发日期格式 |

## 验证

```bash
dart format --set-exit-if-changed .
flutter analyze
flutter test
flutter test integration_test/app_flow_test.dart -d macos
flutter build apk --debug
flutter build ios --no-codesign
flutter build macos
```

Production 构建必须显式传入 HTTPS API：

```bash
flutter build ios --release --no-codesign \
  --dart-define=APP_ENV=production \
  --dart-define=API_BASE_URL=https://api.example.com/api
```

Android Release 不再使用 debug 签名。复制 `android/key.properties.example` 为被 Git 忽略的 `android/key.properties`，并配置外部 release keystore 后再生成商店产物；`ALLOW_UNSIGNED_RELEASE=true` 仅用于 CI/本地编译 QA。

仓库级发布门禁：

```bash
P0_RELEASE_API_BASE_URL=https://api.example.com/api ../tools/p0-release-closeout.sh
```

接口对照、架构和当前实测结果见 [`../docs/README.md`](../docs/README.md)。
iOS/Android 的当前构建与签名门禁见 [`../docs/P0_RELEASE_CLOSEOUT.md`](../docs/P0_RELEASE_CLOSEOUT.md)。
