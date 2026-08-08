# P0-FLUTTER-COMMERCIAL-UI 执行记录

**执行日期：** 2026-07-17  
**代码状态：** IMPLEMENTATION COMPLETE  
**总体验收状态：** NOT PASS（代码、测试和真实接口已通过；iOS/Android 构建环境门禁未通过）  
**视觉基准：** [`PRODUCT_COMMERCIAL_PROTOTYPE.png`](design/PRODUCT_COMMERCIAL_PROTOTYPE.png)

> 本文中的 `NOT PASS` 只表示任务规定的两项构建门禁尚未满足，不表示 Flutter 迁移未实现。当前剩余阻塞均为本机 SDK/运行时环境，详见“构建门禁”。

## 1. 开始前代码审计

| 审计项 | 当前事实 |
| --- | --- |
| Flutter 工程 | `/Users/wangqiang/Documents/projects/VirtualAIPet/flutter-client` |
| Flutter / Dart | Flutter 3.44.6 stable；Dart 3.12.2 |
| 路由 | `go_router 17.3.0`；认证/领养守卫 + `StatefulShellRoute.indexedStack` 四栏主框架 |
| 状态管理 | `provider 6.1.5+1`；Auth、Bootstrap、Onboarding、Pet、Home、Chat、Diary、Event、Rive 分离的 `ChangeNotifier` |
| 网络 | `dio 5.10.0`；`Page -> State -> PetGateway -> PetApi -> ApiClient` |
| 本地存储 | `flutter_secure_storage` 保存 Bearer Token；`shared_preferences` 保存非敏感引导和会话标识 |
| Token 生命周期 | 请求自动附带 Bearer Token；401 清理认证；切换用户清理宠物、聊天、日记和引导状态 |
| 主题/字体 | 奶油、暖白、浅紫 Design Tokens；使用系统中文字体回退，不打包来源不明字体 |
| Rive | `flutter-client/assets/models/pet.riv`，SHA-256 `9841daec7828567c277423a1631f998b3c0cac5f951a5407cfb0e480191a6e32` |
| Unity 基准 | 登录、领养、首页、聊天、事件、日记及其真实接口/DTO 保留；没有删除 Unity，也没有修改 ThirdParty |
| 后端 | 继续使用现有 Spring Boot + MySQL；新增能力保持 Unity 旧请求/构造器兼容 |

### 1.1 统一宠物与 Unity 兼容边界

用户最终要求取消猫狗选择，Flutter 现只展示一位统一宠物，不再显示“猫咪/小狗”入口。Rive 文件已从：

`/Users/wangqiang/Downloads/12335-23415-robocat-expressive-faces-interactive-fun.riv`

复制到：

`flutter-client/assets/models/pet.riv`

Unity 和当前服务端领养契约仍要求 `species` 字段，因此 Flutter 在 Repository 边界内部发送兼容值 `CAT`；该值不作为产品选项或宠物身份展示。事实问答也改为“虚拟宠物伙伴”，不再向 Flutter 用户宣称猫或狗。没有改数据库枚举、Unity 请求或 D01-D04 语义。

### 1.2 Rive 真实能力

以下名称由 `rive 0.14.9` 实际解码测试获得，不依据文件名猜测：

| 类型 | 真实名称/数量 |
| --- | --- |
| Artboard | `Catbot`（1） |
| Animation | `Loop`、`Face Idle`、`Face to no internet`、`Face to error`、`Face to download`、`Face to chat`、`Download 100`、`Download 0`、`Reset`（9） |
| State Machine | `State Machine`（1） |
| Boolean Input | `No Internet`、`Error`、`Chat` |
| Number Input | `Download` |
| Trigger Input | `Reset` |

`PetVisualState -> PetVisualController -> RivePetAdapter` 集中管理状态。`thinking/talking` 使用 `Chat`，`sad` 使用 `Error`，`happy/idle` 使用 `Reset`，`sleeping/outing` 使用真实 idle 状态配合 Flutter 外层透明度/位移动效。页面没有直接写 Rive Input 名称。Rive 失败时退回静态 Material 图标，不阻断业务。

## 2. 实际页面与路由

