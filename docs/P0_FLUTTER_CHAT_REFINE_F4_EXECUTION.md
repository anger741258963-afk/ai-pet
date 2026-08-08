# P0-FLUTTER-CHAT-REFINE-F4 执行记录

**日期：** 2026-07-18  
**状态：** PASS

## 1. 审计结论

本轮审计覆盖了 Flutter 聊天页面、消息状态、历史查询、快捷问题和 Java 回复表达链路。原实现的主要问题如下：

- 聊天历史使用普通 `ListView` 顶部排列，短历史的最新消息与快捷问题之间会留下大面积空白。
- 顶部直接使用首页完整 `statusLine`，把地点、动作和事件意图拼成一条长句。
- 快捷问题固定为地点、心情和最近事件三项，既不读取当前事件，也不排除本轮已问内容。
- 用户消息虽有本地乐观插入，但页面只提供单一 thinking 标签；缺少分组、头像、时间按需展示、失败重试视觉和回复逐字阶段。
- 输入提示没有真实宠物名称，无文字时发送按钮仍可点击。
- Java 确定性事实路由正确先于模型，但普通回复的 Provider System Prompt 没有完整运行时状态；Provider 不可用时的普通聊天兜底过于固定，喜好回答还会解释“真实发生的事”等系统机制。

## 2. 最终页面结构

聊天页现在按以下结构渲染：

```text
宠物头像  宠物名称
          地点 · 当前行为
          ● 有件事等你回应（仅待处理事件）

日期分隔
消息记录 / sending / thinking / streaming / failed

上下文快捷问题（键盘打开时隐藏）
输入框 + 发送按钮
底部导航
```

顶部与首页读取同一个 `PetSnapshot`。顶部只显示自然地点和当前行为，待处理事件使用独立轻提示，点击提示进入对应事件详情；不会复述事件正文或内部枚举。宠物长名称使用单行省略。

## 3. 回复自然化与事实边界

### 3.1 确定性事实

位置、心情、行为、当前/最近事件、NPC、最近日记、用户事实和记忆继续先由 Java 事实路由查询数据库或规则结果。模型不选择事实，也不推进事件。

地点问题优先回答地点，心情问题优先回答心情，喜好问题使用当前地点、行为、生活状态和性格生成一至三句自然表达。确定性文案不再解释数据库、记录、数据来源或记忆机制。

### 3.2 Provider 运行时上下文

普通聊天调用模型时，运行时 System Prompt 和受约束的用户任务 Prompt 都包含：

- 宠物名称、物种和 personality；
- 当前地点、行为、情绪和生活状态；
- 当前待处理事件；
- 相关记忆与最近对话；
- 用户当前消息。

System Prompt 明确要求先回答问题、一次表达一至两个重点、普通回复一至三句、不得解释系统机制或新增事实。`CLINGY`、`INDEPENDENT`、`GENTLE` 分别影响亲近程度、独立表达和温和程度。

### 3.3 Provider 不可用兜底

`ContextualChatFallback` 根据问题语义和事实快照分别处理喜好、地点、心情、行为、用户疲惫、外出、当前事件、相关记忆和普通陪伴聊天。不同问题不再返回同一句固定文本；兜底仍只使用传入的确定性事实。

## 4. 聊天布局与消息分组

- 短历史使用 `SingleChildScrollView + ConstrainedBox + Column(mainAxisAlignment: end)` 的等价稳定实现，把日期和消息整体自然贴近底部；没有写死补白高度。
- 长历史正常滚动，首次打开定位最新消息。
- 历史接口支持 `limit` 和 `beforeMessageId`；向上到达顶部时加载更早一页，并按新增内容高度补偿滚动位置。
- 用户查看历史时不会被新消息强制拉回底部，页面显示“回到最新消息”按钮。
- 同一 role、同一 `messageType` 且五分钟内的连续消息组成一组；组内减小间距，仅宠物组首条显示头像。
- 用户气泡最大宽度为可用宽度 74%，宠物气泡为 82%；方向只由 `ChatRole` 决定。
- 系统消息居中，不冒充宠物。
- 日期分隔使用“今天 / 昨天 / M月d日”；消息时间默认隐藏，点击或长按气泡后显示。

## 5. 快捷问题生成与去重

`ChatPresentationResolver` 集中读取当前地点、情绪、行为、外出状态和待处理事件生成零至四个问题。

