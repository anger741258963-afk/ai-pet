# P0-RELATIONSHIP-CORE-F17 执行记录

## 已实施

- 扩展既有 `pet_memory`，并新增关系状态、触摸偏好、触摸请求三张服务端权威数据结构。
- 增加关系记忆管理 API、Flutter `RelationshipState`、“它记得的事”二级页和“我的”入口；所有操作调用真实后端，不使用生产 Mock。
- 互动页改为宠物主体触摸 + 服务端权威反应；当前 Rive 资源实际仅开放 HEAD、CHEEK 两个区域。
- 触摸 requestId 幂等、1 秒冷却、跨自然日习惯阶段、互动习惯记忆和主动消息已接入。
- 聊天表达上下文读取有限的已确认非敏感记忆、当前情绪和触摸习惯；触摸偏好问题走后端事实查询。
- 首页按现有主内容优先级显示关系主动消息；触摸习惯进入互动页，情绪消息进入聊天；成长记录合并真实互动习惯里程碑。

## 真实 MySQL 验证

2026-07-19 使用独立开发验收账号和宠物执行：

1. 以旧 MySQL 实例启动服务，migration 通过 `information_schema` 补齐 `pet_memory` 的 F17 四个字段。
2. `GET /relationship-memories` 返回 HTTP 200，并返回领养关系记忆。
3. `POST /interactions/touch` 的 HEAD 请求返回 `PLEASED` 和 `HAPPY`；再次以相同 requestId 请求返回既有反应且 `relationshipFeedback=0`。
4. `GET /interactions/touch-profile` 返回数据库累计的 HEAD / CHEEK 偏好，不由 Flutter 推导。

## 自动化门禁

- `server-java`: `mvn test` PASS，187 tests，0 failure。
- `flutter-client`: `flutter pub get` PASS；`dart format .` PASS（87 files，0 changed）；`flutter analyze` PASS（0 issues）；`flutter test` PASS（160 tests，0 failure）。

## F17 closeout 增补（2026-07-19）

- 实现 `OPEN_TOPIC` JSON 生命周期：确定性未来面试/考试/答辩会创建待追问话题；窗口前不追问，到窗口后以稳定 requestId 仅生成一次 `USER_FOLLOW_UP`，回答、拒绝、一次延期和过期均会关闭或更新话题。
- 修复旧 `MEMORY_RECALL` 与新 `OPEN_TOPIC` 对同一事项重复追问的问题；待建议事件存在时，`USER_FOLLOW_UP` 不会抢占事件。
- 增加关系情绪的集中优先级、时效回落、`POSITIVE_TOUCH`、`UNCOMFORTABLE_TOUCH`、`LONG_NO_CONTACT` 与 `USER_RETURNED` 原因；模型上下文合并后最多保留三条非敏感、确认/受控记忆。
- 修复互动习惯入库的 MySQL 字符串拼接错误，并修复并发重复 requestId 的递归重放缺陷：唯一键仍为最终事实边界，竞争分支不再重复写入或递归执行。
- Flutter 触摸命中限定在 Rive 的 330×330 拟合容器；HEAD 与 CHEEK 使用归一化、互不重叠的可点击区，外围留白不会成为触摸区域。主动触摸习惯消息新增 `INTERACTION` 路由。

### 真实 MySQL / DevClock 证据

临时服务使用 8081（未影响已有 8080 项目进程）：

1. T0 发送“我明天下午有面试”后，真实 `pet_memory` 生成 `USER_UPCOMING_EVENT` 与 `OPEN_TOPIC=PENDING`，窗口为次日 18:00 至两日后 21:00。
2. 窗口前及待建议事件存在时没有 `USER_FOLLOW_UP`；解除测试事件占用后，在 19:00 生成唯一的“你昨天说今天有面试，现在结束了吗？”，状态为 `FOLLOWED_UP`。
3. 发送“面试结束了，感觉还不错”后，`OPEN_TOPIC=ANSWERED`、行状态 `EXPIRED`，并返回相关的确定性 fallback，不再继续追问。
4. 账号 B 对账号 A 的关系记忆、触摸档案和触摸提交分别返回 HTTP 403。
5. 同 requestId 的并发触摸只插入一条 `pet_touch_interaction`。验收中还发现并修复了重复请求递归与习惯入库 SQL 缺陷；该修复已通过完整自动化回归。 

DevClock 已重置；所有 `f17-closeout-*` 用户、宠物及级联数据已删除；临时 8081 服务已停止。已有的 8080 项目服务并非本轮启动，未擅自停止。

## 当前限制与状态

`P0-RELATIONSHIP-CORE-F17：IN PROGRESS`。

本轮已完成真实数据、页面、互动、聊天/首页/成长基础联动，并完成了 OPEN_TOPIC 的真实 DevClock 路径与跨账号验证，但完整 F17 仍缺少以下门禁，不能标记 PASS：最小情绪集中的事件完成 `PROUD/RELIEVED` 统一规则、主动消息已读/失效数据状态、并发触摸修复后的第二轮真实 HTTP 证据、完整并发记忆操作、以及 iPhone 16 Pro 模拟器截图/录屏。现有机器的模拟器 runtime 缺失，无法伪造该项验收。
