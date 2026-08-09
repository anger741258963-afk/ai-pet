# P0 Pet Self Preference

## 数据来源

- `TOUCH`：继续使用既有 `pet_touch_preference` 与 `pet_touch_interaction`，不复制到新表。
- `PLAY`、`KEEP_COMPANY`：只使用已落库的 `pet_care_interaction`。
- Provider、Flutter 点击次数、普通拒绝和临时状态都不是偏好事实来源。

## 形成门槛

非触摸偏好必须同时满足：

- 至少 3 条 `effective=1`、`result_code=NEED_MATCHED` 的正向证据；
- 至少跨 2 个“业务日期 + 早/午/晚时段”；
- `repeat_stage` 不是 `SATURATED`；
- 反应不是 `TIRED`、`SATURATED`、`ALREADY_SATISFIED`、`SLEEPY` 或 `SENSITIVE`。

TOUCH 沿用成熟规则：`habit_stage=PREFERRED`、有效亲和不低于 58、至少 3 次正向互动。P0 支持 `DISLIKE` 数据结构，但没有可靠长期负向条件，因此不生成 `DISLIKE`。

## 数据库与去重

`pet_self_preference` 只保存现有模型无法表达的非触摸偏好。唯一键：

- `(pet_id, dimension, subject_code)`；
- `dedup_key=PET_PREF:{petId}:CARE_ACTION:{subject}`。

证据继续由 Care 表的 `(pet_id, request_id)` 唯一键保证，不增加第二张证据表。形成后的发现使用：

`PET_PREF:{petId}:{dimension}:{subject}:LIKE`

同一宠物先锁 `pet` 根行，再聚合和更新偏好，保证多实例并发锁顺序稳定。

## 展示与聊天上下文

- API 只返回 `revealed_at` 已存在的稳定偏好、自然语言和 LIKE/DISLIKE 分组。
- 不返回 score、证据数量、候选偏好或内部维度枚举。
- 已揭示 LIKE 可作为最多 3 条只读 Prompt 事实，例如 `likes PLAY`；Provider 无写入口，不能创建或改变偏好。

## 未实现

- LOCATION、TIME_PERIOD 偏好生产。
- 任何随机偏好。
- 长期负向证据与 DISLIKE 生产。
- 对既有交互反推伪历史。
