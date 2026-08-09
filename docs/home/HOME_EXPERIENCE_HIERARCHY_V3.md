# Home Experience Hierarchy V3

## 结论

- Flutter 实现：PASS。
- 自动化验证：PASS。
- Simulator 真实状态验收：PARTIAL。
- V3 总体验收：PARTIAL；唯一未闭环项是当前真实账号不存在待决事件、未读完成事件、普通外出和睡眠事实，而本任务明确禁止修改数据库，因此没有伪造这四类截图。

## 最终首页职责

首页只保留三层核心交互：

1. 宠物场景与场景气泡：表达当前状态、待决事件提醒、未读事件结果或 Care 反馈。
2. 固定 Care 区：喂食、摸摸、陪玩、陪它休息始终可见。
3. 快捷问题与聊天输入：点击后进入 Chat，由 Chat 承接完整对话。

事件详情和历史结果仍由既有 Event/「我们的时光」能力承接。首页不再渲染 Event Card、事件摘要、事件建议、外出卡片或 Recall CTA。

## 事件与聊天入口

- 待决事件只通过宠物气泡和最多两条快捷问题提示；点击时携带 `EVENT_ADVICE` 与精确 `eventRecordId` 进入 Chat。
- 未读完成事件只通过结果提醒气泡提示；点击时携带 `EVENT_QUICK_QUESTION` 与精确 `eventRecordId` 进入 Chat。
- 已读完成事件恢复普通首页状态，不再保留事件提醒。
- 快捷问题进入 Chat 并预填问题，不在首页直接发送。
- Home resolver 仅解析模式、气泡、快捷问题和结构化导航上下文，不再决定首页卡片或 Care 布局。

## Care 常驻规则

- 四个动作在普通、事件、外出、睡眠等所有模式中始终可见。
- 可用性只服从服务端 `CareStateView.careAvailable` 与 `availableActions`，推荐态只服从 `recommendedActions`。
- 外出时四个动作保留但禁用，并只展示一句低权重返程状态。
- 睡眠时不做客户端动作推断，严格呈现服务端允许的动作。
- Care 执行结果继续作为场景气泡呈现，既有动画与回复生命周期保持不变。

## 变更边界

本次没有修改后端、API、数据库、事件状态机、事件已读规则、聊天业务规则或 Rive 资源。没有删除事件详情页和既有事件路由。

## 自动化验证

- `flutter analyze`：PASS，无问题。
- `flutter test --reporter compact`：PASS，238/238。
- Home resolver 与 Home widget 定向回归：PASS，53/53。
- Home resolver 与 Home widget 覆盖待决、未读、已读、普通、外出、睡眠、Care 常驻/禁用/推荐和结构化 Chat 路由。
- `git diff --check`：PASS。

## Simulator 真实后端验收

已在最新 Flutter 与真实后端上验证当前账号：

- 普通首页：PASS。[截图](../images/home-experience-hierarchy-v3/normal-home.jpg)
- 已读完成事件：PASS；事件提醒消失，首页恢复普通状态。[截图](../images/home-experience-hierarchy-v3/completed-read.jpg)
- 待决事件：NOT RUN，当前账号无该真实状态。
- 未读完成事件：NOT RUN，当前账号无该真实状态。
- 普通外出：NOT RUN，当前账号无该真实状态。
- 睡眠：NOT RUN，当前账号无该真实状态。

未通过数据库写入、调试注入或伪造截图制造缺失状态。后四项需要后续由真实业务流程自然产生相应状态后再补验。
