# P0-RELATIONSHIP-CORE-F17 设计

## 事实边界

关系、记忆、触摸偏好、情绪和主动消息均由 Java 服务与 MySQL 决定。Flutter 只提交触摸手势并展示服务端返回的反应；模型只能使用经过筛选的事实进行表达，不能写入关系事实、推进事件或自行声称记住了用户。

## 记忆

F17 复用既有 `pet_memory`，不创建平行记忆库。新增的关系字段为 `is_user_confirmed`、`is_important`、`sensitivity_level`、`version`。列表排除 `FORGOTTEN`、`REJECTED`、`SUPERSEDED`、`EXPIRED` 和敏感条目；忘记操作将记录标为 `FORGOTTEN`，因此不会再进入运行时上下文。

页面按“关于你 / 关于我们 / 它形成的习惯 / 待你确认”分组，支持确认、修改（带版本冲突检查）、忘记和重要标记。聊天上下文最多读取三条已确认、未过期、非敏感记录；互动问题会进一步限制为触摸相关记忆。现有提取器仍负责稳定事实、短期状态和未来事项，敏感凭据、精确地址、医疗与自伤细节不会被自动抽取。

## 触摸偏好与 Rive

当前 `pet.riv` 现有互动场景没有可分别驱动耳朵、下巴、身体或爪子的状态机输入，因此 F17 只开放能够映射到现有反馈的 `HEAD` 和 `CHEEK`。Flutter 在宠物主体上识别点按、长按和划动，并立即显示本地“已注意到触摸”反馈；请求完成后才按服务端 `animationState` 切换 Rive 表现。

`pet_touch_interaction` 以 `(pet_id, request_id)` 保证幂等。`pet_touch_preference` 保存基础偏好、缓慢学习值、次数和阶段。短时间重复触摸进入冷却，不增加偏好或关系。习惯必须同时满足跨自然日和次数门槛：`NOTICED` 为 2 天/3 次，`FAMILIAR` 为 3 天/6 次，`PREFERRED` 为 5 天/12 次；形成时写入既有 `pet_memory` 的 `INTERACTION_HABIT`，并产生幂等的 `TOUCH_HABIT_NOTICE`。

## 情绪与主动表达

`pet_relationship_state` 保存关系维度、当前情绪、原因、时效和最后表达时间。触摸等有效互动只能小幅更新关系，并记录明确原因。当前实现的主动情绪为健康的 `EMOTION_MISS`：需达到熟悉阈值、间隔至少 18 小时、无高优先级事件、08:00–22:00、当天未表达且未关闭开关；同一业务日 requestId 固定，最多创建一次。文案避免占有、威胁、愧疚和排他依赖。

首页优先级仍由已有 PetSnapshot 决定：待建议事件、事件结果优先于关系主动消息；触摸习惯消息进入互动页，情绪消息进入聊天。成长记录会合并已确认的 `INTERACTION_HABIT` / `PET_PREFERENCE` 里程碑。

## OPEN_TOPIC 生命周期

可由现有确定性解析可靠识别的未来事项会同时生成 `USER_UPCOMING_EVENT` 与 `OPEN_TOPIC`。`OPEN_TOPIC` 的 JSON 记录 `topicType`、`topicKey`、`summary`、`dueAt`、`followUpWindowStart`、`followUpWindowEnd`、`status`、`followUpCount`、`delayCount`、来源消息与关闭原因；不另建提醒表。

当前可靠解析的“明天/后天/明确日期 + 面试、考试、答辩”使用事件日 18:00–两日后 21:00 的窗口，而非伪造精确约定时间。窗口前不追问，窗口内仅以稳定 `USER_FOLLOW_UP:{memoryId}:{sequence}` 生成一次消息；超过窗口过期。用户回答后转 `ANSWERED` 并过期，拒绝话题转 `DISMISSED`，说“还没有结果”最多延期一次。旧的 `MEMORY_RECALL` 路径会检测活动 `OPEN_TOPIC`，避免对同一事件制造第二个追问。

## 情绪覆盖与路由

F17 使用单一主情绪及其原因/时效，不允许页面刷新随机变化。当前可确定性写入的原因包括 `POSITIVE_TOUCH`、`UNCOMFORTABLE_TOUCH`、`LONG_NO_CONTACT`、`USER_RETURNED` 与 `EXPIRED`。优先级为：`WRONGED` / `NERVOUS` / `TIRED` 高于结果与期待，高于普通触摸、想念和 `CALM`；到期统一回落为 `CALM`。普通触摸不能覆盖仍有效的高优先级情绪。

`USER_FOLLOW_UP` 与情绪消息走 `CHAT_MESSAGE`；`TOUCH_HABIT_NOTICE` 使用 `INTERACTION` 深链并进入互动页。客户端没有提交关系、情绪或学习值字段。

## API 与权限

- `GET /api/pets/{petNo}/relationship-memories`
- `POST /api/pets/{petNo}/relationship-memories/{memoryId}/confirm`
- `PATCH /api/pets/{petNo}/relationship-memories/{memoryId}`
- `DELETE /api/pets/{petNo}/relationship-memories/{memoryId}`
- `POST|DELETE /api/pets/{petNo}/relationship-memories/{memoryId}/important`
- `GET /api/pets/{petNo}/interactions/touch-profile`
- `POST /api/pets/{petNo}/interactions/touch`

每个入口均先经过现有 `OwnedPetResolver` 的用户与宠物归属校验；客户端不提交关系值、学习值或情绪值。

## migration 与并发

启动时 `RelationshipCoreSchemaInitializer` 以 `information_schema` 检测旧 MySQL 的字段，再执行普通 `ALTER TABLE`，避免依赖不兼容的 `ADD COLUMN IF NOT EXISTS`。新表的唯一键和现有事务保证触摸重放不重复累计；记忆编辑通过版本字段拒绝陈旧写入。
