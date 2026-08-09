# P0_RELEASE_CLOSEOUT

**Feature Freeze 起始：** 2026-08-09
**发布范围：** 现有 Spring Boot 单体后端与 Flutter 客户端
**冻结规则：** 只允许 BUG、一致性、生产基础设施与发布 QA；不新增功能、剧情、页面或 UI 重构。

## 1. 发布门禁

| 门禁 | 状态 | 证据 |
| --- | --- | --- |
| 仓库当前版本无硬编码 Provider Key / 私钥模式 | PASS | `tools/p0-release-closeout.sh` 凭据扫描 |
| 后端 production Profile 安全默认值 | PASS | `ProductionStartupValidatorTest`、真实 production 启停 |
| production 缺少认证密钥时 fail-fast | PASS | 实际 jar 启动被拒绝 |
| production 健康检查与 CORS 限制 | PASS | `/api/health` 返回 UP；未配置 Origin 时无允许头 |
| Flutter production API 配置校验 | PASS | HTTP、loopback、非法环境测试均被拒绝 |
| Android Release 不使用 debug 签名 | PASS | `build.gradle.kts` 只读取外部 `key.properties` |
| Flutter Analyze / Test | PASS | Analyze 0 问题；255 项测试通过 |
| Maven Test / Package | PASS | 305 项测试通过；jar 打包通过 |
| iOS Release 无签名编译 | PASS | `build/ios/iphoneos/Runner.app`，25.9 MB |
| macOS 集成流程与 Release 编译 | PASS | 集成流程 1 项通过；Release app 54.1 MB |
| Android AAB 编译 | BLOCKED (环境) | 当前机器未安装 Android SDK platform/build-tools |
| 最终商店签名产物 | BLOCKED (外部) | 需要真实 API 域名、Android keystore、Apple 发布签名 |

## 2. 本轮发布修复

- 移除 `tools/start-server.sh` 中的硬编码 Provider Key，并恢复与 README 一致的默认 template 模式。
- 新增 `application-production.yml`：关闭开发入口、运行时通知/分析 schema bootstrap 与详细框架错误。
- 新增 production 启动校验：认证密钥不足、Provider 缺 Key、模拟推送、通配 CORS 或开发开关开启时拒绝启动。
- CORS 改为显式 Origin 白名单；本地 Profile 可使用通配，production 默认不开放浏览器跨域。
- Flutter production 启动拒绝 HTTP、localhost、模拟器宿主地址与非法 `APP_ENV`。
- Android Release 移除 debug 签名回退，真实签名仅从 Git 忽略的 `key.properties` 读取。
- 修复 macOS entitlements/签名配置导致集成测试无法启动的问题，并将输入法相关测试操作改为真实可点击入口。
- 新增统一发布 QA 脚本 `tools/p0-release-closeout.sh`，串联凭据扫描、后端测试/打包、Flutter 格式/分析/测试以及 Release 编译。

## 3. 生产配置契约

后端至少需要：

```text
SPRING_PROFILES_ACTIVE=production
VIRTUAL_PET_AUTH_SECRET=<至少 32 字符，由发布环境注入>
DB_URL=<生产 MySQL JDBC URL>
DB_USERNAME=<最小权限账号>
DB_PASSWORD=<由发布环境注入>
```

若启用 Provider，还必须注入 `VIRTUAL_PET_AI_API_KEY`。当前 P0 不承诺生产通知，`PUSH_ENABLED` 和 Dispatcher 必须保持关闭；`LOGGING` 只允许本地模拟。

Flutter 必须使用：

```text
APP_ENV=production
API_BASE_URL=https://<真实生产域名>/api
```

Android 商店构建还需本地 `android/key.properties` 与外部 keystore；两者均不得提交。

## 4. 最终验证结果

- `mvn test`：PASS，305 项，0 failure、0 error、0 skipped。
- `mvn -DskipTests package`：PASS。
- production 无效配置 fail-fast：PASS。
- production 有效配置启动与 `/api/health`：PASS。
- `flutter analyze`：PASS，0 个问题。
- `flutter test`：PASS，255 项测试全部通过。
- `flutter test integration_test/app_flow_test.dart -d macos`：PASS，1 项完整流程通过。
- `flutter build macos --release`：PASS，54.1 MB。
- `flutter build ios --release --no-codesign`：PASS，25.9 MB。
- `flutter build appbundle --release`：未执行完成；Android SDK platform/build-tools 缺失。

## 5. 发布前必须由所有者完成

1. 立即在 Provider 控制台轮换曾出现在 Git 历史中的 Key；当前工作树已经移除，但代码修改不能撤销历史泄露。
2. 提供真实 production API 域名与 TLS，并用该地址重新执行统一发布门禁。
3. 安装并接受 Android SDK 所需许可，提供 release keystore，生成并核验签名 AAB。
4. 使用 Apple 发布证书与 provisioning profile 生成最终签名 archive/IPA。

在以上外部凭据与签名步骤完成前，只能判定为“代码发布门禁完成”，不能宣称商店发布完成。
