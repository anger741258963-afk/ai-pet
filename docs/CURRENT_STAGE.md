# 当前阶段

**日期：** 2026-08-09
**阶段：** P0_RELEASE_CLOSEOUT / FEATURE FREEZE
**状态：** RELEASE CODE GATES IN PROGRESS

Feature Freeze 期间只允许缺陷、一致性、生产基础设施与发布 QA。禁止新增产品功能、剧情、页面和 UI 重构。当前发布门禁、验证证据及外部签名/凭据事项统一记录在 [`P0_RELEASE_CLOSEOUT.md`](P0_RELEASE_CLOSEOUT.md)。以下内容保留为此前阶段历史记录。

---

**日期：** 2026-07-19  
**阶段：** P0-RELATIONSHIP-CORE-F17  
**状态：** IN PROGRESS

## 当前结论

- `P0-MEMORY-GROWTH-PRESENTATION：PASS`。关系记忆、共同回忆和成长里程碑不再直接展示 `ENCOURAGE`、`RETURN_TO_FOREST`、`FOUND_FIBER_CLUSTER`、`PET_ADVICE`、`USER_PROFILE` 等内部编码；结构化事实继续保存在数据库，用户可见 API 统一经自然语言展示层映射。“用户程序员”已改为“你是一名程序员。”。成长记录已收口为“当前关系 / 最近变化 / 成长轨迹”，共同回忆、它记得的事和收藏的空状态均可回到聊天或共同回忆主流程。完整记录见 [`P0_MEMORY_GROWTH_PRESENTATION_EXECUTION.md`](P0_MEMORY_GROWTH_PRESENTATION_EXECUTION.md)；`mvn test` 188 项、Flutter 160 项均通过。

- `P0-RELATIONSHIP-CORE-F17：IN PROGRESS`。已复用 `pet_memory` 建立关系记忆管理、服务端权威触摸偏好与关系情绪状态；“它记得的事”、互动页、聊天上下文、首页主动消息和成长记录均已接入真实接口。F17 closeout 已补齐 `OPEN_TOPIC` 的创建、时间窗、一次追问、回答/拒绝/延期/过期闭环，修复旧记忆追问重复，完成真实 MySQL 的 DevClock 与跨账号 403 验证；HEAD / CHEEK 的触摸命中已限于拟合 Rive 主体，未伪造其他身体区域。Java 187 项、Flutter 160 项测试通过。事件完成情绪统一规则、主动消息已读状态、并发修复后复验、并发记忆操作及 iOS 模拟器人工证据尚缺，故不得标记 PASS；见 [`P0_RELATIONSHIP_CORE_F17_EXECUTION.md`](P0_RELATIONSHIP_CORE_F17_EXECUTION.md)。 

- `P0-FLUTTER-HOME-COMPANION-REFINE-F12：PASS`。首页现已从内容流重构为宠物面对面互动页：短标题、单一宠物场景（Rive、气泡、地点/心情）、最多一张按“待建议 > 事件结果 > 主动消息 > 最近回忆”选择的主要内容卡，以及固定在主导航上方的聊天 Dock。独立“此刻陪在你身边”卡和重复状态文案已删除。
- 首页气泡由 `HomeContentResolver` 的结构化 `HomePetSpeech` 统一决策，快速聊天回复仅显示在场景气泡中；发送链路为 `thinking → talking + 逐字气泡 → happy`。快捷问题最多两条并随最新 `PetSnapshot` 重建，键盘打开时隐藏且输入框使用平台真实 inset 上移。
- 最终门禁：`flutter pub get` PASS；`dart format .` PASS（80 files，0 changed）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（146 tests）。真实 iOS 18.6 iPhone 16 Pro 模拟器已验证首屏、键盘与快速聊天回复；360×800、390×844、430×932 的逻辑视口由 Widget 渲染回归覆盖。完整实现与截图见 [`P0_FLUTTER_HOME_COMPANION_REFINE_F12_EXECUTION.md`](P0_FLUTTER_HOME_COMPANION_REFINE_F12_EXECUTION.md)。
- `P0-SHARED-MEMORY-REFACTOR-F10：IN PROGRESS` 保持不变；F12 没有扩大到其剧情、记忆资格或通用事件范围。

