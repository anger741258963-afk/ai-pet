# P0 Relationship Insight

## 事实来源

- 当前关系值与阶段继续由 `pet_relationship_state` 决定。
- 领养 7/30 天只使用 `pet.birth_time` 与用户时区。
- `pet_relationship_milestone` 只是值得展示一次的变化账本，不是第二套关系值。

## 里程碑

P0 实现：

- `RELATIONSHIP_STAGE_CHANGED`：只有真实跨越 `NEW_COMPANION`、`FAMILIAR_COMPANION`、`TRUSTED_COMPANION` 阈值时生成；普通分数变化不生成。
- `FIRST_STABLE_PREFERENCE`：稳定 Care 或 TOUCH 偏好首次形成时生成。
- `TOGETHER_7_DAYS`、`TOGETHER_30_DAYS`：按真实领养时间生成一次。

每条记录包含 before/after、确定性标题与文案、source、target、occurred_at、seen_at 和唯一 dedup_key。目标由服务端返回：

- 偏好发现：`PET_PREFERENCES`；
- 关系阶段与相伴天数：`RELATIONSHIP_GROWTH`。

## 首页与 seen

- 首页状态 API 最多返回一条 `latestInsight`。
- 优先级：阶段变化 > 首次稳定偏好/习惯 > 相伴天数；同优先级取最新。
- 没有未读 insight 时不返回区域、不留空白。
- Flutter 只有在轻提示 Sliver 实际构建呈现后才调用 seen；本地按 ID 去重请求。
- `POST /api/pets/{petNo}/insights/{id}/seen` 使用 `COALESCE(seen_at, ...)`，幂等且先校验宠物归属。

## 文案规则

全部使用确定性模板，不调用 Provider，不展示关系分数、等级或增量，不使用内疚与依赖压力文案。

## 未实现

- 独立的 `FIRST_STABLE_INTERACTION_HABIT` 新生产链；现有 TOUCH 习惯仍保留原事实链。
- 除 7/30 天之外的相伴天数。
- 连续登录、签到、惩罚或伪历史。
