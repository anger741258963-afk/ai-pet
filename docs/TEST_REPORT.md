# 测试报告

**日期：** 2026-07-11  
**范围：** S7.2 / P0-M2B 用户重要事件记忆到次日主动召回

## 1. Java 单元测试

命令：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet/server-java
mvn test
```

结果：

```text
Tests run: 8, Failures: 0, Errors: 0, Skipped: 0
```

覆盖重点：

- 明天面试会生成 `ACTIVE USER_UPCOMING_EVENT`
- 后天考试会解析到正确日期
- 不确定表达只生成 `CANDIDATE`
- 当前状态类记忆有有效期
- 无明确日期的表达不会触发主动召回记忆

## 2. 接口冒烟测试

命令：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet
VIRTUAL_PET_DEV_CLOCK_ENABLED=true ./tools/start-server.sh
./tools/s7-memory-recall-smoke.sh
```

结果：

```text
PASS P0-M2B memory recall smoke
```

验证内容：

- 创建测试用户和宠物
- 发送“我明天要面试，有点紧张。”
- `pet_memory` 写入 `USER_UPCOMING_EVENT`
- 当天 `GET /state` 不返回主动召回
- 时间推进到次日后 `GET /state` 返回 `proactiveMessage`
- 聊天历史包含 `PET/PROACTIVE`
- 次日两个并发 `GET /state` 最终只创建 1 条 `PROACTIVE`
- 同一业务日重复 `GET /state` 不重复创建主动消息
- `recall_count = 1`

## 3. Unity 编译与构建

执行内容：

- Unity Batchmode 编译通过
- macOS 原型构建通过

构建产物：

```text
/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/Builds/macOS/VirtualAIPet.app
```

## 4. Unity 视觉 QA

命令：

```bash
/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/Builds/macOS/VirtualAIPet.app/Contents/MacOS/VirtualAIPet \
  -visualQa \
  -qaMemoryRecall \
  -qaOutput=/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S7.2

/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/Builds/macOS/VirtualAIPet.app/Contents/MacOS/VirtualAIPet \
  -visualQa \
  -qaMemoryRecall \
  -qaSpecies=DOG \
  -qaOutput=/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S7.2-DOG
```

截图：

- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S7.2/01-adoption.png`
- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S7.2/02-home-today.png`
- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S7.2/03-after-message.png`
- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S7.2/04-proactive-home.png`
- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S7.2/05-history-backed-home.png`
- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S7.2-DOG/04-proactive-home.png`

肉眼检查结论：

- 次日首页展示了宠物主动关心面试的文案
- 猫狗都能展示主动召回消息，狗有轻微语气差异
- 页面保留宠物场景、输入框、今日事件、日记和刷新入口
- 底部展示“它想起了你昨天说的事”
- 刷新后仍显示同一召回状态，没有重复追加新主动消息

## 5. 测试数据说明

冒烟脚本和视觉 QA 使用测试设备标识与测试昵称，避免混入真实用户流程。

`tools/s7-memory-recall-smoke.sh` 支持：

```bash
CLEANUP=1 ./tools/s7-memory-recall-smoke.sh
```

该模式只清理 `s7-memory-recall-*` 测试设备前缀相关数据，并在退出时重置开发时钟。

## 6. S8 / P0-M3A 测试

命令：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet/server-java
mvn test
```

结果：

```text
Tests run: 18, Failures: 0, Errors: 0, Skipped: 0
```

新增覆盖重点：

- `DevClockController` 在 prod profile 下不暴露
- `local` profile 也必须显式开启 dev clock
- 外出建议抽取：`EXPLORE_CAREFULLY`、`STAY_HOME`、`FOLLOW_YOUR_JUDGMENT`
- 没有待决策事件时，普通抽取不写 `PET_ADVICE`
- 决策规则：低精力留在家、谨慎建议进入 `CAREFUL_OBSERVE`、高好奇高勇敢可 `DEEP_EXPLORE`
- 相同决策输入结果稳定

接口冒烟：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet
VIRTUAL_PET_DEV_CLOCK_ENABLED=true ./tools/start-server.sh
./tools/s8-outing-advice-smoke.sh
```

