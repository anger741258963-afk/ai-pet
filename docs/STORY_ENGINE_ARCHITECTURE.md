# Story Engine Architecture

## Boundary

世界事实由数据库、受控规则和已发布的剧情定义决定。AI Provider 不参与触发、分支、结果、关系值、事实问答或副作用决策。

当前处于 Feature Freeze：D01-D04 只允许缺陷、一致性和发布 QA 修复，不新增剧情或改变既有历史事实。

## Storage Mapping

`story_definition` 保存版本化定义。`story_code + version` 是唯一键，`PUBLISHED` 定义仅用于创建新实例。事件实例的 `structured_result_json` 保存：

```json
{"storyCode":"D02_INJURED_XIAOLING","definitionVersion":1,"engineType":"GENERIC","phase":"DISCOVERY_OUTING"}
```

完成历史不重写；没有 `engineType` 或 `definitionVersion` 的进行中实例经 Legacy Compatibility Adapter 继续由旧实现处理。

## Transaction And Lock Order

所有通用入口使用同一顺序：

1. `SELECT pet_state ... FOR UPDATE`
2. `SELECT pet_event_record ... FOR UPDATE`
3. 更新事件阶段与宠物状态
4. 锁定/更新 `npc_relation`
5. 用数据库唯一键写入记忆、主动消息和日记

唯一键是并发最终防线；重复请求读取已有实例或已有消息，不将确定性的重复竞争转换成 HTTP 500。

## Components

- `StoryDefinitionRepository`：读取/发布 MySQL 定义。
- `StoryDefinitionLoader`：只加载 PUBLISHED 版本并做小型进程内缓存。
- `StoryDefinitionValidator`：校验受控 DSL、模板字段、阶段和 handler 白名单。
- `GenericStoryEngine`：按已绑定定义执行通用触发、阶段推进、建议分类、决策、消息、事实问答和白名单副作用。
- `StoryExecutionRouter`：按实例绑定优先路由；旧实例可回退 Legacy Adapter。
- `StoryCustomHandlerRegistry`：仅允许注册的最小特殊规则，不能提交事务、调用 Provider 或直接运行 SQL。

## Runtime Chain

Every entry point uses the same instance-bound chain:

```text
PetService / GeneralAiReplyWorkflow
  -> StoryExecutionRouter
  -> GenericStoryEngine
  -> trigger -> phase -> advice -> decision -> settlement
  -> controlled state, relation, memory, message, diary and fact-query ports
```

The router reads the active `pet_event_record`, not only the story code. A
positive `definitionVersion` binds the instance to Generic; missing
`engineType` is normalized to `GENERIC` for such a bound instance. Only an
unfinished record with both binding fields absent is eligible for a registered
Legacy adapter. Unknown engine values fail closed. There is no exception-based
fallback from Generic to Legacy.

The old `/events/{recordId}/choice` D01 entry point also enters the router. It
does not replace `structured_result_json`, so the definition binding survives
the full lifecycle.

## Migrated Stories

- D01: proposal, advice, deterministic outing decision, return facts, inventory,
  experience, proactive return and diary all run in Generic.
- D02: discovery, help advice, relation/status settlement, facts, messages and
  diary run in Generic. `XIAOLING_RELATION` is a pure decision handler only.
- D03: recovery observation, departure advice, relation threshold decision,
  blue-clue continuity, messages, facts and diary run in Generic.
  `XIAOLING_DEPARTURE_RULE` is a pure threshold/legality handler only.
- D04: clue observation, evidence-bound investigation, no-relation settlement,
  facts, messages and diary run in Generic without a custom handler.

## Rollback

`story.engine.migrated-codes` 控制新实例是否走 Generic；`story.engine.legacy-fallback-enabled` 仅用于旧进行中实例的显式兼容路径。已绑定 `engineType=GENERIC` 的实例绝不进入 Legacy，避免双写。回滚通过停止为新实例发布新版本并保留已绑定实例的版本执行一致性，不会把进行中 Generic 实例切回旧服务。