原型规定的 16 类页面已全部实现：

| # | 页面 | 路由 | 数据边界 |
| --- | --- | --- | --- |
| 1 | 启动页 | `/splash` | 本地配置、Rive、认证和宠物恢复 |
| 2 | 登录/注册 | `/auth`、`/auth/local` | 真实 device auth；local/dev mock auth；未接方式禁用 |
| 3 | 新手领养 | `/onboarding/pet`、`/profile`、`/first-chat`、`/first-memory` | 真实 adopt/reply/first-memory；引导进度可恢复 |
| 4 | 宠物首页 | `/home` | pet/state/progress/message/event/chat/diary |
| 5 | 聊天页 | `/chat` | 真实 reply/history、去重、逐字、失败原地重试 |
| 6 | 共同日记 | `/diary` | 真实列表、创建时间、服务端已读状态、按宠物持久化收藏、刷新、分页、空错态 |
| 7 | 日记详情 | `/diary/:date` | 真实详情；分享卡片结构，系统分享待接入 |
| 8 | 宠物成长 | `/growth` | progress/事件/日记；关系阶段由集中映射器计算 |
| 9 | 个人中心 | `/profile` | 真实用户/宠物；重命名调用真实 PATCH 接口 |
| 10 | 会员中心 | `/membership` | Preview 配置，不写真实资产 |
| 11 | 权益对比 | `/membership/compare` | 与会员页共用同一权益配置 |
| 12 | 商店 | `/store` | 独立 Preview Repository，不伪造购买 |
| 13 | 宠物互动 | `/interaction` | 真实 Rive + 轻触/拖动/长按状态框架 |
| 14 | 语音聊天 | `/voice-chat` | Preview；RTC/计时/权限不伪造 |
| 15 | 事件通知 | `/events/notification/:id` | 真实事件与状态 |
| 16 | 事件详情 | `/events/:id` | 只提交服务端返回的 optionId，提交防重 |

辅助路由还包括 `/today`、`/settings`、隐私/协议页，以及旧 Unity/早期 Flutter 路由重定向。四个主入口为首页、聊天、日记、我的；IndexedStack 保持页面状态。

## 3. 新增复用层

- Design Tokens：颜色、间距、圆角、阴影、字号和动效时长集中在 `app_theme.dart`。
- 复用组件：`AppScaffold`、`PrimaryButton`、`SecondaryButton`、`AppCard`、`EmptyState`、`ErrorState`、`LoadingState`、`PetStatusChip`、`SectionHeader`、`PetAvatar`、`PetRiveView`、`DiaryCard`、`EventCard`、`QuickQuestionChip`、`MessageBubble`、`MembershipCard`、`ProductCard`。
- 路由守卫：启动、登录、未领养、引导恢复、深链目标恢复统一处理。
- 商业 Preview：会员、商店、语音独立于真实用户/宠物状态，不会写 MySQL。

## 4. 后端复用与兼容修改

真实页面继续复用认证、宠物、状态、进度、聊天、历史、事件、日记、AI 状态/用量接口。本轮增加：

- `PATCH /api/pets/{petNo}`：宠物重命名，继续依赖 Bearer 当前用户 + petNo 权限检查。
- `POST /api/pets/{petNo}/diaries/first-memory`：幂等创建/读取《我们认识的第一天》。
- `AdoptRequest.personality` 和 `PetView.personality/createdAt`：保留旧构造器和旧请求兼容。
- 事件详情和日记详情新增兼容的结构化展示字段：后端只从已落库快照提取当前阶段、自然语言地点、用户建议、宠物选择、事件结果、关系增量、NPC 变化和新增事实；未知代码不返回给 Flutter。
- CORS 预检不再进入 Bearer 校验；允许 Web 联调需要的 `PATCH`。实际请求仍强制认证。

规则和 MySQL 继续决定世界事实；Flutter 不写剧情阶段、结果、NPC 关系或永久记忆。

## 5. 真机尺寸与真实 MySQL 验证

在 430×932（iPhone 15 Pro Max 逻辑尺寸级别）完成真实 Rive、真实字体和真实后端联调：