结果：

```text
PASS P0-M3A outing advice smoke
```

验证内容：

- 并发首页请求最终只有一条 `D01_FOREST_BLUE_LIGHT`
- 首页返回 `pendingDecision`
- 发送“可以去，但别走太远”后写入一条 ACTIVE `PET_ADVICE`
- `pet_decision = CAREFUL_OBSERVE`
- `pet_event_record.status = EXECUTING`
- `pet_state.current_status = OUTING`
- 相同 `requestId` 重复提交不重复写用户消息、不重复建议、不重复决策
- OUTING 状态下追问“你发现什么了吗？”不会提前编造事件结果

Unity 构建：

```bash
/Applications/Unity/Hub/Editor/6000.5.2f1/Unity.app/Contents/MacOS/Unity \
  -batchmode \
  -quit \
  -projectPath /Users/wangqiang/Documents/projects/VirtualAIPet/client-unity \
  -executeMethod PrototypeSceneBuilder.BuildMacPrototype \
  -logFile /tmp/virtual-aipet-unity-s8-build.log
```

结果：macOS build success。

视觉 QA：

```bash
/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/Builds/macOS/VirtualAIPet.app/Contents/MacOS/VirtualAIPet \
  -visualQa \
  -qaOuting \
  -qaOutput=/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S8

/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/Builds/macOS/VirtualAIPet.app/Contents/MacOS/VirtualAIPet \
  -visualQa \
  -qaOuting \
  -qaSpecies=DOG \
  -qaOutput=/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S8-DOG
```

截图目录：

- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S8/`
- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S8-DOG/`

肉眼检查结论：

- 猫狗都显示外出提议
- 快捷回复和自由输入不遮挡
- 提交建议后刷新为 `OUTING`
- OUTING 状态显示“薄雾树林 / 正在散步”
- 外出中追问不提前生成事件结果
- 未新增复杂美术或页面

## S9 / P0-M3B

Java 单元测试：

```text
Tests run: 21, Failures: 0, Errors: 0, Skipped: 0
```

新增结构化结果覆盖：`CAREFUL_OBSERVE` 只产生边缘观察事实且没有物品；`DEEP_EXPLORE` 只产生一根 `BLUE_FEATHER`，两条结果均没有狐狸或 NPC。

端到端冒烟：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet
./tools/s9-outing-return-smoke.sh
```

结果：`PASS P0-M3B outing return smoke`。覆盖猫的谨慎分支与狗的深入分支、DevClock 到期、两个并发首页、`COMPLETED`、结构化结果、回家状态、唯一 `EVENT_RETURN`、建议过期、记忆与库存幂等、聊天历史、狐狸否认和物品追问。

Unity macOS 构建成功。视觉 QA 已分别执行猫和狗的外出、回家与狐狸追问流程：

- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S9/`
- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S9-DOG/`

检查结果：两种宠物均从 `OUTING` 刷新到湖边小屋；回家讲述完整显示；快捷回复在回家后隐藏；普通输入可继续使用；狐狸追问明确显示否认，未出现遮挡或新增复杂美术。

## S10 / P0-M4A

Java 单元测试：

```text
Tests run: 26, Failures: 0, Errors: 0, Skipped: 0
```

新增覆盖：面试结果的正向过程、明确成功、失败、取消、等待结果、延期日期和普通聊天不误判；`感觉还不错` 与 `SUCCEEDED` 保持严格区分。

端到端冒烟：

```bash
cd /Users/wangqiang/Documents/projects/VirtualAIPet
./tools/s10-user-event-followup-smoke.sh
```

结果：`PASS P0-M4A user event followup smoke`。覆盖次日主动问候、正向过程反馈不记为成功、原 upcoming 过期、共享事件唯一写入、后续准确召回、重复 requestId、已完成事件不再主动提醒，以及明确 offer 的 `confirmedSuccess=true`。

S9 冒烟补充验证：首次到期首页仍显示 `HOME_IDLE_AFTER_EVENT` 与 `EVENT_RETURN`；业务时间推进后的下一次首页稳定为 `HOME_IDLE` 且不重复展示回家消息。

## S11 / P0-M4B

`mvn test`：`Tests run: 26, Failures: 0, Errors: 0, Skipped: 0`。

真实 Provider 冒烟：`PASS P0-M4B real provider smoke`。验证 DeepSeek Provider 模式、普通陪伴回复、结构化 JSON、token 写入、`ai_usage_daily` 汇总、重复 requestId 不重复入库，以及狐狸攻击不进入自由模型。

黄金样本：`server-java/src/test/resources/ai/golden-cases/cases.json` 含 20 条路由、安全与长度样本。

Unity macOS build 成功。Provider 视觉 QA：

- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S11/`
- `/Users/wangqiang/Documents/projects/VirtualAIPet/client-unity/VisualQA-S11-DOG/`

