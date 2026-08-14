# P0 Chat Insight Semantics

服务端输出受控 `insightType`、`sourceType`、`sourceId`、标题/正文与导航目标。Flutter 不根据标题、正文或关键词猜类型。

| insightType | 真实来源 | 展示 | 点击目标 |
| --- | --- | --- | --- |
| `PET_PREFERENCE` | revealed Care/Touch preference | 普通宠物消息 + 新喜好提示 | `/profile/pet/preferences` |
| `INTERACTION_HABIT` | `PET_MEMORY/INTERACTION_HABIT` | 普通宠物消息 + 互动习惯提示 | 现有喜好页 |
| `RELATIONSHIP_CHANGE` | 关系阶段或真实相伴里程碑 | 普通宠物消息 + 关系变化提示 | `/growth` |
| `STORY_EVENT` | `PET_EVENT_RECORD` | Event Card | 现有事件详情 |

规则：

- `PROACTIVE` 不自动等于事件；只有真实事件记录或显式 `STORY_EVENT` 使用 Event Card。
- Preference 才能表达“喜欢/不喜欢”；Interaction Habit 只表达逐渐习惯，不能替偏好下结论。
- Insight 的 seen 由服务端持久化；Flutter 只在内容实际构建呈现后提交 seen。
- Insight/Proactive 与 Event Waiting 可以同时存在，但都不能覆盖 Behavior 或单独关闭 Care。
- 首页、聊天和“我的”读取同一结构化来源，不以文案关键词交叉推断。

回归覆盖三类非事件 Insight、Story Event 卡片、喜好/成长导航、seen 幂等以及 Quick Question 去重。总测试结果统一记录在 [../P0_RELEASE_CLOSEOUT.md](../P0_RELEASE_CLOSEOUT.md)。
