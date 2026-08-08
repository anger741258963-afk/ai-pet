# iPhone 15 Pro Max（iOS 26）真机运行

## 本机现状

2026-07-16 实测：

- macOS 15.3；需要先升级。所需版本取决于手机的 iOS 26 小版本：Xcode 26.0-26.3 可从 macOS Sequoia 15.6 运行，Xcode 26.4.1 及更新版本要求 macOS Tahoe 26.2 或更高版本。
- `/Applications/Xcode.app` 是 Xcode 16.4，只带 iOS 18.5 SDK，不能用于 iOS 26 开发调试。
- `xcode-select` 当前指向 `/Library/Developer/CommandLineTools`，升级 Xcode 后需要切换。
- Flutter 3.44.6 已安装在 `/Users/wangqiang/development/flutter`，但尚未加入 PATH。
- CocoaPods 1.17.0 已安装。
- OpenJDK 21、Maven 3.9、MySQL 8.0 和 `ai_pet` 数据库已就绪；本轮已实测本机名和 Bonjour 地址的 `/api/health` 均返回 `UP`。
- 项目的 Bundle ID 是 `com.virtualaipet.virtualAiPet`，Keychain entitlement 与本地网络用途说明已配置。

因此，iPhone 目标当前只缺匹配手机系统的 macOS/Xcode/iOS Platform，以及你本人在 Xcode 中完成 Apple ID、Team 和设备签名。Flutter、CocoaPods 与本地后端依赖无需重装；Android SDK 不参与 iPhone 构建。

Apple 的版本对照见 [Xcode Support](https://developer.apple.com/support/xcode)，Flutter 的标准流程见 [Set up iOS development](https://docs.flutter.dev/platform-integration/ios/setup)。

## 一次性准备

1. 先在 iPhone 的“设置 → 通用 → 关于本机”确认完整的 iOS 版本，再按 Apple 支持表选择 Xcode 和 macOS：

   - iOS 26.0：Xcode 26.0.1，macOS Sequoia 15.6 或更高版本。
   - iOS 26.1：Xcode 26.1.1，macOS Sequoia 15.6 或更高版本。
   - iOS 26.2：Xcode 26.2/26.3，macOS Sequoia 15.6 或更高版本。
   - iOS 26.4/26.5：Xcode 26.4.1/26.5/26.6，需要 macOS Tahoe 26.2 或更高版本。

   原则是 Xcode 的 Device Support 必须覆盖手机系统；若手机小版本更新，以 Apple 的最新表格为准。

2. 执行以下命令。Xcode 和 Android 等许可必须由你本人阅读并接受：

```bash
sudo xcode-select --switch /Applications/Xcode.app/Contents/Developer
sudo xcodebuild -runFirstLaunch
sudo xcodebuild -license
xcodebuild -downloadPlatform iOS
```

3. 将 Flutter 加入当前 shell：

```bash
echo 'export PATH="/Users/wangqiang/development/flutter/bin:$PATH"' >> ~/.zshrc
source ~/.zshrc
flutter doctor -v
```

`flutter doctor -v` 的 Xcode、CocoaPods 和 Connected device 三项应为通过。Android SDK 与 iPhone 真机运行无关。

4. 用 USB-C 连接 iPhone，手机上选择“信任此电脑”；进入“设置 → 隐私与安全性 → 开发者模式”，启用后按提示重启。

5. 打开签名配置：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet/flutter-client
open ios/Runner.xcworkspace
```

在 Xcode 的 `Runner → Signing & Capabilities` 中勾选 Automatically manage signing，选择你的 Team。仅在个人手机测试时可使用免费的 Apple Developer 账号；若 Bundle ID 已被占用，将 `com.virtualaipet.virtualAiPet` 改为自己账号下唯一的 ID。保持 Keychain Sharing 能力存在。

## 让手机访问本机后端

手机不能使用 `127.0.0.1` 访问 Mac。让 Mac 与 iPhone 处于同一 Wi-Fi，启动服务端并验证 Bonjour 主机名：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home \
  VIRTUAL_PET_AI_MODE=template \
  ./tools/start-server.sh
```

保留上面的终端窗口，再开一个终端验证：

```bash
curl http://RendeMacBook-Air.local:8080/api/health
```

若 macOS 防火墙询问，允许 Java 接收入站连接。项目已声明 iOS 本地网络用途和 ATS local-network 例外；首次启动时允许“查找并连接到本地网络上的设备”。生产环境应改用 HTTPS API 域名。

## 启动到真机

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet/flutter-client
flutter pub get
flutter devices
flutter run -d <flutter devices 中的 iPhone 设备 ID> \
  --dart-define=APP_ENV=local \
  --dart-define=API_BASE_URL=http://RendeMacBook-Air.local:8080/api
```

首次安装可能要求在 iPhone 的“设置 → 通用 → VPN 与设备管理”中信任开发者。以后可以无线调试，但第一次建议使用 USB-C 完成配对和签名。

## 常见失败定位

- `Developer Mode disabled`：在 iPhone 开启开发者模式并重启。
- `No profiles for ... were found`：Xcode 中选择 Team、启用自动签名，并确保 Bundle ID 唯一。
- `device support files` 或手机未被识别：当前 Xcode 不支持手机的 iOS 26.x，更新 Xcode；必要时同时升级 macOS。
- `SocketException` / 健康检查失败：不要使用 `127.0.0.1`；检查同一 Wi-Fi、Bonjour 主机名、防火墙和服务端端口。
- Rive 模型不显示：执行 `flutter clean && flutter pub get` 后重跑；应用会先降级为宠物图标，不会阻断业务。
