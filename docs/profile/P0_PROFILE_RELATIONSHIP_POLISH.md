# “我的”页面 P0 最终规则

## 信息架构

```text
我和宠物
├── 我们的关系
├── 我们的时光
└── 关于宠物
    ├── 它记得的事
    └── 它的喜好

右上角：设置
```

不增加新 Section；关系卡是唯一大卡，设置和退出登录只存在于二级设置页。

## 关系阶段

- “认识第 N 天”只来自真实领养时间。
- 关系阶段只读取 `pet_relationship_state` 的现有阶段映射，不按天数推导。
- 用户只看到自然文案，如“还在慢慢认识彼此”“正在慢慢熟悉彼此”“开始信任彼此”。
- 不展示内部枚举、分数、等级或进度条。
- 视觉顺序为认识天数、阶段文案、回忆/记忆统计；统计行使用弱字号和颜色。

## 我们的时光 Preview

- DTO 的 `displaySummary` 是 Preview 唯一摘要来源；Flutter 不截断正文、不按 event code 写故事映射。
- 摘要使用共同经历视角，只表达已持久化事件结果或自然摘要，不重复标题，最多两行。
- 整卡进入详情，“全部”进入列表，卡内没有第二个 CTA。

## 喜好 Preview

- 只显示 revealed 稳定偏好，最多两个自然内容，以 ` · ` 分隔并限制一行。
- 不显示 score、evidence count、LIKE/DISLIKE 枚举或候选偏好。
- 没有真实偏好时显示“相处久一点会慢慢发现”。

## 间距与设置

三个 Section 使用 20dp 纵向间距，卡片内部可读性和 BottomNavigation 安全距离保持不变。齿轮与标题区对齐、使用弱化颜色并进入现有设置页。

## 最终证据

- [无 revealed 偏好](images/profile-no-preferences.png)
- [1～2 个 revealed 偏好](images/profile-revealed-preferences.png)
- [我们的时光 Preview](images/profile-shared-memory-preview.png)

自动化覆盖相伴天数/关系阶段分离、内部枚举隐藏、`displaySummary`、两行限制、偏好有无、小屏无 overflow、整卡/全部/设置路由。总结果见 [../P0_RELEASE_CLOSEOUT.md](../P0_RELEASE_CLOSEOUT.md)。
