# P0-SHARED-MEMORY-REFACTOR-F10 执行记录

**日期：** 2026-07-19  
**状态：** IN PROGRESS（不标记 PASS；见“尚未完成事项”）

## 产品与导航

- 用户可见产品名称统一为“共同回忆”“新回忆”“回忆详情”。底层 `pet_diary`、`DailyDiaryService` 与旧接口保留，避免破坏现有数据和客户端。
- 主导航收敛为：**首页 / 聊天 / 我的**。共同回忆是 `/memories` 二级页，使用根 Navigator、返回按钮和安全 fallback，不显示底部导航。
- `/diary`、`/diaries`、`/diary/:date`、`/diaries/:date` 均重定向到新路由，保留旧深链兼容。
- “我的”只保留“共同回忆”入口；“我的收藏”不再作为平级菜单。列表内提供全部、事件回忆、日常陪伴、关系纪念、已收藏筛选。
- 首页最多展示一张“最近的回忆”；若它是事件回忆且首页主内容已是事件结果或主动消息，则隐藏，避免同一事件重复。

## 数据兼容与生成规则

- 新增 `shared_memory`、`shared_memory_favorite`，均以 `pet_id` 隔离。旧 `pet_diary` 与 `pet_diary_favorite` 在应用启动时以 `LEGACY_DIARY:{diaryId}` 幂等映射；旧表不删除、不改写。
- 每条新表记录有：`memory_type`（EVENT/COMPANION/RELATIONSHIP）、`generation_reason`、`source_type`、`source_id`、`memory_key`、重要度、发生时间、不可变 `snapshot_json`、已读和收藏事实。
- `memory_key` 有 `(pet_id,memory_key)` 唯一约束。规则引擎完成通用剧情事件时，`CREATE_DIARY` 效果不再为空：按 `STORY_EVENT:{eventRecordId}:EVENT_MEMORY` 幂等创建一条事件回忆。
- 用户明确说“记住今天”“写下来”“别忘了这件事/以后别忘了”时，聊天保存 USER 消息后按 `USER_REQUEST:{messageId}:DAILY_MEMORY` 创建日常陪伴回忆。普通问候、位置/心情查询和安全拦截不会走该规则。
- `latestEligibleDiary` 已改为纯读取已有数据；读取最新内容不再触发每日生成。开发用 `forceGenerate` 和引导首份兼容日记仍保留；首份兼容日记会立即映射到共同回忆。

## 历史快照与聊天召回

- 事件回忆在结算时写入地点、行为、心情、关系阶段、用户建议、宠物选择、结果和结构化结果快照；详情只读快照，不读取当前 `PetSnapshot` 覆盖历史。
- `SharedMemoryService.retrieve` 按宠物归属、标题/正文/快照关键词与重要度返回最多 3 条带 ID 的共同回忆摘要。`GeneralAiReplyWorkflow` 将其与既有受控记忆合并后传入 `GroundedReplyContext`；模型只能表达这些已确认事实。
- 新接口：`GET /api/pets/{petNo}/memories`、`GET /api/pets/{petNo}/memories/{memoryId}`、`PUT|DELETE /api/pets/{petNo}/memories/{memoryId}/favorite`。旧 Diary API 继续可用。Flutter 新列表走 Memory API 与回忆 ID；旧日期深链仍走兼容 Diary API。

## 实际 MySQL 验证

使用本机 `ai_pet`（MySQL 8.0.46）在端口 18080 启动 Spring Boot，`GET /api/health` 返回 `UP`。

- 迁移后 `shared_memory=5`、`shared_memory_favorite=1`，与当时 `pet_diary=5`、`pet_diary_favorite=1` 一致。
- 历史收藏映射缺失数为 `0`。
- `memory_key` 重复数为 `0`。
- 历史事件回忆 ID 3 保留 `MIST_FOREST_EDGE` 历史地点快照；未使用当前地点覆盖。
- 真实库的既有完成事件是旧版本历史记录，因此未为其补造新的 `STORY_EVENT` 记录；它们已通过旧日记映射为共同回忆。没有为了验证而推进或篡改用户事件。

## 自动化结果

- `server-java`: `mvn test` PASS。
  - 新增覆盖：显式记住请求生成稳定业务键；普通问候不生成；完成剧情事件生成稳定 `STORY_EVENT` 业务键。
- `flutter-client`: `flutter pub get` PASS；`dart format lib test` PASS；`flutter analyze` PASS（0 issues）；`flutter test` PASS（150 tests）。
  - 覆盖主导航三项、共同回忆二级路由、旧深链、按 ID 收藏/已读同步、类型/收藏筛选、首页单条最近回忆和空状态。

## 尚未完成事项

本轮尚未完成“关系阶段里程碑”和“非显式深度交流”的确定性资格规则，也尚未增加“宠物在聊天中明确引用时展示回忆卡片”。因此不把 F10 标为 PASS；这些缺口必须补齐并完成一次新通用剧情事件的真实端到端创建/幂等验证后再标记 PASS。
