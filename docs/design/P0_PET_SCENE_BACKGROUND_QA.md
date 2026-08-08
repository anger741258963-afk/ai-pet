# P0 宠物场景背景 QA

## 自动验证

| Check | Evidence | Result |
| --- | --- | --- |
| 12 资源、未知 family/time/version fallback | `scene_asset_registry_test.dart`，含 bundle load | PASS |
| DTO 解析结构 | `api_models_test.dart` | PASS |
| 3:2、小屏、最大宽度、气泡不在宠物中心、缺图 fallback | `scene_rendering_test.dart` | PASS |
| Debug 路由及场景/表现/尺寸控制 | `scene_rendering_test.dart` | PASS |
| 地点优先级、可信地点、全部时间边界、IANA 时区、DevClock、DTO version | `PetSceneResolverTest` | PASS |
| Java 全量 | `mvn test` | PASS — 224 tests, 0 failure/error/skip |
| Flutter 全量 | `dart format --set-exit-if-changed . && flutter analyze && flutter test` | PASS — format unchanged, analyze clean, 176 tests passed |

2026-07-20 以当前编译代码启动 local profile 后，真实 MySQL 测试宠物的状态接口返回 `location=LAKE_HOUSE`、`action=IDLE`、`status=PREPARING_OUTING` 与 `scene={family:LAKE_HOUSE,timePeriod:NIGHT,version:1}`，且没有资源 URL。

## 模拟器与设备矩阵

以下文件均位于 `docs/qa/p0-pet-scene-background/`。

| Target | Required cases | Status / evidence |
| --- | --- | --- |
| iPhone 16e 模拟器（320dp 预览） | 小屋白天/夜晚、树林黄昏、睡觉角落夜晚 | PASS — `iphone-16e-lake-house-day.png`、`iphone-16e-lake-house-night.png`、`iphone-16e-mist-forest-sunset.png`、`iphone-16e-sleep-corner-night.png` |
| iPhone 16 Pro Max 模拟器（430dp 预览） | 上述四个场景 | PASS — `iphone-16-pro-max-lake-house-day.png`、`iphone-16-pro-max-lake-house-night.png`、`iphone-16-pro-max-mist-forest-sunset.png`、`iphone-16-pro-max-sleep-corner-night.png` |
| iPad Pro 11-inch (M4) 模拟器 | 至少一个场景 | PASS — `ipad-pro-11-mist-forest-sunset.png` |
| Android 360dp / 大屏 | 小屋、树林、睡觉角落 | `BLOCKED_BY_ANDROID_ENVIRONMENT`: `flutter doctor` 找不到 Android SDK |
| 真实 iPhone 首页 | 当前真实状态 | `BLOCKED_BY_PHYSICAL_DEVICE_UNAVAILABLE`: 当前没有实体 iPhone 连接 |

不得把 iOS 模拟器写成 Android 或实体设备验收。Rive 为真实 bundled asset，背景为真实本地 WebP；没有使用 Mock 场景完成验收。

## 未解决项与风险

`pet.riv` 的 Catbot artboard 自带深色背景，按任务约束未修改；截图验收需同时检查落点和该资源本身的遮挡感。改造前安装包/内存/首显基线不在工作区，故未伪造性能改善数字；当前可归因 WebP 载荷为 3.09 MB，运行时只预加载当前 family 的下一时间段。
