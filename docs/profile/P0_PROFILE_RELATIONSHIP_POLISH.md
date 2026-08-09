# “我的”页面 P0 视觉与语义收口

## 关系阶段展示规则

- “认识第 N 天”只来自真实领养时间，和关系阶段分别展示。
- 关系阶段只读取现有 `pet_relationship_state` 的 `bond + trust + familiarity`，沿用服务端既有阈值：`NEW_COMPANION`（低于 24）、`FAMILIAR_COMPANION`（24～71）、`TRUSTED_COMPANION`（72 及以上）。
- 页面只展示自然文案：`还在慢慢认识彼此`、`正在慢慢熟悉彼此`、`开始信任彼此`；不展示内部枚举、分数、等级或进度条，也不按认识天数推导阶段。
- 关系卡保留“认识天数 → 阶段文案 → 回忆与记忆统计”的三级视觉层次，并继续作为全页唯一大卡片。

## 我们的时光 Preview 摘要规则

- DTO 增加 `displaySummary`，Flutter Preview 只使用该字段，不截断原始事件正文，也不按 `eventCode` 猜故事。
- 服务端优先复用快照中的自然摘要；没有时，仅根据已持久化的事件决定或结果事实生成共同经历视角文案，不改写历史事实。
- 标题与摘要分离，摘要不重复 story title，最多显示两行；整张卡进入该条详情，Section 的“全部”进入列表，卡内不再放第二个 CTA。

## 喜好 Preview 规则

- 只读取已 revealed 的稳定偏好，最多展示两个自然内容并用 ` · ` 分隔，单行超出省略。
- `LIKE` 显示为“喜欢……”，`DISLIKE` 显示为“不太喜欢……”；不展示类型枚举、score 或 evidence count。
- 没有真实偏好时继续显示“相处久一点会慢慢发现”。

## 间距调整

- 三个 Section 的纵向间距由 24 调整为 20，约收紧 16.7%；卡片内部间距和底部安全距离保持不变。
- 设置齿轮与标题区对齐，使用弱化文字色和 20 号图标，仍进入现有设置页。

## 测试结果

- `flutter analyze`：通过，0 个问题。
- `flutter test --reporter compact`：通过，252 项测试全部通过。
- `mvn -q test`：通过，301 项测试全部通过，0 failure、0 error、0 skipped。
- Widget 测试覆盖第 7 天与真实关系阶段分离、内部枚举隐藏、Preview 的 `displaySummary` 与两行限制、偏好有/无状态、320×568 与 430×932 尺寸、整卡/全部/设置入口路由。

## 模拟器截图

- [无宠物喜好](images/profile-no-preferences.png)
- [已形成 1～2 个 revealed 喜好](images/profile-revealed-preferences.png)
- [至少一条我们的时光 Preview](images/profile-shared-memory-preview.png)

