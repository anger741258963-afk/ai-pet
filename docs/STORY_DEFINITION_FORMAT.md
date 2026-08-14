# Story Definition Format

每个定义是一份 JSON，使用 `storyCode + version` 作为不可变版本键。发布后不可原地修改；内容变化必须升级版本。

```json
{
  "storyCode": "DXX_EXAMPLE",
  "version": 1,
  "storyName": "示例剧情",
  "handlerKey": "OPTIONAL_WHITELISTED_HANDLER",
  "triggerConfig": {"operator":"EQ","field":"state.currentStatus","value":"HOME_IDLE"},
  "phaseConfig": {"phases":[{"code":"OBSERVATION"},{"code":"AWAITING_ADVICE"},{"code":"ACTION"},{"code":"COMPLETED"}]},
  "adviceConfig": {"advice":[{"code":"OPTION_A","keywords":["关键词"]}]},
  "decisionConfig": {"defaultResult":"OPTION_A"},
  "resultConfig": {"effects":[{"effect":"UPDATE_PET_STATE"},{"effect":"COMPLETE_EVENT"}]},
  "messageConfig": {"messages":[{"messageType":"READY","phase":"OBSERVATION","requestIdPattern":"DXX:{eventRecordId}"}]},
  "diaryConfig": {"title":"示例日记","businessKeyPattern":"DXX:{eventRecordId}"},
  "factQaConfig": {"intents":[{"code":"KNOWN_FACT","keywords":["问题"]}]},
  "displayConfig": {"title":"自然语言标题","summary":"自然语言摘要"}
}
```

允许的操作符：`EQ`、`NE`、`GT`、`GTE`、`LT`、`LTE`、`IN`、`NOT_IN`、`EXISTS`、`NOT_EXISTS`、`AND`、`OR`、`NOT`。

允许的副作用：`UPDATE_PET_STATE`、`UPDATE_PET_LOCATION`、`UPSERT_NPC_RELATION`、`APPEND_FACT`、`CREATE_PET_ADVICE`、`EXPIRE_PET_ADVICE`、`CREATE_PET_EXPERIENCE`、`CREATE_ACTIVE_MESSAGE`、`CREATE_DIARY`、`COMPLETE_EVENT`。

模板只能引用 `{{petName}}`、`{{phase}}`、`{{fact.*}}` 和 `{{result.*}}`。定义不能包含 SQL、脚本、Provider 指令或客户端后续剧情。

## Version Binding

Creating an instance copies `storyCode`, `version` and `engineType=GENERIC` into
the event JSON. Every later trigger, advice, phase, settlement, display and fact
query reloads that exact PUBLISHED version. Publishing a byte-identical version
is idempotent; changing published content under the same version is rejected.

`phaseConfig` must contain a terminal `COMPLETED` phase. Advice codes, result
codes, message business keys and diary business keys are stable API-independent
identifiers. Client-visible text belongs in message/display/diary templates;
engine metadata is never rendered by Flutter.

## Custom Handler Contract

The only P0-M8 handlers are `XIAOLING_RELATION` and
`XIAOLING_DEPARTURE_RULE`. A handler receives an immutable decision context and
returns a decision code. It cannot access JDBC, persist data, call a Provider,
start a transaction, render text or bypass the effect whitelist. An unknown
handler key makes validation and execution fail closed.