- `P0-FLUTTER-PROFILE-GROWTH-F11.1：PASS`。我的与成长记录已使用同一 `GET /api/pets/{petNo}/profile-overview` 事实模型：`companionDays` 按业务时区与 `AppClock` 的创建自然日口径计算，性格、关系阶段、共同回忆、完成经历和里程碑均由后端聚合，Flutter 不再本地推导天数、使用 7 天篇章位置或日记列表长度。
- 我的页面已删除顶部重复宠物头像、用户大卡、消息与通知/开发中入口；成长页已删除 2/7 进度、进度条、长期记忆、当前性格、模糊里程碑和开发说明。真实 iPhone 16 Pro 模拟器截图、真实 MySQL/HTTP 概览验收及测试矩阵见 [`P0_FLUTTER_PROFILE_GROWTH_F11_1_EXECUTION.md`](P0_FLUTTER_PROFILE_GROWTH_F11_1_EXECUTION.md)。
- 最终门禁：`mvn test` PASS（184 tests）；`flutter pub get` PASS；`dart format .` PASS（80 files，0 change）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（152 tests）。
- `P0-SHARED-MEMORY-REFACTOR-F10：IN PROGRESS` 仍未被标记 PASS；其未完成的规则与剧情范围不属于 F11.1。

- `P0-SHARED-MEMORY-REFACTOR-F10：IN PROGRESS`。底部导航已收敛为首页、聊天、我的；旧日记数据与收藏已通过新的 `shared_memory` 产品层兼容映射，用户入口统一为共同回忆二级页。事件完成与明确“记住”请求均使用稳定业务键生成回忆，聊天会检索相关共同回忆作为受控事实上下文。
- 当前不标记 PASS：关系里程碑/非显式深度交流资格规则、聊天引用回忆卡，以及新通用剧情事件的真实端到端创建与幂等证据尚待补齐。已完成的真实 MySQL 迁移验证、自动化结果和边界记录见 [`P0_SHARED_MEMORY_REFACTOR_F10_EXECUTION.md`](P0_SHARED_MEMORY_REFACTOR_F10_EXECUTION.md)。

- `P0-CHAT-PROACTIVE-NAV-F9：PASS`。主动消息不再从当前事件猜跳转目标；聊天历史携带服务端 `navigationTarget` 与原始事件记录 ID，历史事件进入按记录 ID 查询的只读回顾，无目标卡片不显示箭头也不可点击。
- 聊天页前台恢复会刷新宠物快照，快捷问题随等待建议、外出、回家/休息和新主动消息重新计算，结束的外出事件不会继续显示出发类问题。完整记录见 [`P0_CHAT_PROACTIVE_NAV_F9_EXECUTION.md`](P0_CHAT_PROACTIVE_NAV_F9_EXECUTION.md)。
- 最终门禁：`flutter pub get` PASS；`dart format .` PASS（78 files，0 changed）；`flutter analyze` PASS；`flutter test` PASS（150 tests）；`mvn test` PASS（180 tests）。

- `P0-FLUTTER-DIARY-REFINE-F8：PASS`。共同日记详情已完全删除分享入口，只保留返回与收藏；日记二级页没有底部导航。
- 列表和详情现由服务端 `is_read/read_at` 作为唯一未读事实：成功打开详情即幂等落库，返回列表立即只移除该篇“新日记”；重新加载和多端均读取服务端状态。日记分页稳定按 `createdAt DESC, diaryId DESC`，收藏在列表、详情和我的收藏间同步。
- 后端返回 `locationCode + locationDisplayName`，Flutter 以全局 `WorldDisplayResolver` 兼容；`MIST_FOREST_EDGE` 显示为“薄雾树林边缘”，未知内部 code 不会泄露。详情删除事实快照、关系变化、技术“新增事实”等开发式呈现，只保留共同经历的关键信息。
- 真实 MySQL 验收已通过并清理数据：同一宠物两篇真实日记初始未读，打开一篇后仅该篇带 `readAt`，收藏/取消和持久化同步正常。完整记录见 [`P0_FLUTTER_DIARY_REFINE_F8_EXECUTION.md`](P0_FLUTTER_DIARY_REFINE_F8_EXECUTION.md)。
- 最终门禁：`flutter pub get` PASS；`dart format .` PASS（76 files，0 changed）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（148 tests）；`mvn test` PASS（180 tests）。

