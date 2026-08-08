# iPhone 15 Pro Max（iOS 26）运行步骤

本文针对当前项目和当前这台 Mac。项目代码已支持 iOS、竖屏、Safe Area、本地网络说明和 HTTP 局域网开发服务；当前阻塞是本机 Xcode/平台环境，不是 Flutter 代码。

## 1. 当前缺少的环境

### iPhone 真机必需

1. **先将 macOS 15.3 升级到至少 macOS 15.6**。当前系统是 15.3；Xcode 26 的最低系统要求是 macOS Sequoia 15.6，不能直接在当前系统上完成 iOS 26 工具链安装。
2. **支持 iOS 26 的 Xcode 26.x**。当前 `/Applications/Xcode.app` 为 Xcode 16.4，不能部署到 iOS 26。
3. **iOS 26 Device Support / Platform**。从 Xcode 的 Settings > Components 安装与设备系统匹配的平台。
4. **Apple 签名团队**。免费 Apple ID 的 Personal Team 可用于本机开发安装；长期分发再使用付费开发者账号。
5. **正确的 Command Line Tools 指向**。当前 `xcode-select -p` 指向 `/Library/Developer/CommandLineTools`，需要切到完整 Xcode。
6. **Flutter/Dart 加入 PATH**。Flutter 已在 `/Users/wangqiang/development/flutter`，但 shell PATH 尚未包含它。

### 仅 Android 构建门禁需要

- Android Studio 或 Android SDK（platform-tools、Android 35 platform、build-tools 35.x）；
- 用户亲自执行并接受 `sdkmanager --licenses`；
- 配置 `ANDROID_HOME` 或 `flutter config --android-sdk <路径>`。

CocoaPods 1.17.0、Flutter 3.44.6、Dart 3.12.2、Java、Maven和 MySQL 已存在。

本机已有 Homebrew Android command-line tools，但 `~/Library/Android/sdk` 仍为空。若还要通过 APK 门禁，由你本人交互接受 licenses 后执行：

```bash
mkdir -p "$HOME/Library/Android/sdk"
sdkmanager --sdk_root="$HOME/Library/Android/sdk" \
  "platform-tools" "platforms;android-35" "build-tools;35.0.0"
sdkmanager --sdk_root="$HOME/Library/Android/sdk" --licenses
flutter config --android-sdk "$HOME/Library/Android/sdk"
flutter doctor -v
```

Android SDK 不影响 iPhone 真机运行，只是原任务的 Android APK 构建门禁需要它。

当前 Xcode 16.4 虽包含 iOS 18.5 SDK 文件，但 `simctl` 的 Runtime 列表为空，Xcode 也将 iOS 设备目标标记为“iOS 18.5 is not installed”；它既不能完成当前 Simulator 门禁，也不能支持 iOS 26 真机。不要把“SDK 文件存在”误认为“iOS 平台/Runtime 已可用”。

## 2. 配置 Xcode 和 Flutter

先通过“系统设置 > 通用 > 软件更新”把 macOS 升到 15.6 或更高版本，再安装 Xcode 26.x。安装完成后执行：

```bash
sudo xcode-select --switch /Applications/Xcode.app/Contents/Developer
sudo xcodebuild -runFirstLaunch
```

在 Xcode > Settings > Components 中安装 iOS 26 平台。Apple 的许可协议和 SDK licenses 需要由你本人确认，自动化不会代替接受。

将 Flutter 加入 zsh：

```bash
echo 'export PATH="/Users/wangqiang/development/flutter/bin:$PATH"' >> ~/.zshrc
source ~/.zshrc
flutter doctor -v
```

预期 `flutter doctor -v` 中 Xcode 不再报 runtime/platform 错误。

## 3. 准备 iPhone 15 Pro Max

1. 用数据线连接 iPhone，解锁并在手机上点“信任此电脑”。
2. iPhone 打开“设置 > 隐私与安全性 > 开发者模式”，按提示重启并确认。
3. Xcode 打开 Settings > Accounts，登录 Apple ID。
4. 打开工程：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet/flutter-client
open ios/Runner.xcworkspace
```

5. Xcode 中选择 Runner > Signing & Capabilities：
   - 勾选 Automatically manage signing；
   - Team 选择你的 Personal Team/开发团队；
   - 如 `com.virtualaipet.virtualAiPet` 与他人冲突，改成你账号下唯一 Bundle Identifier。
6. 在 Xcode 顶部设备列表选择这台 iPhone，先运行一次，让 Xcode 完成配对和开发者镜像安装。

项目最低 iOS 版本为 13.0，iOS 26 满足要求；项目已锁定竖屏。

## 4. 启动真实后端

Mac 和 iPhone 必须在同一 Wi-Fi。先获取 Mac 局域网 IP：

```bash
ipconfig getifaddr en0
```

假设输出 `192.168.1.20`，启动服务：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet
./tools/start-server.sh
```

在 Mac 验证：

```bash
curl http://127.0.0.1:8080/api/health
```

预期返回 `status: UP`。首次从 iPhone 访问时允许“本地网络”权限；项目已配置 `NSLocalNetworkUsageDescription` 和 `NSAllowsLocalNetworking`。

## 5. 从 Flutter 启动真机

另开终端：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet/flutter-client
flutter pub get
flutter devices
```

找到 iPhone 对应的 `<device-id>` 后执行，API 地址必须使用 Mac 局域网 IP，不能写 `127.0.0.1`：

```bash
flutter run -d <device-id> \
  --dart-define=APP_ENV=local \
  --dart-define=API_BASE_URL=http://192.168.1.20:8080/api
```

如果只需要 production UI，使用正式 HTTPS 后端并把 `APP_ENV` 改为 `production`；local/dev 测试账号入口不会在 production 出现。

## 6. 构建检查

安装好 iOS 26 平台后先执行无需真机签名的 Simulator 门禁：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet/flutter-client
flutter build ios --simulator --debug
```

然后连接真机执行：

```bash
flutter build ios --debug --no-codesign
flutter run -d <device-id> \
  --dart-define=APP_ENV=local \
  --dart-define=API_BASE_URL=http://<Mac局域网IP>:8080/api
```

真机安装仍由 Xcode/Flutter 使用你选择的 Team 完成签名；`--no-codesign` 只用于确认 Dart/原生代码可编译。

## 7. 常见问题

- **`iOS xx.x is not installed`**：Xcode > Settings > Components 安装匹配平台，或升级到支持设备系统的 Xcode。
- **设备不在 `flutter devices`**：解锁手机、重新信任、打开开发者模式，并在 Xcode Devices and Simulators 中等待配对完成。
- **签名错误**：选择正确 Team，换成唯一 Bundle Identifier，确认 Apple ID 会话有效。
- **手机无法连接 8080**：确认同一 Wi-Fi、Mac 防火墙允许 Java、API 地址使用 Mac 局域网 IP，并从手机 Safari 访问 `http://<MacIP>:8080/api/health` 测试。
- **接口返回 401**：服务重启会使临时 local Token 失效，退出后重新登录即可。
- **公司 Wi-Fi 隔离设备**：改用个人热点或允许客户端互访的局域网。
