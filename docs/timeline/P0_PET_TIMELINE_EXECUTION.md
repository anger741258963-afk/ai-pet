# P0 宠物时间线执行记录

## 已实现

- 新增 Java `PetTimelineService` 与 `GET /pets/{petNo}/timeline`。
- 共同回忆与成长足迹在服务端统一读取、排序、筛选及 cursor 分页。
- Flutter “共同回忆”页改为“我们的时光”，以单一 timeline API 显示“全部 / 共同回忆 / 成长足迹 / 已收藏”。
- “我的”页只保留“我们的时光”和“它记得的事”；旧成长入口/路由可兼容跳转。
- 共同回忆保持原详情与收藏；成长足迹使用 `targetType` 跳转简洁只读详情。

## 修改位置

- `server-java/src/main/java/com/virtualaipet/timeline/PetTimelineService.java`
- `server-java/src/main/java/com/virtualaipet/api/PetController.java`
- `server-java/src/main/java/com/virtualaipet/api/ApiModels.java`
- `flutter-client/lib/features/diary/diary_pages.dart`
- `flutter-client/lib/features/timeline/`
- `flutter-client/lib/core/api/`、`flutter-client/lib/services/app_services.dart`、`flutter-client/lib/app.dart`

## 未实现的成长类型

关系阶段变化、稳定偏好、首次有效照顾、相伴天数纪念、OPEN_TOPIC 首次闭环和主动想念回应没有在本轮被从状态反推或伪造；待有真实、可去重的持久化历史后再接入。
