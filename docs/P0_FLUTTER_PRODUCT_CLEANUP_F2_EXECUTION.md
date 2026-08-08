# P0-FLUTTER-PRODUCT-CLEANUP-F2 执行记录

**日期：** 2026-07-18  
**状态：** PASS

## 1. 结论

本轮完成 Flutter 产品范围收缩、正式数据治理、二级导航统一、首页与个人中心重构，以及服务端日记收藏持久化。底部导航现在只属于“首页、聊天、日记、我的”四个一级页面；所有业务二级页面都由根导航器打开，提供可用返回键和深链 fallback，不再显示或选中底部 Tab。

收藏不再写入 `SharedPreferences`。服务端新增 MySQL 收藏关系表和鉴权接口，日记列表、收藏列表、日记详情使用同一份服务端收藏事实。真实 Spring Boot + MySQL 冒烟已验证收藏/取消收藏幂等、跨账号隔离和宠物改名持久化。

## 2. 移除与保留范围

### 已移除

- “我的”中的会员中心、宠物商店、语音聊天预览、历史记录、免费版/VIP 状态和相关商业预览卡片。
- 会员、商店、语音预览路由、页面、配置和本地预览仓库。
- 首页右上角通知、个人中心重复入口。
- 首页“最近发生的事”和重复的共同日记卡片。
- 首页无待处理事件时的占位事件卡。
- 正式流程固定昵称“湖边旅人”和领养登录时自动提交该昵称的行为。
- Flutter 正式流程的 `first-memory` 调用；读取日记列表或详情不再自动生成日记。
- 基于 `AppPreferences` 的本地收藏及 `favorites=true` 日记 Tab 变体。

### “我的”最终菜单

1. 成长记录
2. 宠物记忆（开发中，只展示诚实状态）
3. 我的收藏
4. 消息与通知（开发中，只展示诚实状态）
5. 数据与隐私
6. 账号设置
7. 关于 VirtualAIPet
8. 退出登录

顶部用户区域只展示真实昵称；昵称缺失时显示中性“你好”。宠物卡展示后端宠物名称、性格和由真实 `createdAt` 计算的陪伴天数，并进入真实编辑页面。

## 3. 首页最终结构

1. 简洁标题与真实宠物状态。
2. 统一 `PetRiveView` 宠物主体，作为页面视觉中心。
3. “今天想对你说”：优先展示服务端主动消息；缺失时使用明确的产品空态文案，不伪造宠物经历。
4. 当前事件：仅在服务端返回 `pendingDecision` 时展示。
5. 快捷聊天输入框。

聊天页继续使用真实历史、回复和服务端状态；剩余额度仅在真实值小于等于 5 时提示，不展示“免费版”等套餐语义。

## 4. Mock 数据审计

| 项目 | 原状态 | 处理结果 |
|---|---|---|
| 用户昵称 | 正式登录/资料缺失时固定“湖边旅人” | 删除；空值不写库，客户端显示中性“你好” |
| 宠物名称、性格、创建时间 | 部分页面使用展示常量 | 统一读取 `PetView`；编辑走后端 `PATCH` |
| 日记 | 列表读取时可能回填生成，详情缺失时也可能生成 | 改为纯读取；没有数据库行就返回空列表或 404 |
| 收藏 | `SharedPreferences` 本地集合 | 删除；改为 MySQL `pet_diary_favorite` 与鉴权 API |
| 会员/商店/语音 | 本地 Preview 页面与静态商品数据 | 页面、路由、服务和组件全部删除 |
| 最近发生的事 | 首页重复展示已有事件/日记信息 | 整块删除 |
| 宠物记忆、通知 | 无正式列表接口 | 保留菜单并标注“开发中”，页面明确不展示演示数据 |
| 本地账号密码登录 | 本地开发 profile 的调试认证能力 | 保留；后端仅在显式开启配置时注册，不作为正式展示数据 |
| `test/support/FakePetGateway` | Widget/状态测试夹具 | 保留在 `test/`，不会进入正式构建 |

允许保留的静态内容仅包括按钮标签、页面说明、法律占位说明、空状态说明、聊天建议问题和状态映射文案；它们不声称是用户、宠物或世界事实。

## 5. 真实数据来源与空状态

