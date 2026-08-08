# P0-FLUTTER-PROFILE-GROWTH-F11.1 执行记录

日期：2026-07-19  
状态：PASS

## 为什么上一轮没有真实落地

旧实现虽然有“我的”和成长页测试，但两页并不使用同一数据口径：我的页面以 Flutter 当前时间减 `PetView.createdAt` 计算天数，成长页却把 `ProgressView.currentDay`（7 天篇章中的当前位置）当成陪伴天数；共同回忆数又取当前已加载列表长度。因此测试可以通过，实际页面仍会出现相互矛盾的数字和不可解释的 2/7 进度。

## 本轮结果

- 删除 `PageHeader` 右侧宠物头像和整张用户昵称资料卡；首屏现在直接是宠物资料主卡。
- 删除“消息与通知 / 开发中”入口、路由和占位页；登录、领养等普通用户可见页面也移除了未开放登录方式、测试账号和技术说明。
- 我的页固定为“我的宠物 / 陪伴与回忆 / 设置 / 退出登录”。账号页改为“账号与安全”，关于页统一为 `Virtual AI Pet`，版本读取 `AppConfig.appVersion`。
- 成长页改为紧凑横向宠物头部、关系阶段、真实成长指标、固定性格和可跳转的重要时刻；不再展示大图、7 天篇章、进度条、长期记忆、当前性格或开发说明。

## 权威数据与接口

新增 `GET /api/pets/{petNo}/profile-overview`，先通过 `OwnedPetResolver` 校验当前用户和宠物归属，再由 `ProfileOverviewService` 读取事实并返回：

- `companionDays`：宠物 `birth_time` 所在业务时区的创建自然日到 `AppClock.today(timezone)` 的自然日数量，创建日为第 1 天；DevClock 会自然影响同一口径。
- 性格：后端将 personality JSON 映射为展示名和描述，未知值安全映射为“温柔”，不把内部枚举给 UI。
- 关系阶段：按已持久化的 `growth_stage` 映射，不由 Flutter 用天数、回忆或事件数量推算。
- `sharedMemoryCount`：`shared_memory` 中当前宠物的已确认记录数。
- `completedExperienceCount`：`pet_event_record` 中当前宠物 `COMPLETED` 记录数；未完成事件不会计入。
- 里程碑：只读取该宠物 `EVENT` 回忆；过滤“一段已经完成的共同经历、某个事件、一段回忆、成长记录、已完成事件、未知事件”。回忆目标优先进入共同回忆详情，仅 `source_type=STORY_EVENT` 才附事件记录 ID；时间返回 ISO-8601 offset。

Flutter 新增共享 `ProfileOverviewState`，我的和成长页均只消费此状态，不再使用 `ProgressView`、日记列表长度或本地 `DateTime.now()` 推导。它会在首次进入、回到前台、宠物改名、成功生成聊天记忆、完成事件和账号切换后刷新或清理；请求版本号避免旧请求覆盖新数据。

## 页面与交互

- 宠物主卡显示服务端宠物名、性格展示名、`companionDays` 与可信关系阶段；长名称截断，编辑完成后刷新共享概览。
- 成长指标在有两项时双列自适应；有可靠完成经历时才显示第三项，绝不使用“持续积累”补位。
- 性格区改为“它的性格”，展示服务端名称与统一描述，不暗示自动成长。
- 里程碑为空则隐藏；有 `relatedMemoryId` 时跳共同回忆详情，有事件记录 ID 时跳历史事件，无目标不显示箭头。
- 退出登录保留确认框；既有账号切换清理逻辑现在也会清理 Profile Overview、聊天、策略、日记和事件状态，不影响服务端数据。

## 真实 MySQL 与模拟器验收

真实 MySQL（`ai_pet`）读取和 HTTP 冒烟已完成。通过真实已拥有宠物的 Bearer 会话访问新接口，返回了带 offset 的概览；示例宠物“二白”返回 `companionDays=7`、共同回忆 `2`、完成经历 `3`，且里程碑不含模糊兜底标题。

iPhone 16 Pro（iOS 18.6）已启动真实 Flutter Debug 应用并人工检查：

- [我的页截图](P0_F11_1_profile_simulator.png)：没有顶部右侧头像、用户大卡、消息与通知或开发中；底部仅首页/聊天/我的，宠物主卡成为首个主要卡片。
- [成长页截图](P0_F11_1_growth_simulator.png)：宠物视觉为 96dp 圆形头像，第一屏可见关系阶段与全部真实指标；无 7 天篇章、进度条、长期记忆、当前性格和开发说明。

模拟器账户的宠物卡和成长页均显示相同的 `2` 天陪伴值，证明两个页面实际读取同一概览响应。

## 自动化验证

- 后端 `ProfileOverviewServiceTest` 覆盖业务日期、性格/阶段映射和确认计数。
- Flutter 模型测试覆盖 overview 的结构化解析；Profile Widget 测试覆盖删除入口、改名同步和小屏安全区域；Growth Widget 测试覆盖共享数据、双指标、删除的伪指标与固定性格文案。
- 完整命令结果见当前阶段记录：`mvn test`、`flutter pub get`、`dart format .`、`flutter analyze`、`flutter test` 均通过。

## 尚未完成事项

本轮没有新增动态性格、关系阶段进度、账号注销或数据删除按钮；这些能力没有真实后端流程，因此不在正式 UI 暴露。共同回忆 F10 的其余未完成范围仍保持 `IN PROGRESS`，本轮不会将其误标为完成。