- `P0-FLUTTER-CHAT-MESSAGE-FAILURE-F8：PASS`。单条 USER 消息失败已改为气泡级状态：可重试失败在右侧用户气泡左侧显示全局 error 语义色感叹号，44×44 点击区可原地重试；PET/SYSTEM、额度、内容过长、安全拦截和权限错误不显示该图标。
- 重试复用原 `localMessageId`、内容和 `clientRequestId/requestId`，不插入第二条用户消息；后端错误响应明确返回 `retryable`，现有 requestId 回放、唯一约束和额度状态继续保证幂等。
- 首页原带“这句话暂时没送到 / 重试”的 `SnackBar` 已删除；安全拦截和内容过长会保留原文供编辑。本轮未修改聊天回复、安全决策、额度规则或全局主色。
- 最终门禁：`mvn test` PASS（176 tests）；`flutter pub get` PASS；`dart format .` PASS（75 files，0 changed）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（142 tests）。详细记录见 [`P0_FLUTTER_CHAT_MESSAGE_FAILURE_F8_EXECUTION.md`](P0_FLUTTER_CHAT_MESSAGE_FAILURE_F8_EXECUTION.md)。
- `P0-CHAT-POLICY-F7：PASS`。首页普通快速聊天回复现在只显示在一张“{宠物名} 回复了你”卡片，新回复替换旧卡；宠物事实、今日主要内容、主动消息和事件文案不会被聊天结果覆盖。
- 安全提示绑定具体 audit/request 并可关闭；轻度辱骂使用确定性 `SAFE_RESPONSE` 边界文案。`POST /api/chat-safety/feedback` 和独立 `chat_safety_feedback` 表负责幂等误判反馈，不调用聊天、模型或额度链路，跨用户 audit id 不可提交。
- 启动时以 `GET /api/users/me/pet` 为权威：已有宠物直接进入首页，无宠物才进入引导，查询失败进入错误重试；本地 onboarding 进度按账号隔离。
- FREE 策略由后端统一返回 100 Unicode code point/每日 30 次有效回复；Flutter 首页和聊天共享 `ChatPolicyState`，不保存免费额度常量。VIP 月/年方案只预留可配置后端结构，没有恢复会员 UI。
- `chat_usage_record` 通过 pet 行锁、requestId 唯一键和 RESERVED/CONSUMED/RELEASED 状态保证成功 USER+PET 提交后才扣 1 次；旧剧情/事件回复也已纳入数据库事务，额度拒绝不会留下孤立 USER 或推进事件。安全拦截、超长、限流、重放、反馈、无有效回复的 Provider/输出失败和危机支持均不扣次数。
- 最终门禁：`mvn test` PASS（173 tests）；`flutter pub get` PASS；`dart format .` PASS；`flutter analyze` PASS（0 issues）；`flutter test` PASS（133 tests）。真实 MySQL 验证覆盖 100/30、成功扣量、超长/安全/反馈/重放不扣量、并发最后一次、第 31 次 429、次日重置及 0 额度危机响应；DevClock 和临时数据均已清理。完整证据见 [`P0_CHAT_POLICY_F7_EXECUTION.md`](P0_CHAT_POLICY_F7_EXECUTION.md)。

