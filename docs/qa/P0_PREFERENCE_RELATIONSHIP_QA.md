# P0 Preference and Relationship QA

## 自动化

- Java 全量：294/294 PASS。
- 新增确定性规则测试：16/16 PASS。
- 新增 insight 归属测试：2/2 PASS。
- Flutter analyze：PASS，无问题。
- Flutter 全量：248/248 PASS。

Flutter 覆盖：单条/无提示、偏好与关系文案、服务端 target 路由、seen 单次提交、已揭示偏好、空状态、LIKE/DISLIKE 自然分组、无 score/内部枚举、Care/快捷问题不回归和小屏无 overflow。

## 真实 MySQL

通过 `tools/p0-preference-relationship-mysql.sh` 在唯一临时数据库运行，最终 7/7 PASS：

- 单次与同一时段证据不形成偏好；
- 三次跨时段有效 PLAY/KEEP_COMPANY 形成 LIKE；
- TIRED、NOT_ALLOWED、SATURATED 不形成 DISLIKE；
- requestId 唯一；
- 20 并发只形成一个偏好与一个 discovery，证据仍为 3；
- TOUCH 只读取 `pet_touch_preference`，未创建第二条 TOUCH 偏好；
- 普通关系变化无 milestone，跨阶段仅一条；
- 7/30 天分别仅一条；
- latest 只返回未读且服从优先级；
- seen 重复调用保持首次时间；
- 跨宠物 mark seen 被拒绝。

首次 20 并发验证发现候选首次写入存在数据库死锁，随后改为先锁同一宠物根行再聚合/更新；最终并发门禁通过。

脚本使用 `trap` 删除临时数据库；结束后 `virtualaipet_preference_it_%` 残留数量为 0，没有删除或修改既有真实宠物数据。

## 回归边界

没有新增 Provider 调用，没有修改 Rive、商城、货币、等级、任务、签到、食物/玩具系统、剧情或通知。Home 仍保留场景、常驻 Care、快捷问题和输入框，Event Bubble 不受影响。