| 内容 | 真实来源 | 缺失处理 |
|---|---|---|
| 用户 | `/api/auth/device` 返回的 `UserView` | 昵称空时显示“你好”，不显示固定用户 |
| 宠物资料 | `GET /api/pets/{petNo}` | 显示加载失败和重试，不填固定宠物 |
| 宠物编辑 | `PATCH /api/pets/{petNo}` | 保存失败保留输入并提示；成功刷新共享 `PetState` |
| 状态/成长/事件 | `/state`、`/progress`、`/events/today` | 模块级错误或隐藏无待办事件 |
| 聊天 | `/replies`、`/chat-history`、`/ai-usage` | 显示真实空历史/失败，不伪造回复 |
| 共同日记 | `/diaries`、`/diaries/{date}` | 空列表展示“还没有共同日记”；详情缺失返回 404 |
| 收藏 | `/diaries/favorites`、`PUT/DELETE .../favorite` | 显示“你还没有收藏共同日记”；失败保持上次服务端确认状态 |

收藏写入只在服务端确认成功后更新客户端；重复点击期间禁止同一日记再次提交。收藏或取消收藏会同步更新普通列表、收藏列表和当前详情，失败不会制造乐观成功状态。

## 6. 二级页面导航清单

四个一级页面 `/home`、`/chat`、`/diary`、`/profile` 位于 `StatefulShellRoute` 中并显示底部导航。

以下业务页面在根导航器中打开，均使用统一 `SecondaryPageScaffold`、深色状态栏图标、安全区、有效返回按钮和 fallback，且不显示底部导航：

- `/diary/:date`
- `/profile/favorites`
- `/profile/pet/edit`
- `/profile/memories`
- `/profile/notifications`
- `/profile/privacy`
- `/profile/account`
- `/profile/about`
- `/growth`
- `/interaction`
- `/events/notification/:id`
- `/events/:id`
- `/today`
- `/settings`
- `/legal/privacy`
- `/legal/terms`

“我的收藏”此前位于日记 StatefulShell 分支并通过 `favorites=true` 复用一级日记页，因此底部导航仍显示且“我的”语义混乱。现在它是独立根路由：正常进入时 `pop` 返回“我的”，深链无上级栈时 fallback 到 `/profile`。

## 7. Rive、视觉与日期

- 资源：`flutter-client/assets/models/pet.riv`，373 KB，SHA-256 `9841daec7828567c277423a1631f998b3c0cac5f951a5407cfb0e480191a6e32`。
- 审计结果：artboard 为 `Catbot`，包含 9 个 animation、1 个 state machine。黑色方形来自用户指定 `.riv` 的 artboard 内容，不是 Flutter `Container` 生成。
- 处理：共享 `PetRiveView` 使用深色径向渐变、统一圆角/边框/内边距和裁切，并保持 `Fit.contain`，不篡改模型和状态机。
- 首页、个人中心、日记相关页面复用统一宠物视觉组件。
- 卡片阴影和悬浮阴影已减轻；收藏页顶部间距压缩；列表底部由 Scaffold/SafeArea 留出空间，小屏可滚动至最后操作项而不被底栏遮挡。
- 中文日期统一由 `AppDateFormatter` 输出 24 小时制，例如 `2026年7月18日 21:05`；不显示英文 AM/PM。

## 8. 服务端实现

- 新表 `pet_diary_favorite`：`pet_id + diary_id` 唯一键，外键级联，`INSERT IGNORE`/`DELETE` 保证收藏和取消收藏幂等。
- `GET /api/pets/{petNo}/diaries/favorites`：只通过收藏关系 join 返回已收藏日记。
- `PUT /api/pets/{petNo}/diaries/{date}/favorite`：收藏。
- `DELETE /api/pets/{petNo}/diaries/{date}/favorite`：取消收藏。
- 普通列表和详情返回 `favorite` 字段。
- 所有收藏读写及宠物改名在 Controller 边界先执行 `OwnedPetResolver`，跨账号返回 403。
- 日记列表和详情改为读取既有数据库事实，不因 GET 自动生成。

## 9. 实际修改文件

### Flutter 正式代码

