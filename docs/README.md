# VirtualAIPet 文档基线

本目录只保存当前有效的产品、架构、发布、运行规则与少量最终验收证据。阶段计划、迁移过程、重复审计、旧截图和已被最终规则覆盖的执行记录不再保留。

## 当前基线

- 当前阶段：[CURRENT_STAGE.md](CURRENT_STAGE.md)
- 产品范围：[PRODUCT_SCOPE.md](PRODUCT_SCOPE.md)
- 系统架构：[ARCHITECTURE.md](ARCHITECTURE.md)
- 稳定决策：[DECISIONS.md](DECISIONS.md)
- 开发与发布流程：[DEVELOPMENT_SOP.md](DEVELOPMENT_SOP.md)
- 发布收口：[P0_RELEASE_CLOSEOUT.md](P0_RELEASE_CLOSEOUT.md)
- 变更摘要：[CHANGELOG.md](CHANGELOG.md)

## 当前领域规则

- 首页：[home/HOME_EXPERIENCE_HIERARCHY_V3.md](home/HOME_EXPERIENCE_HIERARCHY_V3.md)
- 聊天：[chat/CURRENT_CHAT_RULES.md](chat/CURRENT_CHAT_RULES.md)
- Chat Insight：[chat/P0_CHAT_INSIGHT_SEMANTICS.md](chat/P0_CHAT_INSIGHT_SEMANTICS.md)
- 照顾：[care/P0_SINGLE_CARE_CLOSEOUT.md](care/P0_SINGLE_CARE_CLOSEOUT.md)
- Touch 入口：[interaction/P0_TOUCH_ENTRY_CLOSEOUT.md](interaction/P0_TOUCH_ENTRY_CLOSEOUT.md)
- 宠物喜好：[personality/P0_PET_SELF_PREFERENCE.md](personality/P0_PET_SELF_PREFERENCE.md)
- 关系变化：[relationship/P0_RELATIONSHIP_INSIGHT.md](relationship/P0_RELATIONSHIP_INSIGHT.md)
- “我的”页：[profile/P0_PROFILE_RELATIONSHIP_POLISH.md](profile/P0_PROFILE_RELATIONSHIP_POLISH.md)
- Provider Token：[provider/P0_PROVIDER_TOKEN_BUDGET.md](provider/P0_PROVIDER_TOKEN_BUDGET.md)
- 场景背景：[design/P0_PET_SCENE_BACKGROUND.md](design/P0_PET_SCENE_BACKGROUND.md)
- DOG V2 资源：[design/DOG_V2_ASSET_INTEGRATION.md](design/DOG_V2_ASSET_INTEGRATION.md)
- UI Token：[UI_DESIGN_SYSTEM.md](UI_DESIGN_SYSTEM.md)
- Analytics 事件：[analytics/P0_ANALYTICS_EVENT_CATALOG.md](analytics/P0_ANALYTICS_EVENT_CATALOG.md)

## 剧情与数据库契约

- 剧情架构：[STORY_ENGINE_ARCHITECTURE.md](STORY_ENGINE_ARCHITECTURE.md)
- 剧情格式：[STORY_DEFINITION_FORMAT.md](STORY_DEFINITION_FORMAT.md)
- 剧情编写规则：[STORY_DEFINITION_AUTHORING_GUIDE.md](STORY_DEFINITION_AUTHORING_GUIDE.md)
- 当前建库基线：[ddl.sql](ddl.sql)
- 增量 SQL：[db/migration](db/migration)

文档与代码冲突时，以当前服务端规则、数据库事实和自动化测试为准，并立即修正文档。Flutter 不拥有世界事实；AI 只改善表达。