1. local/dev 账号注册和登录；
2. 统一宠物引导、取名、性格和真实领养；
3. 真实聊天、Rive 状态切换和历史加载；
4. 幂等首份共同回忆，标题为《我们认识的第一天》；
5. 首页、聊天、日记、个人中心四栏导航；
6. CORS 预检返回 200，`/api/health` 返回 `UP`；
7. REST 全链路另行覆盖 auth、adopt、personality、state、progress、chat、history、first-memory、diary、rename、event、cleanup；
8. 验收账号及其宠物已清理，查询剩余数量为 0。
9. `CLEANUP=1 ./tools/s12-daily-diary-smoke.sh` 使用真实 MySQL 验证事件/日记结构化展示字段、自然文案、内部事实/地点代码不外泄、日记读取后 `is_read` 落库，并清理测试数据。

截图：

- [`统一宠物引导`](screenshots/flutter-onboarding-pet-430x932.png)
- [`首页`](screenshots/flutter-home-430x932.png)
- [`聊天`](screenshots/flutter-chat-430x932.png)
- [`日记`](screenshots/flutter-diary-430x932.png)
- [`个人中心`](screenshots/flutter-profile-430x932.png)
- [`原型/实现同屏对照`](design/PRODUCT_COMMERCIAL_HOME_COMPARISON.png)

视觉对照记录见 [`design-qa.md`](../design-qa.md)。

## 6. 测试结果

| 命令 | 结果 |
| --- | --- |
| `dart format .` | PASS，67 files |
| `flutter analyze` | PASS，No issues found |
| `flutter test` | PASS，37 tests |
| `mvn test` | PASS，90 tests，0 failures，0 errors，0 skipped |
| `CLEANUP=1 ./tools/s12-daily-diary-smoke.sh` | PASS，真实 MySQL template mode |
| Rive Web 可访问性复查 | PASS，启用 accessibility 后无新增 error/warn |

覆盖包括启动路由、Token、未登录/未领养守卫、引导恢复、四栏状态保持、16 类页面渲染、关系/Rive 映射、缺失 Input 回退、聊天状态/防重/重试、旧账号异步请求隔离、首页局部失败降级、会员一致性、Preview 隔离、事件防重、响应式页面和完整领养业务流。

## 7. 构建门禁

| 命令 | 实际结果 |
| --- | --- |
| `flutter build ios --simulator --debug` | FAIL：Xcode 16.4 的 CoreSimulator Runtime 为空，找不到 `generic iOS Simulator`，并报告 iOS 18.5 platform 未安装 |
| `flutter build apk --debug` | FAIL：`No Android SDK found` |
| `flutter build web --release` | 不属于本轮目标；工程未创建 Web 平台壳，FAIL：`project is not configured for the web`。调试 Web Server 可运行并已用于视觉联调 |

`flutter doctor -v` 的当前缺口：

- Flutter/Dart 已安装但未加入 shell `PATH`；
- macOS 为 15.3；Xcode 26 要求至少 macOS 15.6，必须先升级系统；
- Xcode 为 16.4，无法支持 iOS 26，且本机无 Simulator runtime；当前 `xcode-select` 还指向 CommandLineTools；
- CocoaPods 1.17.0 已安装；
- Android SDK 未配置，SDK licenses 尚未由用户接受；
- 当前未连接 iPhone，只有 macOS 和 Chrome 设备。

因此按任务明文规则，本阶段不能标记 `P0-FLUTTER-COMMERCIAL-UI：PASS`。iPhone 15 Pro Max / iOS 26 环境安装与运行步骤见 [`IOS_DEVICE_RUN.md`](IOS_DEVICE_RUN.md)。

## 8. 未完成项与风险

- **代码迁移未完成项：无。** 16 类页面、路由、核心导航、统一宠物和真实业务链路已实现。
- **验收门禁未完成项：** 安装支持 iOS 26 的 Xcode/平台后重跑 iOS build；安装并接受 Android SDK licenses 后重跑 APK build。
- 支付、真实语音 RTC、商品后台、系统分享插件按任务要求保持 Preview/待接入，没有伪造成功。
- 正式发布前仍需法务替换协议正文并配置正式 Apple/Google 签名与商品。