优先级为：待处理事件、正在外出、低情绪、普通事实。事件内容只用于选择已知目标地点，不产生新剧情事实。

去重时将当前会话用户消息归一化为地点、心情、最近事件、出发时间、事件原因和建议等语义 Key；本轮已点击或手动发送的同义问题不会继续展示。发送后因为消息状态立即更新，下一帧会刷新问题集合。

问题列表横向滚动并保留左右页面边距，最后一项可完整滚入；thinking 和 streaming 时禁用，输入框获得焦点或键盘弹出时隐藏。

## 6. 消息状态机

```text
用户点击发送
→ 本地插入用户消息（sending）
→ 宠物头像 thinking，显示“宠物名正在想……”
→ 请求成功：用户消息 sent，宠物消息 streaming
→ 点击可跳过逐字展示
→ completed，宠物视觉恢复当前事实状态

请求失败
→ 原用户消息 failed
→ 原地重试并复用 requestId
→ 不重复插入用户消息或创建重复服务端副作用
```

服务端当前仍一次性返回完整回复；Flutter 只在本次新回复上进行逐字展示，不会再次保存内容。历史消息不播放逐字动画。逐字 Timer 只重建当前气泡，页面销毁时取消；App 进入后台时立即完成，避免恢复后状态悬挂。

`ChatState` 使用请求版本阻止旧请求覆盖新会话，并在发送期间阻止重复提交。

## 7. 输入区行为

- Placeholder 使用真实宠物名称：“和栗子说点什么……”，超长名称安全截断。
- 全局最小高度 52，最多四行，最长 200 字。
- 无文字时发送按钮禁用并使用主题禁用色；有文字时使用全局主紫色。
- 发送后立即清空输入框，但保留焦点，收到回复不会主动关闭键盘。
- 快捷问题和手动输入复用同一发送流程。
- 输入区使用 `SafeArea(top: false)`，与主 Shell 的真实底部导航职责分离，不写设备固定高度。

## 8. Design Token 与全 App 影响

本轮没有更换全局主色，也没有为聊天页建立新的局部紫色体系。全局 Token 新增或复用了：

- `AppColors.messageUser / messagePet / messageSystem`；
- `AppSizes.chatAvatar / chatComposerMinHeight / quickQuestionRail`；
- `AppSizes.userBubbleWidthFactor / petBubbleWidthFactor`；
- `AppMotion.streamingStep`；
- 已有 `AppSpacing`、`AppRadii`、`AppShadows` 和全局 Typography。

完整 Flutter 测试包含首页、新手首次聊天、日记、我的、事件详情、日记详情、收藏、二级路由和响应式布局 smoke，未发现全局组件回归。

## 9. 测试覆盖

Flutter 新增或更新的测试覆盖：

- 顶部简短状态、待处理事件标记和长名称；
- USER 右侧、PET 左侧、SYSTEM 居中；
- 同发送方分组、头像复用、不同角色/类型/时间断组；
- 中文日期、时间默认隐藏和点击显示；
- 空/短/长历史、默认最新位置和分页去重；
- 当前事件问题、语义去重、横向末项和键盘隐藏；
- sending、sent、thinking、streaming、跳过、历史不重播；
- failed、原地 retry、requestId 复用且不重复插入；
- 真实宠物名 Placeholder、空输入禁用、四行输入、小屏和 SafeArea；
- 旧账号异步回复不能覆盖已重置会话。

Java 测试覆盖：

- 地点、心情、行为意图优先返回各自事实；
- 喜好回答使用 personality 和当前地点，且不输出机制说明；
- Provider 失败保留上下文兜底；
- 不同问题产生不同确定性兜底；
- runtime System Prompt 包含名称、性格、地点、行为、情绪、事件和记忆；
- 聊天角色兼容值保持 USER/PET/SYSTEM，空或未知角色不会默认为 PET；
- 原有两条聊天写入链路均继续使用 requestId 唯一约束和重复请求读取既有回复，幂等语义未改变。

## 10. 最终命令结果

Flutter：

```text
flutter pub get    PASS
dart format .      PASS（71 files，0 change）
flutter analyze    PASS（No issues found）
flutter test       PASS（115 tests，0 failure）
```

Java：

```text
mvn test           PASS（112 tests，0 failure，BUILD SUCCESS）
```

Maven 仅输出 Mockito/Byte Buddy 动态 agent 的未来兼容警告，不影响本轮结果。

## 11. 尚未解决与明确边界