- `P0-CHAT-REPLY-ORCHESTRATION-F6：PASS`。后端现已统一为“安全/权限 → 业务动作 → 意图 → 结构化事实 → `GroundedReplyContext` → `PetReplyOrchestrator` → 模型表达 → 输出审核 → PET 落库”；规则和数据库继续决定世界事实，模型只负责自然表达。
- 关系确认、关系安抚和用户情绪支持会优先直接回应用户的关系或情感含义，不再把无关地点、活动、事件、记忆和最近消息塞入表达上下文；模型输出若转向树林、散步等无关内容，会被相关性审核拒绝并改用当前意图 fallback。
- `HardFactReplyService.ground` 返回结构化事实、factIds、确定性要求和未知事实；剧情建议仍由规则引擎先执行，模型不能改变是否接受建议、剧情阶段、地点或活动。“为什么想去树林附近？”不会再误推进剧情。
- Provider 不可用、超时或输出审核失败时，按关系、情绪、偏好、位置、心情、行为、出发时间、返回时间、事件和普通陪伴分别 fallback，不再统一落入地点或通用文案。
- 回复元数据记录 intent、replyPath、模型状态、fallback、factIds、剧情执行、安全结论和 Provider 延迟；本地/dev/test 提供鉴权且校验宠物归属的调试查询，不记录完整消息、Prompt 或敏感记忆。
- 最终门禁：`mvn test` PASS（161 tests）；`dart format .` PASS（72 files，0 changed）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（120 tests）。真实 Spring Boot + MySQL 验收覆盖九条指定消息与剧情推进，临时数据已清理。
- 当前机器没有 AI Provider API Key，真实 HTTP 验收如实走 `INTENT_FALLBACK`（`modelInvoked=false`）；Provider 成功、跑题拒绝和输出安全拒绝由 mock Provider 自动化测试覆盖。完整记录见 [`P0_CHAT_REPLY_ORCHESTRATION_F6_EXECUTION.md`](P0_CHAT_REPLY_ORCHESTRATION_F6_EXECUTION.md)。
- `P0-CHAT-SAFETY-F5：PASS`。聊天现在经过 Unicode/字节预算、并发与频率控制、本地确定性规则、可选大模型语义分类、输入/输出双向审核、危机支持和脱敏审计；安全模型只判断风险，不改变世界事实。
- 被 `SAFE_RESPONSE/BLOCK/CRISIS_SUPPORT` 拦截的内容不写聊天、不进记忆、不进模型上下文；Flutter 撤销临时用户消息并显示独立安全面板，不生成假宠物回复。“判断有误”只提交人工复核标记，不自动放行。
- 模型回复、日记、AI 事件文案、Generic/legacy 主动消息和记忆召回均在落库前审核；凭据、密钥和个人数据由本地层短路，审计只保存 SHA-256、长度掩码和结构化原因。
- 最终门禁：`flutter pub get` PASS；`dart format .` PASS（72 files）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（120 tests）；`mvn test` PASS（145 tests）。真实 Spring Boot + MySQL 冒烟确认阻断响应、0 条聊天落库、1 条脱敏审计；另验证空昵称用户询问称呼时返回 HTTP 200 和确定性兜底，聊天角色正确。验收数据均已清理。
- 完整架构、决策、分类、配置、隐私策略和测试证据见 [`P0_CHAT_SAFETY_F5_EXECUTION.md`](P0_CHAT_SAFETY_F5_EXECUTION.md)。
- `P0-FLUTTER-CHAT-REFINE-F4：PASS`。人工验收补充问题已修复：行动时间问题由后端 `ACTION_TIMING` 确定性事实意图直接回答；未知时间明确说明尚未决定且不伪造时刻；宠物、ASSISTANT 和 SYSTEM 不再显示用户投递状态。
- 消息时间使用“跨日日期分隔 + 稀疏居中组时间 + 点击单条时间”：组首、跨日或间隔超过五分钟显示 24 小时制时间。普通回复接口返回带 offset 的 `userCreatedAt/replyCreatedAt`，用于校准用户本地临时时间。
- 聊天页已完成紧凑事实顶部、事件轻提示、短历史贴底、长历史分页与位置保持、连续消息分组、按需时间、上下文快捷问题和完整 sending/thinking/streaming/failed/retry 状态闭环。
- Java 确定性事实路由继续先于模型；普通回复运行时 System Prompt 已包含宠物名称、性格、地点、行为、情绪、当前事件和相关记忆。Provider 只负责表达，不决定事实；不可用时按问题、状态和 personality 生成不同的确定性自然兜底。
- 未更换全局主色；消息色、气泡宽度、头像、输入高度、问题栏和逐字动画使用全局语义 Design Token。首页、新手首次聊天、日记、我的、事件/日记详情、收藏和响应式布局均通过完整 Flutter 回归。
- 最新门禁：`flutter pub get` PASS；`dart format .` PASS（72 files，0 change）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（115 tests，0 failure）；`mvn test` PASS（112 tests，0 failure）。
- 完整实现、事实边界、状态机和测试矩阵见 [`P0_FLUTTER_CHAT_REFINE_F4_EXECUTION.md`](P0_FLUTTER_CHAT_REFINE_F4_EXECUTION.md)。
- 首页快速聊天反馈闭环已修复：快捷问题和手动输入都会显示明确思考状态，成功后展示 `ChatState.latestReply` 的真实宠物回复，失败后显示重试提示；请求中禁止重复发送。
- 根因是首页发送成功后只切换 Rive 状态并刷新快照，没有任何 Widget 展示 `latestReply`；后端请求、消息角色和聊天历史原本均正确，本轮未修改其语义。
- 最新门禁：`flutter pub get` PASS；`dart format .` PASS（69 files，0 change）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（86 tests，0 failure）。
- `P0-FLUTTER-HOME-REFINE-F3.1：PASS`。底部聊天入口由主 Shell 真实 `NavigationBar` 高度和双层职责清晰的 SafeArea 保护，360×800、390×844、430×932 的折叠、键盘弹出和收起均无遮挡。
- 宠物主体保持 184 与 `Fit.contain`；主卡减少 32 逻辑像素竖向留白、约压缩 10%～12%，Rive 外层描边已移除且内部可用空间增大，没有裁切宠物。
- 新增集中 `HomePetStatusResolver`，统一准备外出、外出、事件后回家、休息、睡眠、散步、观察和静坐的自然第一人称文案。
- 事件按钮已改为“告诉它你的建议”，警报图标改为沿用现有事件色的对话气泡；二级标题使用全局 `titleSmall/titleMedium` Typography token，主标题仍是唯一 `headlineMedium`。
- 中文固定文案统一使用中文标点并验证无英文问号、无 AM/PM；未更换主色，未新增首页局部颜色。
- `flutter pub get` PASS；`dart format .` PASS（69 files，0 change）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（83 tests，0 failure）。
- F3.1 的安全区、卡片密度、状态矩阵、设计系统与测试记录见 [`P0_FLUTTER_HOME_REFINE_F3_EXECUTION.md`](P0_FLUTTER_HOME_REFINE_F3_EXECUTION.md#11-f31-小范围收口)。
- `P0-FLUTTER-HOME-REFINE-F3：PASS`。首页已收口为时间问候、单一快照状态、宠物视觉、唯一主内容、最多两条上下文问题和折叠聊天入口。
- 首页主内容固定按“待建议 > 事件结果 > 重要主动消息 > 今日想法 > 确定性兜底”互斥解析；待处理事件紧跟宠物视觉卡，不再被普通主动消息压到下方。
- 新增纯逻辑 `HomeContentResolver` 与共享 `PetHeroCard`、`PetStatusSummary`、`PrimaryInteractionCard`、`CompactChatLauncher`；首页无私有重复卡片或常驻完整输入框。
- 宠物状态、标题、标签、主内容和问题统一读取一个 `PetSnapshot`；状态使用第一人称，标签最多两枚且不重复动作，前台恢复只刷新快照、不重复发送消息。
- Rive 保持 `Fit.contain`，宠物主尺寸从 245 调整为 token 化的 184；深紫舞台语义 token 延续到整张宠物卡，资源自身黑色 artboard 不再像浅色卡中的独立黑方块。
- 全局颜色、事件、心情、宠物舞台、尺寸、动画曲线均由 `app_theme.dart` 语义 token 管理；首页、聊天、日记、我的、事件详情、日记详情、收藏、成长 smoke 全部通过。
- `flutter pub get` PASS；`dart format .` PASS（69 files，0 change）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（78 tests，0 failure）。
- 详细审计、优先级、数据来源、组件、Rive 处理和测试矩阵见 [`P0_FLUTTER_HOME_REFINE_F3_EXECUTION.md`](P0_FLUTTER_HOME_REFINE_F3_EXECUTION.md)。
- `P0-FLUTTER-PRODUCT-CLEANUP-F2：PASS`。产品范围收缩、正式数据治理、二级导航统一、首页/个人中心重构和日记收藏体验已收口。
- 底部导航只存在于首页、聊天、日记、我的四个一级页面；收藏、日记详情、宠物编辑等全部二级页面有返回能力且不显示底部导航。
- 我的页面已移除会员、商店、语音、历史和版本套餐信息；首页已移除通知/个人重复入口、最近发生的事和重复日记模块。
- 收藏已由本地设置迁移到真实 MySQL `pet_diary_favorite`；收藏列表、普通列表和详情使用同一服务端事实并支持幂等写入与跨账号隔离。
- 正式流程不再使用固定昵称、宠物资料、创建日期或收藏数据；日记 GET 不再自动生成缺失内容，空数据展示真实空状态。
- 首页、聊天顶部和事件详情统一读取 `PetSnapshotController`；事件提交、聊天、前台恢复和下拉刷新都会更新快照，旧请求不能覆盖新状态。
- Flutter 全部 16 条现有业务二级路由已统一 SafeArea、深色状态栏、返回按钮和深链 fallback；四个主页保持无返回按钮。
- `flutter pub get` PASS；`dart format` PASS（66 文件，0 变更）；`flutter analyze` PASS（0 issues）；`flutter test` 57 tests PASS；`mvn test` 103 tests PASS。
- 真实 Spring Boot + MySQL 收藏/宠物冒烟 PASS：列表读取不造日记、收藏与取消幂等、列表/详情同步、跨账号 403、改名持久化，验收数据已清理。
- 真实 Spring Boot + MySQL 聊天/事件冒烟 PASS：8 个问题使用 8 个独立 requestId 并返回 8 类对应语义；事件重试幂等、非法二次提交 409、跨账号 403。
- 猫狗选择已按用户最终要求改为一位统一宠物；指定 Rive 文件已复制并接入真实状态机。
- 真实 Spring Boot + MySQL 流程已覆盖登录、领养、性格、状态、进度、聊天、历史、首份回忆、日记、重命名和事件，验收数据已清理。
- 事件与日记详情已从服务端事实快照结构化展示建议、结果、关系/NPC 变化和新增事实；内部事实代码不会显示在 Flutter。
- 日记列表返回真实创建时间、服务端已读和收藏状态；收藏按宠物保存在 MySQL，重启可恢复、切换账号不会串数据。
- 详细入口清单、Mock 审计、真实数据来源、路由、Rive 限制和验收记录见 [`P0_FLUTTER_PRODUCT_CLEANUP_F2_EXECUTION.md`](P0_FLUTTER_PRODUCT_CLEANUP_F2_EXECUTION.md)。
- 引导恢复、旧账号异步请求隔离、事件请求竞态和首页局部接口失败降级均有自动化测试覆盖。

## 与本轮无关的本机构建门禁

- iOS Simulator build：本机 macOS 15.3、Xcode 16.4 且没有 iOS Simulator runtime；需先升级到至少 macOS 15.6，再安装 Xcode 26.x 和 iOS 26 平台。
- Android debug APK：本机未配置 Android SDK，licenses 未由用户接受。

这两项是上一个 `P0-FLUTTER-COMMERCIAL-UI` 任务的发布环境门禁；F2 是产品清理和数据治理任务，不要求发布构建，因此不阻塞本轮 PASS。环境修复步骤见 [`IOS_DEVICE_RUN.md`](IOS_DEVICE_RUN.md)。

## 上一阶段

P0-M8（D01-D04 GenericStoryEngine 迁移）保持 PASS；本轮未开始 D05，未改变 D01-D04 结果语义，未新增微服务、MQ、Redis 或向量数据库。
