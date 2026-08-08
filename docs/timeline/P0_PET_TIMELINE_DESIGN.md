# P0 宠物时间线设计

## 范围

“我们的时光”只统一入口、时间线 DTO、筛选、排序与游标分页；底层 `shared_memory`、`pet_memory`、关系和照顾表保持独立。

## 数据来源

| 时间线类型 | 已接入的真实来源 | 子类型 |
| --- | --- | --- |
| 共同回忆 | `shared_memory` 的 `EVENT`、`COMPANION` | `EVENT`、`COMPANION` |
| 成长足迹 | 已确认且有效的 `pet_memory.INTERACTION_HABIT` | `INTERACTION_HABIT` |
| 成长足迹 | 领养、改名产生的已确认 `pet_memory.SHARED_IMPORTANT_EVENT` | `ADOPTION`、`NAMING` |

不读取候选记忆、内部剧情状态、普通关系数值、每一次触摸或照顾记录。`PET_PREFERENCE`、关系阶段历史、首次有效照顾、相伴天数、OPEN_TOPIC 闭环和主动想念目前没有满足本页要求的稳定独立历史来源，均为 `NOT_IMPLEMENTED`。

## API

`GET /api/pets/{petNo}/timeline`

参数：`type=ALL|SHARED_MEMORY|GROWTH`、`favorite=true|false`、`limit`、`beforeCursor`。

返回项含稳定 `id`、`timelineType`、`subType`、`occurredAt`、标题、摘要、来源、`targetType`、`targetId` 和收藏状态。所有权仍由登录上下文校验。

## 统一规则

- 服务端按 `occurredAt DESC, timelineType DESC, targetId DESC` 合并排序。
- 游标携带同一组排序键；下一页继续在服务端过滤，客户端不拼接多个接口也不本地去重。
- `favorite=true` 只返回已收藏共同回忆；成长足迹当前没有收藏数据源。
- 同一事件的普通关系变化不会额外生成成长足迹；事件回忆与独立关系阶段变化可在未来同时出现。
- `targetType=SHARED_MEMORY` 进入现有回忆详情；`targetType=GROWTH_MILESTONE` 进入只读成长详情。

## 兼容性

旧 `/memories` 详情及收藏接口保留。旧 `/growth` 路由重定向至 `/memories?filter=growth`；“它记得的事”继续保持独立。