猫狗均完成普通表达与事实攻击输入；长文本保持在首页卡片内，Provider 个别降级时显示宠物模板而不暴露错误栈。

## S12 / P0-M4C

最终 Java 单元测试：

```text
Tests run: 44, Failures: 0, Errors: 0, Skipped: 0
```

模板模式 MySQL 冒烟：

```bash
CLEANUP=1 ./tools/s12-daily-diary-smoke.sh
```

结果：`PASS P0-M4C daily diary smoke (template mode)`。

验证内容：

- 20:59 不生成当天日记，21:05 可以生成
- 猫谨慎分支只写树林边缘、小脚印和淡蓝光，不写羽毛、狐狸或受伤
- “感觉还不错”保留结果未知，不写成通过
- 狗深入分支写一根蓝色羽毛、翅膀声音和明确 offer
- 同日并发请求最终只有一条 `pet_diary`
- 列表、详情与内部事实快照来源均可读取
- Provider 未配置时得到完整 `FALLBACK` 模板，非空且不计聊天次数

全量本地回归：`S7`、`S8`、`S9`、`S10`、`S12` 均 PASS；`S11` 因未配置真实 Provider 正确输出 `SKIP: real AI provider not configured`。

剩余验证风险：本轮没有配置真实 Provider 密钥，日记的 provider 成功路径沿用现有 Provider 抽象和模板降级测试，真实调用需在配置密钥的环境执行 `tools/s11-ai-provider-smoke.sh` 后补充人工日记表达检查。

### S12 Unity Visual QA

Unity `6000.5.2f1` batchmode 的 macOS 原型构建成功。猫狗各执行一次 `-qaDiary`：

- `client-unity/VisualQA-S12/01-adoption.png`
- `client-unity/VisualQA-S12/02-home-diary-entry.png`
- `client-unity/VisualQA-S12/03-diary-list.png`
- `client-unity/VisualQA-S12/04-diary-detail.png`
- `client-unity/VisualQA-S12-DOG/01-adoption.png`
- `client-unity/VisualQA-S12-DOG/02-home-diary-entry.png`
- `client-unity/VisualQA-S12-DOG/03-diary-list.png`
- `client-unity/VisualQA-S12-DOG/04-diary-detail.png`

肉眼检查：共同日记入口、最新条目、列表、详情、返回路径和中文换行均正常；页面保持 Safe Area 顶部空间，未遮挡首页聊天输入。Visual QA 使用 `visual-qa-*` 测试设备，完成后已清理数据库测试数据并重置 DevClock。

## S13 / P0-M4D

最终 `mvn test`：`Tests run: 45, Failures: 0, Errors: 0, Skipped: 0`。

`tools/s13-chat-truth-memory-smoke.sh` 在 template 模式通过，覆盖双用户猫狗身份和物种、能力边界、显式保存、偏好召回、记忆列表、遗忘、外出状态与 20 轮双用户并发隔离。测试数据使用 `s13-chat-truth-*` 前缀并在 `CLEANUP=1` 后清理。最终全量回归 S7、S8、S9、S10、S12、S13 均 PASS；S11 无真实 Provider 配置时正确 SKIP。

