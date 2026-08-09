# Home Experience Hierarchy V2 Report

## Result

HOME_EXPERIENCE_HIERARCHY_V2 = PASS

首页现在由纯 Presentation 层先解析体验模式，再产出唯一的 `HomePriorityContent`。页面不再分别猜测 Event、Care、Outing 的优先级，也没有新增 API、轮询或 Provider 调用。

## Architecture

HomeExperienceMode：

`flutter-client/lib/features/home/home_experience.dart`

覆盖 `NORMAL_HOME`、`EVENT_WAITING_FOR_USER`、`EVENT_COMPLETED_UNREAD`、`EVENT_COMPLETED_READ`、`NORMAL_OUTING`、`STORY_OUTING`、`SLEEPING`、`PROACTIVE_MESSAGE`、`ERROR_SYNC`。

HomePriorityContent：

`flutter-client/lib/features/home/home_experience.dart`

集中保存唯一主体验、结构化 Source、最多一个 Primary Action、可选 Secondary Action，以及最多两个 Quick Questions。

HomeContentResolver：

`flutter-client/lib/features/home/home_content_resolver.dart`

优先级解析顺序为：待用户决策 Event、未读完成 Event、高价值主动消息、剧情外出、普通外出、睡眠、已读 Event 降级、普通首页。Care 只由解析结果进入普通/已读降级/睡眠展示，不再与未读 Event 竞争。

## Current Screenshot Problems

Repeated event messaging：FIXED

Event vs Care competition：FIXED

Ambiguous quick question：FIXED

Oversized event card：FIXED

## Modes

NORMAL_HOME：PASS

EVENT_WAITING_FOR_USER：PASS

EVENT_COMPLETED_UNREAD：PASS

EVENT_COMPLETED_READ：PASS

OUTING：PASS（普通外出和剧情外出分别解析）

SLEEPING：PASS

## Hierarchy

Max primary CTA：1

Max quick questions：2

Care hidden/demoted during unread event：PASS

Stable page title：PASS（`${petName}的此刻`）

Actor-aware event summary：PASS（真实 D02 为“小灰把小翎带回来了，现在小翎正在安静休息。”）

## Event

Unread teaser：PASS

Read demotion：PASS

Detail CTA：PASS（“听小灰说说”）

Quick question explicit source：PASS（“小翎现在怎么样了？”，绑定 Event 933）

## Visual

Pet remains first focal point：PASS

Event card compact：PASS

Chat input reachable：PASS

No duplicate status labels：PASS

## Regression

Home Bubble Talking：PASS（静态恢复不触发 Talking；新 Bubble 仅按既有 reveal 生命周期触发；睡眠门禁保持）

Event Read：PASS（真实 Simulator 从 Event 933 详情返回后，提醒立即消失且 Care 成为 Primary）

CurrentReality Event Routing：PASS（Quick Question 与 CTA 保留精确 `sourceType/sourceId`，未修改既有聊天路由）

Semantic Safety：PASS（不使用“后来怎么样了？”；Event 语义绑定明确实体与来源）

## Tests

flutter analyze：PASS，No issues found

flutter test：PASS，239/239

定向 Home resolver + Widget：PASS，59/59

新增/覆盖的层级断言包括：未读 Event 唯一主体验、Feed 不抢主 CTA、CTA Source、明确 Event Quick Question、Read 降级、Normal Care、Outing Recall、Sleeping Care 约束、最多一个 Primary、最多两个问题、Title/Bubble/Card 不重复，以及轻量语义/紧凑尺寸检查。

## Simulator

设备：iPhone 16 Pro，iOS 18.6；最新 Flutter debug build；真实本地后端与 MySQL。

Completed unread：PASS

![Completed unread](images/home-experience-hierarchy-v2/completed-unread.jpg)

Completed read：PASS

![Completed read](images/home-experience-hierarchy-v2/completed-read.jpg)

Normal home：PASS

![Normal home DOG](images/home-experience-hierarchy-v2/normal-dog.jpg)

Outing：PASS

![Normal outing](images/home-experience-hierarchy-v2/normal-outing.jpg)

Sleep：PASS

![Sleeping](images/home-experience-hierarchy-v2/sleeping.jpg)

DOG：PASS

![Normal DOG](images/home-experience-hierarchy-v2/normal-dog.jpg)

CAT：PASS

![Normal CAT](images/home-experience-hierarchy-v2/normal-cat.jpg)

QA 中仅临时切换本地真实测试宠物的展示状态与 species；验收后已逐字段恢复。最终核验：Pet 653 为 `DOG`、`HOME_IDLE_AFTER_EVENT`，Event 933 为 `COMPLETED`，`result_read_at` 恢复为 `2026-08-09 17:42:06.760`。

## Final Product Gate

1. 首页任何时刻只有一个真正 Primary Experience：PASS
2. Event 和普通 Care 不同时抢主 CTA：PASS
3. Event 信息不在标题/Bubble/Card 重复表达：PASS
4. Event 首页仅展示 teaser，不展示完整正文：PASS
5. Event 读完立即降级：PASS
6. Quick Question 不再使用无上下文的“后来怎么样了”：PASS
7. Normal Home 才突出普通 Care：PASS
8. Pet 仍是第一视觉焦点：PASS
9. Home Bubble Talking 生命周期不回归：PASS
10. Event Routing / Read / Semantic Safety 全部不回归：PASS
11. Simulator 五种状态真实 QA 通过：PASS

HOME_EXPERIENCE_HIERARCHY_V2 = PASS
