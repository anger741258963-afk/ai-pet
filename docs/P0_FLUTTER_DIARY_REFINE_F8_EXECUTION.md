# P0-FLUTTER-DIARY-REFINE-F8 执行记录

## 结论

`P0-FLUTTER-DIARY-REFINE-F8：PASS`

共同日记已从“剧情/数据查看器”收口为可阅读的共同回忆：详情只保留返回与收藏，不再有任何日记分享入口；地点内部 code 不再作为用户文案；未读和收藏均以服务端状态为准。

## 审计与根因

- 日记详情的分享图标是 Flutter 本地预览交互，不依赖分享插件；已连同回调完全删除。
- MySQL 的 `pet_diary.is_read/read_at` 已存在，详情读取已使用 `is_read=0` 条件更新；问题在于列表 DTO/客户端状态没有携带稳定的 `diaryId/readAt`，列表也只按业务日期排序。
- 详情把内部事实快照中的地点和“新增事实”等开发词直接按结构展示，且事件结果可能与正文重复。
- 收藏已是服务端 `pet_diary_favorite` 事实，`DiaryState` 也为列表、详情、收藏列表共用；本轮补全了确认后同步与稳定排序的回归覆盖。

## 最终交互与数据规则

- 列表卡片只保留缩略视觉、统一中文日期、标题、摘要、类型、新日记和收藏；空态为“你们还没有留下共同日记。/ 一起聊聊天，或者经历一件事后，这里会慢慢出现新的回忆。”
- `新日记 = !read`；Flutter 将 `readAt != null` 兼容为已读。只有详情请求成功后才更新当前列表项；重新加载仍由服务端 `is_read/read_at` 决定，失败不会误标记。
- 服务端列表和收藏列表按 `created_at DESC, id DESC` 排序；cursor 使用 `(created_at, id)`，Flutter 在本地按同一规则排序并以 `diaryId` 传递下一页游标，兼容旧服务端时才退回日期游标。
- 收藏写入继续等待服务端确认，并在普通列表、详情和“我的收藏”三处同步；重复写入仍由数据库唯一键/幂等删除保证，服务端先校验宠物归属。

## 详情呈现

- 顶部仅为返回、标题、收藏；详情是二级页，没有底部导航。
- 宠物视觉容器使用全局 `AppSizes.diaryPetVisual` 与 `diaryPetVisualAspectRatio`，高度较原布局压缩约 12%，保持 Rive `Fit.contain` 且无外框裁切。
- 主体为日期、标题、情绪和服务端返回的正文。没有事件/共同线索时整个“那天发生的事”区隐藏。
- 事件区只保留地点、你的建议、它的选择、与正文不重复的结果、NPC 的自然状态和“留下的线索”。不再展示“当日已确认记录”“服务端事实快照”“关系变化”“新增事实”等技术或结算式语言。
- Flutter 不生成或补写日记正文；服务端 fallback 仍受事实快照约束，并按日记日期轮换非事实性收束句，避免每篇都重复同一句结尾。

## 内部枚举治理

- 后端 DTO 现在同时提供 `locationCode` 与 `locationDisplayName`，原 `location` 保持展示名兼容。
- Flutter 新增统一 `WorldDisplayResolver`，用于日记、事件上下文和 `PetStateView`。例如 `MIST_FOREST_EDGE -> 薄雾树林边缘`；未知大写内部 code 会隐藏并在 debug 记录，不会直接泄露到 UI。
- 已检查首页、聊天顶部、事件详情、成长/收藏入口共同使用的状态/事件模型；未引入页面私有映射或颜色体系。

## 修改范围

- Flutter：`diary_pages.dart`、`diary_state.dart`、`api_models.dart`、`pet_api.dart`、`pet_gateway.dart`、`world_display_resolver.dart`、全局尺寸 token 与日记测试/测试网关。
- Java：`DailyDiaryService`、`PetController`、`ApiModels`、`UiFactText` 与日记/展示文本测试。
- 验收脚本：`tools/p0-flutter-diary-refine-f8-smoke.sh`。脚本创建隔离用户和两篇真实日记，并在退出时删除临时数据、重置 DevClock。

## 验证

- `flutter pub get` PASS；`dart format .` PASS（76 files，0 changed）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（148 tests）。
- `mvn test` PASS（180 tests）。
- Flutter 单元/Widget：分享不存在、顶部仅收藏、地点映射与未知 code 隐藏、未读打开后仅目标项消失、失败不标已读、重启式重新加载仍读取服务端状态、收藏同步/失败保留确认状态、稳定排序、无事件隐藏、空态和开发词不出现。
- Java：列表 DTO 包含 `diaryId/readAt`、稳定排序 SQL、已读更新包含幂等条件、跨用户详情读取在归属校验前拒绝、收藏幂等/归属保护既有覆盖、地点 code 映射。
- 真实 MySQL：`CLEANUP=1 ./tools/p0-flutter-diary-refine-f8-smoke.sh` PASS。隔离测试宠物生成两篇真实日记；初始均未读，打开第一篇后仅它持久化 `is_read=1/read_at`，第二篇保持未读；收藏/取消在 API 与 MySQL 同步，测试数据已清理。

## 非阻塞说明

旧 `tools/s12-daily-diary-smoke.sh` 仍假设“读取日记列表会自动生成日记”。当前产品契约明确禁止列表读取制造内容，因此该旧脚本在本地验收时因预期不再成立而失败；它没有作为本轮门禁或 PASS 证据。F8 的独立真实库脚本覆盖了本轮要求的两篇真实日记、已读、排序、收藏和清理。
