# P0 宠物时间线 QA

## 自动化验证

- Java：`PetTimelineServiceTest` 覆盖 EVENT/COMPANION、互动习惯、领养、排序、游标连续页、收藏筛选、无效筛选/游标；`PetControllerDiaryOwnershipTest` 覆盖跨用户时间线拒绝。
- Flutter：页面标题、四个筛选、共享/成长/收藏显示、旧成长路由、共享详情与成长详情路由、空状态、合并后的“我的”入口和窄屏均有 widget 覆盖。

执行结果：

- `mvn -f server-java/pom.xml test`：246 passed。
- `flutter analyze`：No issues found。
- `flutter test`：197 passed。

## 真实 MySQL 验证

对已有测试宠物 `PET_4FD9C19555EF4BF1`（二白）执行只读查询：

- 找到 `EVENT #3`、`COMPANION #2`，事件记录已收藏。
- 找到已确认的领养成长记录 `SHARED_IMPORTANT_EVENT / ADOPTION #1821`。
- 查询出的候选/内部剧情记录（`PET_EXPERIENCE`、`UNRESOLVED_CLUE`，`is_user_confirmed=0`）不满足时间线 SQL 条件。
- 按 `occurred_at DESC, id DESC` 核对源记录顺序；收藏记录可由收藏条件单独筛出。
- 跨用户读取由 `PetControllerDiaryOwnershipTest` 验证为 `403`，且不会调用时间线服务。

本轮数据库核验没有插入、更新或删除任何数据，因此无需清理测试数据。

## 未解决项

- 成长足迹目前只展示具有独立、稳定持久化事实的三类来源。
- 当前成长足迹没有独立收藏表，因此“已收藏”筛选只会返回现有共同回忆收藏。