- 后端接口当前不是 token 级流式接口；本轮按要求不改变后端聊天语义，Flutter 在收到完整回复后执行一次性本地逐字展示。
- 本轮未增加语音、图片、附件、消息撤回、消息编辑、多宠物群聊、新 Rive 资源或新剧情。
- 只有服务端明确确认 `memoryCreated` 时才具备展示记忆提示的事实条件；当前产品尚无可用的记忆详情页契约，因此本轮没有伪造可点击的记忆提示。

## 12. 人工验收问题补充修复

### 12.1 时间与计划问题语义

人工验收发现“你准备什么时候出发？”没有命中确定性事实路由，而是在 Provider 不可用时落入待处理事件通用兜底。根因不是模型文案本身，而是后端没有识别行动时间意图。

本轮在既有字符串 intent 规范中新增 `ACTION_TIMING`，覆盖：

- 什么时候出发 / 什么时候去；
- 准备几点走；
- 现在出发吗 / 现在会出发吗；
- 等会儿去吗；
- 打算什么时候去 / 准备什么时候行动；
- 还要等多久。

该意图在 Provider 之前由 `HardFactReplyService` 处理。当前存在待建议事件且没有确定出发时间时，回答必须说明“尚未决定”和“正在等待建议”，不能伪造几点或等待时长。`CLINGY`、`INDEPENDENT`、`GENTLE` 只改变语气，不改变“时间未确定”这一事实。

运行时事件上下文现在明确包含“等待用户建议”和“出发时间尚未确定”。Provider Prompt 也新增以下硬约束：先直接回答核心信息、不知道时说明尚未确定、不绕开问题、不得伪造具体时间、只能使用当前事件已有计划事实。

Provider 不可用时，`ContextualChatFallback` 使用同一计划事实生成性格相关模板，不再返回“我听见了”“我还放在心上”等无关通用句。

### 12.2 角色感知的消息投递状态

人工截图中宠物回复出现“已发送”的根因是 `_delivery` 只根据 `localOnly` 推导状态：本次宠物回复为支持逐字展示而在本地插入，因此被误判为 `sent`。

修复后气泡组件直接接收结构化 `ChatRole`，状态展示同时检查 role 和 delivery status：

- USER pending/sending：显示“发送中”；
- USER failed：显示“发送失败 · 重试”；
- USER sent/completed：默认不显示永久“已发送”；
- PET/ASSISTANT：不显示用户投递状态，streaming 时只显示“正在说…”；
- SYSTEM：不显示投递状态。

`_delivery` 对非 USER 消息直接返回完成态，避免再次由本地插入属性推断宠物投递状态。

### 12.3 消息时间规则

时间展示分为三层，避免每条消息下永久堆叠：

1. 跨日日期分隔：今天、昨天、当年 `M月d日`、跨年 `yyyy年M月d日`。
2. 居中的消息组时间：第一条消息、分页后当前第一组、跨日期第一条、与上一条相隔超过五分钟时显示 `HH:mm`。
3. 单条时间：默认隐藏，点击或长按气泡后显示本地化日期和 24 小时时间。

历史消息使用后端 `createdAt`。用户刚发送时先使用本地时间；普通聊天回复接口新增 `userCreatedAt` 和 `replyCreatedAt`，以带 UTC offset 的 ISO-8601 值返回，成功后 Flutter 会校准本地临时时间。缺失时间的历史消息不生成随机时间标签。

日期和组时间均由相邻消息动态派生，不写入聊天表；分页前插后会重新根据相邻消息计算，因此不会保存或重复插入日期分隔。

补充测试覆盖五类要求的计划时间问法、不同 personality 事实一致性、Provider Prompt 禁止伪造时间、服务端 offset 时间、客户端时间校准、跨年日期、稀疏组时间、24 小时制，以及 USER/PET/ASSISTANT/SYSTEM 的投递状态隔离。

补充修复后的最终门禁：

```text
flutter pub get    PASS
dart format .      PASS（72 files，0 change）
flutter analyze    PASS（No issues found）
flutter test       PASS（115 tests，0 failure）
mvn test           PASS（112 tests，0 failure，BUILD SUCCESS）
```

## 13. 结论

聊天布局、宠物表达、上下文快捷问题、完整消息状态、生命周期处理、全局设计系统复用和前后端测试均已完成。

`P0-FLUTTER-CHAT-REFINE-F4：PASS`
