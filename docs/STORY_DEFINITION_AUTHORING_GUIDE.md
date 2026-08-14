# Story Definition Authoring Guide

1. 从 `server-java/src/main/resources/story-definitions/` 复制最接近的 JSON。
2. 使用稳定的 `storyCode` 和递增的 `version`；已发布版本绝不原地改写。
3. 编写受控 `triggerConfig`，并按顺序定义 phase，最后必须是 `COMPLETED`。
4. 为每个建议提供稳定 code 和用户可识别的关键词；结果只能由受控规则决定。
5. 使用白名单副作用配置状态、事实、消息、日记和关系变化；不得使用任意 SQL。
6. 为每条主动消息定义稳定 `requestIdPattern`，为日记定义稳定 `businessKeyPattern`。
7. 为事实问答提供关键词、所需事实和 UNKNOWN 模板；命中后不能调用 Provider。
8. 执行校验：`VIRTUAL_PET_AUTH_SECRET=... ./tools/story-definition-validate.sh <definition.json>`。
9. 发布：`VIRTUAL_PET_AUTH_SECRET=... ./tools/story-definition-publish.sh <definition.json>`。
10. 列出已发布版本：`VIRTUAL_PET_AUTH_SECRET=... ./tools/story-definition-list.sh`。

下线时应先发布更高版本或把旧版本状态调整为 `OFFLINE` 的受控运维操作；`OFFLINE` 不创建新实例。需要关系阈值等无法用 DSL 表达的少量规则时，使用已注册的 `handlerKey`，但 handler 不能持有事务、执行 SQL 或调用 AI。

普通 TEXT_FIRST 剧情只使用既有状态、建议、消息、回忆和事实问答时，不需要升级 Flutter。只有 API/DTO 或既有展示原语发生兼容性变化时才需要客户端调整。当前处于 Feature Freeze，不允许发布新剧情；本指南仅作为既有定义的维护契约。

## Pre-publish Acceptance

Before publishing a normal story:

1. Validate both a valid definition and intentional invalid fixtures.
2. Run a four-phase `TEST_GENERIC_STORY_V1`-style test without adding a
   dedicated StoryService.
3. Verify two identical publish commands leave one row and one checksum.
4. Exercise concurrent trigger, phase advance, advice and settlement against
   real MySQL; assert unique event, advice, experience, proactive message and
   diary rows.
5. Verify deterministic fact questions keep Provider usage at zero.
6. Verify user A cannot read or mutate user B's pet or event.
7. Confirm router logs retain story code, record id, engine, version, phase,
   owner and result without logging tokens.
8. Run the existing Flutter TEXT_FIRST QA. If the story uses only existing
   presentation primitives, no client change or new visual asset is needed.