## 最小认证与归属校验

`BearerTokenServiceTest` 验证 Token 签发、校验与伪造拒绝。真实接口验证：A/B 各自 Token 可访问自己的宠物；无 Token、伪造 Token、过期 Token 均为 401；A 读取或向 B 宠物写消息均为 403，且 B 的聊天消息数量保持不变。认证后的 S7、S8、S9、S10、S12、S13 全量冒烟均通过。

## TEXT_FIRST 表现层

`StateView.displayState` 通过服务端映射返回自然语言状态，不暴露内部枚举给首页文案。template 模式下 D01 回归验证提议、外出、回家消息、世界事实和日记均不依赖场景、NPC 或物品模型。S7、S8、S9、S10、S12、S13 全部通过。

最终验收时确认没有 Unity Editor 占用项目（仅 Unity Hub 常驻），使用 Unity `6000.5.2f1` 对最新源码执行 batch compile 和 `BuildMacPrototype` 均通过，未发现 C# 编译错误；最新 macOS 产物为 `client-unity/Builds/macOS/VirtualAIPet.app`。

猫狗分别完成 `-qaOutingReturn` 和 `-qaDiary` TEXT_FIRST Visual QA，截图保存在：

- `client-unity/VisualQA-TEXT-FIRST/`
- `client-unity/VisualQA-TEXT-FIRST-DOG/`

肉眼检查：两种宠物均在固定的湖边小屋承载画面中显示 `HOME_IDLE`、`PREPARING_OUTING`、`OUTING` 和回家后的自然语言状态；外出建议、回家主动讲述、共同日记列表与详情均正常。过程中未发生场景切换，不依赖 NPC 或物品模型；聊天输入保持在 Safe Area 内，页面无可见遮挡。Visual QA 测试数据使用 `visual-qa-*` 设备，验收后已清理并重置 DevClock。

## S14 / P0-M5 D02 受伤的小翎

修改前 `mvn test`：`Tests run: 47, Failures: 0, Errors: 0, Skipped: 0`。新增小翎建议和稳定决策单测后：`Tests run: 49, Failures: 0, Errors: 0, Skipped: 0`。

`CLEANUP=1 ./tools/s14-xiaoling-story-smoke.sh` 通过：

- 猫 + “把它带回来照顾吧”完成 `RESCUE_HOME`，小翎状态 `RECOVERING_AT_HOME`、位置 `LAKE_HOUSE`、关系值 `30`。
- 狗 + “先给它留点水和吃的，别吓到它”完成 `HELP_AT_FOREST`，小翎状态 `HELPING_AT_FOREST`、位置 `MIST_FOREST_EDGE`、关系值 `15`。
- 两个场景都验证了 D01 次日触发、发现阶段、待建议、第二次行动、唯一回家消息、事实问答不称“已治愈”、共同日记不含狐狸或魔法。

全量回归：S7、S8、S9、S10、S12、S13 全部 PASS；S11 未配置真实 Provider，输出明确 SKIP；S14 PASS。

Unity `6000.5.2f1` latest-source batch build 成功，日志为 `Build Finished, Result: Success`。猫狗分别完成 `-qaXiaoling`：

- `client-unity/VisualQA-S14/`
- `client-unity/VisualQA-S14-DOG/`

肉眼检查：D02 首次外出、发现小翎后的三项快捷建议、第二次外出、最终回家主动讲述正文、日记和中文换行均正常；固定猫狗模型作为视觉锚点，未加载小翎/NPC/物品模型，未发生场景切换，输入框与 Safe Area 正常。测试用户、DevClock 已在验收后清理和重置。

剩余风险：真实 Provider 的 D02 表达改写未在本地密钥环境验证；模板模式的事实闭环、降级和日记完整通过。D02 尚未新增专项的并发推进/结算集成测试和跨用户小翎关系越权断言，当前依赖既有通用事务与归属校验回归。D03、小翎恢复推进、长期关系成长和推送仍未实现。