- `flutter-client/lib/app.dart`
- `flutter-client/lib/core/api/api_client.dart`
- `flutter-client/lib/core/api/pet_api.dart`
- `flutter-client/lib/core/api/pet_gateway.dart`
- `flutter-client/lib/core/theme/app_theme.dart`
- `flutter-client/lib/core/widgets/app_components.dart`
- `flutter-client/lib/core/widgets/common_widgets.dart`
- `flutter-client/lib/features/bootstrap/bootstrap_state.dart`
- `flutter-client/lib/features/chat/chat_page.dart`
- `flutter-client/lib/features/diary/diary_pages.dart`
- `flutter-client/lib/features/diary/diary_state.dart`
- `flutter-client/lib/features/home/home_page.dart`
- `flutter-client/lib/features/onboarding/onboarding_pages.dart`
- `flutter-client/lib/features/profile/profile_page.dart`
- `flutter-client/lib/features/profile/profile_secondary_pages.dart`
- `flutter-client/lib/models/api_models.dart`
- `flutter-client/lib/services/app_services.dart`

删除了 `features/membership`、`features/store`、`features/voice_chat` 下的正式预览实现，以及对应商业卡片组件。

### 服务端与数据库

- `server-java/src/main/java/com/virtualaipet/api/ApiModels.java`
- `server-java/src/main/java/com/virtualaipet/api/PetController.java`
- `server-java/src/main/java/com/virtualaipet/config/DiaryFavoriteSchemaInitializer.java`
- `server-java/src/main/java/com/virtualaipet/diary/DailyDiaryService.java`
- `server-java/src/main/java/com/virtualaipet/diary/DiaryFavoriteService.java`
- `server-java/src/main/java/com/virtualaipet/service/PetService.java`
- `docs/ddl.sql`

### 测试与验收

- `flutter-client/test/core/commercial_architecture_test.dart`
- `flutter-client/test/core/diary_state_test.dart`
- `flutter-client/test/models/api_models_test.dart`
- `flutter-client/test/support/fake_pet_gateway.dart`
- `flutter-client/test/widgets/commercial_pages_test.dart`
- `flutter-client/test/widgets/diary_pages_test.dart`
- `flutter-client/test/widgets/home_page_test.dart`
- `flutter-client/test/widgets/profile_page_test.dart`
- `server-java/src/test/java/com/virtualaipet/api/CommercialPetApiModelsTest.java`
- `server-java/src/test/java/com/virtualaipet/auth/OwnedPetResolverTest.java`
- `server-java/src/test/java/com/virtualaipet/diary/DailyDiaryReadServiceTest.java`
- `server-java/src/test/java/com/virtualaipet/diary/DiaryFavoriteServiceTest.java`
- `tools/p0-flutter-product-cleanup-f2-smoke.sh`

## 10. 验证结果

| 命令 | 结果 |
|---|---|
| `flutter pub get` | PASS |
| `dart format --output=none --set-exit-if-changed lib test` | PASS，66 文件，0 变更 |
| `flutter analyze` | PASS，0 issues |
| `flutter test` | PASS，最终全量 57 tests，0 failure |
| `mvn test` | PASS，103 tests，0 failure |
| `CLEANUP=1 ./tools/p0-flutter-product-cleanup-f2-smoke.sh` | PASS，真实 Spring Boot + MySQL |

真实数据库冒烟覆盖：空列表读取不生成日记、收藏列表初始为空、收藏/取消收藏重复请求幂等、数据库唯一行、列表/详情状态同步、跨账号读取和写入 403、宠物改名持久化、性格和创建时间仍来自后端。退出时验收账号和收藏行均为 0，8080 测试进程已停止。

## 11. 尚未解决的问题

- 宠物记忆列表和消息通知设置尚无正式服务端接口，因此本轮只提供明确“开发中”页面，不展示假数据。
- 隐私政策和用户协议仍是产品占位说明，正式发布前需法务文本。
- 用户指定 Rive 文件自身含黑色 artboard；本轮按要求不创建新 Rive，通过统一视觉容器消化该背景。
- 本轮未实现会员、支付、商店、语音、历史记录、D05 或其他明确排除项。

以上均是任务明确允许的边界，不阻塞 `P0-FLUTTER-PRODUCT-CLEANUP-F2：PASS`。
